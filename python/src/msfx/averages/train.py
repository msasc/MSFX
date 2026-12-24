# Copyright (c) 2026 Miquel Sas
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""Trains the forecast of an average and exports it for Java.

Launched from TRX (``msfx.launcher``), which gives the average with its
weights and the settings. A run:

1. If asked, trains the correction of the line on the squared error of the
   average, each bar ahead divided by that of the price held, and keeps it
   only if on the validation period the low end of the interval of its skill
   against the price held is above zero, over enough blocks of positions to
   judge it. Otherwise the line is the price held.
   One run is not enough to trust a correction: it has to be kept with several
   seeds, and on several series.
2. Measures the quantiles of the errors of the line on the training period, in
   units of the volatility: the range before its network, that only follows
   the volatility.
3. Trains the network of the width of the range on the pinball loss, the error
   of its quantiles, each bar ahead divided by the width of its range.
4. Measures the model on training, validation and test (``measures``), draws
   it, and exports it to ONNX, checked against ONNX Runtime.

Each network is validated several times per epoch, its best version is kept,
the untrained one included, and its training stops when the validation does
not improve. Everything goes to the folder of the run: the settings, the log,
the history of the validations, the metrics, the weights, the picture and the
model for Java with its contract. The progress and the stop are those of any
run (``msfx.common.progress``): asked to stop, the best version so far is
measured and exported; before the first validation, only the settings and the
log remain.

Author: Miquel Sas
"""

import copy
import csv
import time
from collections.abc import Callable
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Any

import matplotlib

matplotlib.use("Agg")

import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
import torch  # noqa: E402
from torch import nn  # noqa: E402

from msfx.averages.average import Average  # noqa: E402
from msfx.averages.batches import Cutter  # noqa: E402
from msfx.averages.config import SCHEME, Config  # noqa: E402
from msfx.averages.measures import Measured, measure, pinball  # noqa: E402
from msfx.averages.model import LEVELS, AverageForecaster  # noqa: E402
from msfx.averages.sets import LEAST_BLOCKS, positions  # noqa: E402
from msfx.common import onnx, schedule  # noqa: E402
from msfx.common.factors import bars  # noqa: E402
from msfx.common.progress import STOPPED, SUCCEEDED, Progress  # noqa: E402
from msfx.common.runs import Report, create_run, write_json  # noqa: E402
from msfx.data import prices  # noqa: E402

DISTANCE_SHARES = (0.25, 0.5, 0.75, 1.0)
"""The shares of the horizon at whose bars after t the summary reports."""
QUANTILE_POSITIONS = 20_000
"""The most training positions on which the quantiles of the errors are
measured, spread over the period."""
ONNX_CHECK_SETS = 256
"""The test positions on which ONNX Runtime is compared with PyTorch."""
CHECK_SAMPLES = 3
"""The test positions whose forecasts the contract gives for Java to check."""
CONTRACT_FORMAT = 1
"""The version of the contract of the model."""


@dataclass
class Run:
    """What the stages of a run share.

    Attributes:
        config: The settings.
        cutter: The series.
        positions: The valid positions of each period.
        plan: The schedule of a stage.
        report: The log.
        told: Where the progress is told and the stop asked.
        history: The file of the history of the validations.
        generator: The order of the batches.
        stages: The stages not ended, this one included.
        done: The batches done.
        validated: The validations done.
        stopped: Whether the run was asked to stop.
    """

    config: Config
    cutter: Cutter
    positions: dict[str, np.ndarray]
    plan: schedule.Schedule
    report: Report
    told: Progress
    history: Path
    generator: np.random.Generator
    stages: int
    done: int = 0
    validated: int = 0
    stopped: bool = False

    def tell_total(self, start: int, validated: int, since_best: int) -> None:
        """Tells the latest end of the run: that of this stage, and the next.

        Args:
            start: The batches done when the stage started.
            validated: The validations of the stage.
            since_best: Those without improvement.
        """
        patience = self.config.patience
        latest = start + self.plan.latest_end(validated, since_best, patience)
        latest += (self.stages - 1) * self.plan.latest_end(0, 0, patience)
        self.told.total(latest)


def fit(
    run: Run,
    stage: str,
    network: nn.Module,
    loss_of: Callable[[np.ndarray], torch.Tensor],
    skill_of: Callable[[], float],
) -> float:
    """Trains a network of the model and leaves it at its best version.

    Args:
        run: The run.
        stage: The name of the stage.
        network: The network, the only part that changes.
        loss_of: The loss of a batch of positions.
        skill_of: The skill on the validation period, zero before training.

    Returns:
        The best skill, zero if no version beat the untrained one.
    """
    config = run.config
    training = run.positions["training"]
    optimizer = torch.optim.AdamW(network.parameters(), lr=config.learning_rate, weight_decay=config.weight_decay)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=config.max_epochs)
    start = run.done
    best_skill = 0.0
    best_point = 0.0
    best_state = copy.deepcopy(network.state_dict())
    since_best = 0
    validated = 0
    ended = False
    run.tell_total(start, 0, 0)
    run.told.message(f"{stage}: epoch 1 of at most {config.max_epochs}, before the first validation")
    for epoch in range(1, config.max_epochs + 1):
        order = run.generator.permutation(training)
        batches = np.array_split(order, run.plan.batches)
        learning_rate = scheduler.get_last_lr()[0]
        losses = []
        for index, batch in enumerate(batches):
            if run.told.stop_requested():
                run.stopped = True
                ended = True
                break
            network.train()
            loss = loss_of(batch)
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
            losses.append(loss.detach())
            run.done += 1
            run.told.done(run.done)
            if index not in run.plan.points:
                continue

            point = epoch - 1 + (index + 1) / len(batches)
            loss_value = float(torch.stack(losses).mean())
            losses = []
            skill = skill_of()
            validated += 1
            run.validated += 1
            improved = skill > best_skill
            if improved:
                best_skill = skill
                best_point = point
                best_state = copy.deepcopy(network.state_dict())
                since_best = 0
            else:
                since_best += 1
            mark = "  best" if improved else ""
            run.report.line(
                f"{stage}: epoch {point:>5.2f}/{config.max_epochs}  loss {loss_value:.4f}  "
                f"validation {skill:+.4f}{mark}"
            )
            with run.history.open("a", newline="", encoding="utf-8") as file:
                row = [stage, f"{point:.2f}", f"{loss_value:.6f}", f"{skill:.6f}", f"{learning_rate:.6g}"]
                csv.writer(file).writerow(row)
            run.tell_total(start, validated, since_best)
            run.told.message(
                f"{stage}: epoch {point:.2f} of at most {config.max_epochs}, validation {skill:+.4f}, "
                f"best {best_skill:+.4f} at epoch {best_point:.2f}"
            )
            if since_best >= config.patience:
                ended = True
                break
        scheduler.step()
        if ended:
            break
    network.load_state_dict(best_state)
    network.eval()
    run.stages -= 1
    run.report.line(f"{stage}: ended after {validated} validations, best {best_skill:+.4f} at epoch {best_point:.2f}")
    return best_skill


def _spread(chosen: np.ndarray, most: int) -> np.ndarray:
    """Takes some positions spread over all.

    Args:
        chosen: The positions.
        most: The most positions wanted.

    Returns:
        The positions, all of them if they are not more.
    """
    step = max(1, -(-len(chosen) // most))
    spread = chosen[::step]
    return spread


def _set_quantiles(run: Run, model: AverageForecaster) -> torch.Tensor:
    """Measures the quantiles of the errors of the line on the training period.

    Args:
        run: The run.
        model: The model, whose quantiles are set, in units of the volatility.

    Returns:
        The quantiles of the errors as shares of the price at t, the range of
        fixed width, (2, horizon).
    """
    # By chunks: the errors of the longest horizons do not fit in one.
    chosen = _spread(run.positions["training"], QUANTILE_POSITIONS)
    in_units = []
    in_shares = []
    with torch.no_grad():
        for chunk in np.array_split(chosen, max(1, len(chosen) // 1000)):
            batch = run.cutter.cut(chunk)
            line, unit, _ = model.line(batch.closes, batch.time)
            errors = batch.target - line
            in_units.append((errors / unit).float().cpu().numpy())
            in_shares.append((errors / batch.closes[:, -1:]).float().cpu().numpy())
    units = np.quantile(np.concatenate(in_units), LEVELS, axis=0)
    shares = np.quantile(np.concatenate(in_shares), LEVELS, axis=0)
    device = model.quantiles.device
    model.quantiles.copy_(torch.tensor(units, dtype=torch.float32, device=device))
    fixed = torch.tensor(shares, dtype=torch.float32, device=device)
    return fixed


def _train_correction(run: Run, model: AverageForecaster) -> dict[str, Any]:
    """Trains the correction of the line and keeps it only if it beats the price held.

    Args:
        run: The run.
        model: The model, with its correction, which is removed if not kept.

    Returns:
        Whether it was kept, its skill on validation and the interval of it.
    """
    correction = model.correction
    assert correction is not None
    nothing = torch.zeros(len(LEVELS), model.horizon, device=run.cutter.device)
    before = measure(model, run.cutter, run.positions["training"], nothing)
    reference = torch.tensor(before.mean("price"), dtype=torch.float32, device=run.cutter.device)

    def loss_of(chosen: np.ndarray) -> torch.Tensor:
        batch = run.cutter.cut(chosen)
        line, unit, _ = model.line(batch.closes, batch.time)
        errors = ((batch.target - line) / unit).float()
        loss = torch.mean(errors**2 / reference)
        return loss

    def skill_of() -> float:
        measured = measure(model, run.cutter, run.positions["validation"], nothing)
        skill = float(np.mean(measured.gain("line", "price")))
        return skill

    best = fit(run, "correction", correction, loss_of, skill_of)
    measured = measure(model, run.cutter, run.positions["validation"], nothing)
    low, high = measured.interval("line", "price")
    blocks = len(measured.sizes)
    judged = blocks >= LEAST_BLOCKS
    kept = judged and best > 0 and low > 0
    if not kept:
        model.correction = None
    verdict = "kept" if kept else "not kept, the line is the price held"
    if not judged:
        verdict = f"{verdict}: {blocks} blocks do not judge it, at least {LEAST_BLOCKS}"
    run.report.line(f"correction: validation skill {best:+.4f}, interval {low:+.4f} to {high:+.4f}, {verdict}")
    result = {"kept": kept, "validationSkill": best, "validationInterval": [low, high]}
    return result


def _train_range(run: Run, model: AverageForecaster, fixed: torch.Tensor) -> None:
    """Trains the network of the width of the range.

    Args:
        run: The run.
        model: The model, its line and its quantiles ready.
        fixed: The range of fixed width.
    """
    width = model.quantiles[1] - model.quantiles[0]

    def loss_of(chosen: np.ndarray) -> torch.Tensor:
        batch = run.cutter.cut(chosen)
        with torch.no_grad():
            line, unit, features = model.line(batch.closes, batch.time)
            errors = ((batch.target - line) / unit).float()
        factors = model.factors(features)
        losses = pinball(errors, model.quantiles[0] * factors, model.quantiles[1] * factors)
        loss = torch.mean(losses / width)
        return loss

    def skill_of() -> float:
        measured = measure(model, run.cutter, run.positions["validation"], fixed)
        skill = float(np.mean(measured.gain("range", "volatility")))
        return skill

    fit(run, "range", model.widths, loss_of, skill_of)


def _summary(measured: Measured, horizon: int) -> dict[str, Any]:
    """Summarizes the measures of a period.

    Args:
        measured: The measures.
        horizon: The bars of the horizon.

    Returns:
        The means over the bars after t: ``future``, the skill of the line
        against the average held; ``priceHeld``, against the price held;
        ``coverage``, the share of the bars in the range; ``rangeGain``, the
        gain of the range against the one of fixed width, with its interval;
        ``volatilityGain``, against the one that only follows the volatility;
        and the skill and the coverage at some distances.
    """
    skill = measured.gain("line", "held")
    inside = measured.mean("inside")
    distances = sorted({max(1, bars(horizon, share)) for share in DISTANCE_SHARES})
    summary = {
        "future": float(np.mean(skill)),
        "priceHeld": float(np.mean(measured.gain("line", "price"))),
        "priceHeldInterval": list(measured.interval("line", "price")),
        "coverage": float(np.mean(inside)),
        "rangeGain": float(np.mean(measured.gain("range", "fixed"))),
        "rangeGainInterval": list(measured.interval("range", "fixed")),
        "volatilityGain": float(np.mean(measured.gain("range", "volatility"))),
        "skillAt": {f"t+{distance}": float(skill[distance - 1]) for distance in distances},
        "coverageAt": {f"t+{distance}": float(inside[distance - 1]) for distance in distances},
    }
    return summary


def _report_summary(report: Report, period: str, summary: dict[str, Any]) -> None:
    """Writes the summary of a period to the log.

    Args:
        report: The log.
        period: The name of the period.
        summary: Its summary.
    """
    at = "  ".join(f"{name} {value:+.3f}" for name, value in summary["skillAt"].items())
    report.line(f"{period}, line against the average held: {summary['future']:+.3f}  ({at})")
    low, high = summary["priceHeldInterval"]
    report.line(f"{period}, line against the price held: {summary['priceHeld']:+.4f}  ({low:+.4f} to {high:+.4f})")
    low, high = summary["rangeGainInterval"]
    report.line(
        f"{period}, range: {summary['coverage']:.1%} inside, against a fixed one {summary['rangeGain']:+.3f}  "
        f"({low:+.3f} to {high:+.3f}), against the volatility alone {summary['volatilityGain']:+.3f}"
    )


def _plot(measures: dict[str, Measured], path: Path) -> None:
    """Draws, by bar ahead, the skill of the line, the coverage and the gain of the range.

    Args:
        measures: The measures by period.
        path: The image file.
    """
    figure, axes = plt.subplots(1, 3, figsize=(18, 4.5))
    for period, measured in measures.items():
        steps = np.arange(1, measured.held.shape[1] + 1)
        axes[0].plot(steps, measured.gain("line", "held"), label=period)
        axes[1].plot(steps, measured.mean("inside"), label=period)
        axes[2].plot(steps, measured.gain("range", "fixed"), label=period)
    axes[0].set_title("line: skill against the average held")
    axes[1].set_title("range: share of the bars inside")
    axes[1].axhline(LEVELS[1] - LEVELS[0], color="gray", linewidth=0.8, linestyle=":")
    axes[1].set_ylim(0.5, 1)
    axes[2].set_title("range: gain against one of fixed width")
    axes[2].axhline(0, color="gray", linewidth=0.8)
    for axis in axes:
        axis.set_xlabel("bars after t")
        axis.grid(alpha=0.3)
        axis.legend()
    figure.tight_layout()
    figure.savefig(path, dpi=120)
    plt.close(figure)


def _inputs(cutter: Cutter, chosen: np.ndarray) -> dict[str, torch.Tensor]:
    """Returns the inputs of the exported model at some positions.

    Args:
        cutter: The series.
        chosen: The positions.

    Returns:
        The inputs by name, on the CPU.
    """
    batch = cutter.cut(chosen)
    inputs = {"closes": batch.closes.cpu(), "time": batch.time.cpu()}
    return inputs


def _check_samples(cutter: Cutter, chosen: np.ndarray, path: Path) -> list[dict[str, Any]]:
    """Forecasts some test positions with the exported model, for Java to check.

    Args:
        cutter: The series.
        chosen: The test positions.
        path: The ONNX file.

    Returns:
        For each sample, the time of the bar t, UTC milliseconds, and the
        forecast: the line and the ends of its range.
    """
    picked = np.unique(chosen[np.linspace(0, len(chosen) - 1, CHECK_SAMPLES).astype(int)])
    inputs = {name: tensor.numpy() for name, tensor in _inputs(cutter, picked).items()}
    forecasts = onnx.run(path, inputs, "forecast")
    samples = []
    for row in range(len(picked)):
        line, low, high = forecasts[row]
        sample = {"time": int(inputs["time"][row]), "forecast": line.tolist()}
        sample["low"] = low.tolist()
        sample["high"] = high.tolist()
        samples.append(sample)
    return samples


def _contract(
    data: prices.Dataset,
    average: Average,
    model: AverageForecaster,
    config: Config,
    name: str,
    difference: float,
    summaries: dict[str, dict[str, Any]],
    samples: list[dict[str, Any]],
) -> dict[str, Any]:
    """Describes the exported model for Java, all of it, without its dataset.

    Args:
        data: The dataset.
        average: The average.
        model: The model.
        config: The settings.
        name: The name of the run.
        difference: The largest relative difference of ONNX Runtime against
            PyTorch.
        summaries: The summaries of the periods.
        samples: The forecasts of some test positions, for Java to check.

    Returns:
        The contract.
    """
    series = data.manifest["series"]
    contract = {
        "format": CONTRACT_FORMAT,
        "scheme": SCHEME,
        "run": name,
        "dataset": config.dataset,
        "series": {
            "server": series["server"],
            "instrument": series["instrument"],
            "timeFrame": series["timeFrame"],
        },
        "curve": {"kind": average.kind, "period": average.period, "smoothing": average.smoothing},
        "context": model.context,
        "horizon": config.horizon,
        "horizonFraction": config.horizon_fraction,
        "tail": 0,
        "seed": config.seed,
        "correction": model.correction is not None,
        "range": list(LEVELS),
        "periods": prices.describe_periods(data),
        "skill": {period: summaries[period] for period in ("validation", "test")},
        "checks": samples,
        "inputs": [
            {
                "name": "closes",
                "dtype": "float64",
                "shape": ["batch", model.context],
                "description": "the closes of bars t - context + 1 to t",
            },
            {
                "name": "time",
                "dtype": "int64",
                "shape": ["batch"],
                "description": "the start of the bar t, UTC milliseconds",
            },
        ],
        "output": {
            "name": "forecast",
            "dtype": "float64",
            "shape": ["batch", 3, config.horizon],
            "description": f"the line, the low and the high ends of its range, bars t + 1 to t + {config.horizon}",
        },
        "onnxCheck": {"sets": ONNX_CHECK_SETS, "largestRelativeDifference": difference},
    }
    return contract


def train(config: Config, average: Average, datasets: Path, runs: Path, progress: Progress | None = None) -> Path:
    """Trains, measures and exports a model.

    Args:
        config: The settings.
        average: The average, with its weights.
        datasets: The folder of the datasets of prices.
        runs: The folder of the runs of the scheme.
        progress: Where the progress is told and the stop asked, silent if None.

    Returns:
        The folder of the run.

    Raises:
        ValueError: If ONNX Runtime does not give the outputs of PyTorch.
    """
    told = Progress() if progress is None else progress
    start = time.perf_counter()
    torch.manual_seed(config.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    data = prices.load(config.dataset, datasets)
    folder = create_run(runs, f"{config.dataset}-{average.code}-s{config.seed}")
    told.run(folder)
    report = Report(folder)
    settings = asdict(config)
    settings["device"] = str(device)
    settings["torch"] = torch.__version__
    write_json(folder / "config.json", settings)
    write_json(folder / "average.json", average.describe())

    weights = average.weights
    context = config.context
    valid = {name: positions(data, name, context, config.horizon) for name in prices.PERIODS}
    report.line(f"run {folder.name}, dataset {config.dataset}, average {average.code}, device {device}")
    counts = ", ".join(f"{name} {len(chosen):,}" for name, chosen in valid.items())
    report.line(f"context {context}, horizon {config.horizon}; positions: {counts}")
    history = folder / "history.csv"
    with history.open("w", newline="", encoding="utf-8") as file:
        csv.writer(file).writerow(["stage", "epoch", "loss", "validation", "learning_rate"])

    corrected = config.correction == 1
    model = AverageForecaster(weights, context, config.horizon, corrected).to(device)
    run = Run(
        config=config,
        cutter=Cutter(data, average, context, config.horizon, device),
        positions=valid,
        plan=schedule.schedule(len(valid["training"]), config),
        report=report,
        told=told,
        history=history,
        generator=np.random.default_rng(config.seed),
        stages=2 if corrected else 1,
    )
    correction = None
    if corrected:
        correction = _train_correction(run, model)
    fixed = _set_quantiles(run, model)
    if not run.stopped:
        _train_range(run, model, fixed)
    outcome = STOPPED if run.stopped else SUCCEEDED
    if run.stopped and run.validated == 0:
        report.line(f"stopped when asked after {run.done} batches, before the first validation: nothing to measure")
        told.end(outcome)
        return folder
    if run.stopped:
        report.line(f"stopped when asked after {run.done} batches")

    told.message("measuring and exporting the best version")
    torch.save(model.state_dict(), folder / "model.pt")
    measures = {name: measure(model, run.cutter, valid[name], fixed) for name in prices.PERIODS}
    summaries = {name: _summary(measured, config.horizon) for name, measured in measures.items()}
    metrics: dict[str, Any] = {"correction": correction}
    for name, measured in measures.items():
        steps = {
            "skillAgainstCurveHeld": measured.gain("line", "held").tolist(),
            "skillAgainstPriceHeld": measured.gain("line", "price").tolist(),
            "coverage": measured.mean("inside").tolist(),
            "rangeGain": measured.gain("range", "fixed").tolist(),
        }
        metrics[name] = {"positions": len(valid[name]), "summary": summaries[name], "steps": steps}
        _report_summary(report, name, summaries[name])
    write_json(folder / "metrics.json", metrics)
    _plot(measures, folder / "skill.png")

    path = folder / "model.onnx"
    test = valid["test"]
    example = _inputs(run.cutter, test[:2])
    checked = _inputs(run.cutter, _spread(test, ONNX_CHECK_SETS))
    difference = onnx.export_and_check(model, example, checked, "forecast", path)
    report.line(f"ONNX Runtime against PyTorch: largest relative difference {difference:.1e}")
    if not difference <= onnx.TOLERANCE:
        raise ValueError(f"ONNX Runtime differs from PyTorch by {difference:.1e}")
    samples = _check_samples(run.cutter, test, path)
    contract = _contract(data, average, model, config, folder.name, difference, summaries, samples)
    write_json(folder / "model.json", contract)
    seconds = time.perf_counter() - start
    report.line(f"written {folder} in {seconds:.0f} s")
    told.end(outcome)
    return folder
