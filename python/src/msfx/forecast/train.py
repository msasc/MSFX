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
"""Trains the forecast of the curve of the scenario and exports it for Java.

Run with ``uv run python -m msfx.forecast.train --root <root>`` from the
``python`` folder, the root being the one of the training data, its folder
going to the runs of the scheme; or launched from TRX, which edits the
settings (``msfx.launcher``). A run:

1. Measures the baseline B0 on the training positions, bar by bar of the
   target: the loss divides each squared error by it, so the loss is one
   minus the skill and the far bars, with larger errors, do not dominate. The
   errors of B0 are floored at a share of their mean, so the bars where B0 is
   almost exact, the oldest provisional ones, do not dominate either.
2. Trains the model on batches of training positions drawn at random,
   evaluates it on the validation positions several times per epoch, keeps
   the best version and stops when the validation does not improve.
3. Measures B0, B1 and the model on training, validation and test, bar by
   bar, with the skill against B0, and draws it: the training period tells
   what the model learned of the bars it saw, the others how it generalizes.
4. Exports the model, with its normalization, to ONNX, and checks that ONNX
   Runtime gives the outputs of PyTorch.

Everything goes to a folder of the run: the settings, the log, the history of
the validations, the metrics, the weights, the picture of the skill, and the
model for Java with its contract.

The run tells its progress (``msfx.common.progress``): the training batches
done out of the latest end, revised at each validation (``schedule``), and a
message. Asked to stop, it stops at the next batch and goes on as if the
training had ended there: the best version validated is measured and
exported; before the first validation there is nothing to measure, and only
the settings and the log remain.

Author: Miquel Sas
"""

import argparse
import copy
import csv
import time
from dataclasses import asdict
from pathlib import Path
from typing import Any

import matplotlib

matplotlib.use("Agg")

import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
import torch  # noqa: E402

from msfx.common import onnx, paths  # noqa: E402
from msfx.common.progress import STOPPED, SUCCEEDED, Progress  # noqa: E402
from msfx.common.runs import Report, create_run, write_json  # noqa: E402
from msfx.data import curves  # noqa: E402
from msfx.forecast import baselines, schedule  # noqa: E402
from msfx.forecast import sets as fs  # noqa: E402
from msfx.forecast.config import SCHEME, Config, bars  # noqa: E402
from msfx.forecast.model import CurveForecaster, normalized_errors  # noqa: E402

DISTANCE_SHARES = (0.25, 0.5, 0.75, 1.0)
"""The shares of the horizon at whose bars after t the summary reports the
skill, besides the bar t itself when the curve has provisional bars."""
ONNX_CHECK_SETS = 256
"""The test sets on which ONNX Runtime is compared with PyTorch."""
CHECK_SAMPLES = 3
"""The test positions whose forecasts the contract gives for Java to check."""
MEASURED = ("training", "validation", "test")
"""The periods measured at the end of a run. The training period shows what
the model learned of the bars it saw: a skill near zero there too means it
can not learn the task from its input; a high one with low skill on the other
periods, that it memorizes."""
CONTRACT_FORMAT = 3
"""The version of the contract of the model: 2 added the series, the periods,
the skill and the checks, so the contract stands without its dataset; 3 names
the curve by the kind of its indicator, of any indicator of the chart, and
adds the factors of the context and the horizon."""


def _tensors(sets: fs.Sets, device: torch.device) -> tuple[torch.Tensor, torch.Tensor]:
    """Converts the arrays of some sets to float32 tensors on a device.

    Args:
        sets: The sets.
        device: The device.

    Returns:
        The curve known and the target.
    """
    curve_known = torch.from_numpy(np.ascontiguousarray(sets.curve_known, dtype=np.float32)).to(device)
    target = torch.from_numpy(np.ascontiguousarray(sets.target, dtype=np.float32)).to(device)
    return curve_known, target


def _chunks(positions: np.ndarray, size: int) -> list[np.ndarray]:
    """Splits positions in chunks.

    Args:
        positions: The positions.
        size: The positions of a chunk.

    Returns:
        The chunks, in order.
    """
    count = (len(positions) + size - 1) // size
    chunks = np.array_split(positions, count)
    return chunks


def baseline_errors(data: curves.Dataset, positions: np.ndarray, config: Config) -> dict[str, np.ndarray]:
    """Measures the baselines, bar by bar of the target.

    Args:
        data: The dataset.
        positions: The positions.
        config: The settings.

    Returns:
        The mean squared errors of B0 and B1, (steps) each.
    """
    tail = data.curve_tail
    sums = {"b0": 0.0, "b1": 0.0}
    for chunk in _chunks(positions, config.chunk):
        sets = fs.cut(data, chunk, config.context, config.horizon)
        held = baselines.provisional(sets, tail, config.horizon)
        extended = baselines.slope(sets, tail, config.horizon)
        sums["b0"] = sums["b0"] + baselines.squared_errors(held, sets)
        sums["b1"] = sums["b1"] + baselines.squared_errors(extended, sets)
    means = {name: total / len(positions) for name, total in sums.items()}
    return means


def model_errors(
    model: CurveForecaster, data: curves.Dataset, positions: np.ndarray, config: Config, device: torch.device
) -> np.ndarray:
    """Measures the model, bar by bar of the target.

    Args:
        model: The model.
        data: The dataset.
        positions: The positions.
        config: The settings.
        device: The device of the model.

    Returns:
        The mean squared errors, (steps).
    """
    model.eval()
    total = torch.zeros(data.curve_tail + config.horizon, dtype=torch.float64, device=device)
    with torch.no_grad():
        for chunk in _chunks(positions, config.chunk):
            sets = fs.cut(data, chunk, config.context, config.horizon)
            curve_known, target = _tensors(sets, device)
            forecast = model(curve_known)
            errors = normalized_errors(forecast, target, curve_known)
            total += torch.sum(errors.double() ** 2, dim=0)
    model.train()
    means = total.cpu().numpy() / len(positions)
    return means


def floored(errors: np.ndarray, share: float) -> np.ndarray:
    """Floors the errors of B0 at a share of their mean.

    Args:
        errors: The mean squared errors of B0, bar by bar.
        share: The floor, as a share of their mean.

    Returns:
        The errors, none below the floor.
    """
    floor = share * float(np.mean(errors))
    values = np.maximum(errors, floor)
    return values


def _offsets(data: curves.Dataset, config: Config) -> np.ndarray:
    """Returns the bars of the target relative to t.

    Args:
        data: The dataset.
        config: The settings.

    Returns:
        The offsets, from -(tail - 1) to the horizon.
    """
    offsets = np.arange(-(data.curve_tail - 1), config.horizon + 1)
    return offsets


def _distances(offsets: np.ndarray, horizon: int) -> list[int]:
    """Returns the bars after t whose skill the summary reports.

    Args:
        offsets: The offsets of the target bars relative to t.
        horizon: The bars of the horizon.

    Returns:
        The bar t itself if it is a target bar, then the bars at the shares of
        the horizon, like 24, 47, 71 and 94 for a horizon of 94, without
        repeating one.
    """
    distances = [0] if offsets[0] <= 0 else []
    for share in DISTANCE_SHARES:
        distance = max(1, bars(horizon, share))
        if distance not in distances:
            distances.append(distance)
    return distances


def _summary(skill: np.ndarray, offsets: np.ndarray, horizon: int) -> dict[str, float]:
    """Summarizes a skill: at some distances after t and over each part.

    Args:
        skill: The skill, bar by bar.
        offsets: The offsets of the target bars relative to t.
        horizon: The bars of the horizon.

    Returns:
        The skill at each distance, and its mean over the provisional part (up
        to t), if the curve has one, and over the future part (after t).
    """
    summary = {}
    for distance in _distances(offsets, horizon):
        index = int(np.nonzero(offsets == distance)[0][0])
        summary[f"t+{distance}"] = float(skill[index])
    provisional = offsets <= 0
    future = offsets > 0
    if np.any(provisional):
        summary["provisional"] = float(np.mean(skill[provisional]))
    summary["future"] = float(np.mean(skill[future]))
    return summary


def _period_metrics(
    model: CurveForecaster, data: curves.Dataset, positions: np.ndarray, config: Config, device: torch.device
) -> dict[str, Any]:
    """Measures B0, B1 and the model on a period.

    Args:
        model: The model.
        data: The dataset.
        positions: The positions of the period.
        config: The settings.
        device: The device of the model.

    Returns:
        The errors and the skills, bar by bar, and their summaries.
    """
    offsets = _offsets(data, config)
    errors = baseline_errors(data, positions, config)
    errors["model"] = model_errors(model, data, positions, config, device)
    skill = {name: 1 - errors[name] / errors["b0"] for name in ("b1", "model")}
    metrics = {
        "positions": len(positions),
        "errors": {name: values.tolist() for name, values in errors.items()},
        "skill": {name: values.tolist() for name, values in skill.items()},
        "summary": {name: _summary(values, offsets, config.horizon) for name, values in skill.items()},
    }
    return metrics


def _plot(metrics: dict[str, Any], offsets: np.ndarray, path: Path) -> None:
    """Draws the skill against B0 of the model and of B1, bar by bar.

    The skill is drawn from -1: below it, at the oldest bars where B0 is almost
    exact, any error is a large share of B0's and the curve would hide the rest.

    Args:
        metrics: The metrics of the periods.
        offsets: The offsets of the target bars relative to t.
        path: The image file.
    """
    figure, axes = plt.subplots(1, len(MEASURED), figsize=(18, 4.5), sharey=True)
    for axis, period in zip(axes, MEASURED, strict=True):
        skill = metrics[period]["skill"]
        axis.plot(offsets, skill["model"], label="model")
        axis.plot(offsets, skill["b1"], label="B1 slope", linestyle="--")
        axis.axhline(0, color="gray", linewidth=0.8)
        axis.axvline(0, color="gray", linewidth=0.8, linestyle=":")
        axis.set_ylim(-1, 1.05)
        axis.set_title(f"{period}: skill against B0")
        axis.set_xlabel("bars from t")
        axis.grid(alpha=0.3)
    axes[0].set_ylabel("skill")
    axes[0].legend()
    figure.tight_layout()
    figure.savefig(path, dpi=120)
    plt.close(figure)


def export_onnx(
    model: CurveForecaster, data: curves.Dataset, positions: np.ndarray, config: Config, folder: Path
) -> float:
    """Exports the model to ONNX and checks it against PyTorch.

    Args:
        model: The model.
        data: The dataset.
        positions: Positions to check on, the first ones taken.
        config: The settings.
        folder: The folder of the run.

    Returns:
        The largest relative difference between ONNX Runtime and PyTorch.
    """
    cpu = torch.device("cpu")
    example = fs.cut(data, positions[:2], config.context, config.horizon)
    example_curve, _ = _tensors(example, cpu)
    checked = fs.cut(data, positions[:ONNX_CHECK_SETS], config.context, config.horizon)
    checked_curve, _ = _tensors(checked, cpu)
    path = folder / "model.onnx"
    difference = onnx.export_and_check(
        model, {"curve_known": example_curve}, {"curve_known": checked_curve}, "forecast", path
    )
    return difference


def _check_samples(data: curves.Dataset, positions: np.ndarray, config: Config, folder: Path) -> list[dict[str, Any]]:
    """Forecasts some test positions with the exported model, for Java to check.

    The forecasts are those of ONNX Runtime on the CPU, the runtime Java uses:
    Java computes the curve known at each position from its own bars, runs the
    model and must find the same forecast.

    Args:
        data: The dataset.
        positions: The test positions.
        config: The settings.
        folder: The folder of the run.

    Returns:
        For each sample, the time of the bar t, UTC milliseconds, and the
        forecast.
    """
    chosen = np.unique(positions[np.linspace(0, len(positions) - 1, CHECK_SAMPLES).astype(int)])
    sets = fs.cut(data, chosen, config.context, config.horizon)
    curve_known = np.ascontiguousarray(sets.curve_known, dtype=np.float32)
    forecasts = onnx.run(folder / "model.onnx", {"curve_known": curve_known}, "forecast")
    samples = []
    for row, t in enumerate(chosen):
        sample = {"time": int(data.time[t]), "forecast": [float(value) for value in forecasts[row]]}
        samples.append(sample)
    return samples


def _periods(data: curves.Dataset) -> list[dict[str, Any]]:
    """Describes the periods of the calendar cut of the dataset.

    Args:
        data: The dataset.

    Returns:
        For each period, its name, its dates as the manifest gives them, and the
        times of its first and last bar, UTC milliseconds.
    """
    periods = []
    for name in curves.PERIODS:
        period = data.period(name)
        entry = data.manifest["cut"][name]
        described = {
            "name": name,
            "from": entry["from"],
            "to": entry["to"],
            "firstTime": int(data.time[period.start]),
            "lastTime": int(data.time[period.end - 1]),
        }
        periods.append(described)
    return periods


def _contract(
    data: curves.Dataset,
    config: Config,
    folder: Path,
    difference: float,
    metrics: dict[str, Any],
    samples: list[dict[str, Any]],
) -> dict[str, Any]:
    """Describes the exported model for Java, all of it, without its dataset.

    Args:
        data: The dataset.
        config: The settings.
        folder: The folder of the run.
        difference: The largest relative difference of ONNX Runtime against
            PyTorch.
        metrics: The metrics of the validation and test periods.
        samples: The forecasts of some test positions, for Java to check.

    Returns:
        The contract: the series and the curve, the input, the output, the
        periods of the dataset, the skill and the checks.
    """
    tail = data.curve_tail
    indicator = data.manifest["indicator"]
    series = data.manifest["series"]
    contract = {
        "format": CONTRACT_FORMAT,
        "run": folder.name,
        "dataset": config.dataset,
        "series": {
            "server": series["server"],
            "instrument": series["instrument"],
            "timeFrame": series["timeFrame"],
        },
        "curve": {"kind": indicator["kind"], "period": indicator["period"]},
        "context": config.context,
        "horizon": config.horizon,
        "contextFactor": config.context_factor,
        "horizonFactor": config.horizon_factor,
        "tail": tail,
        "seed": config.seed,
        "periods": _periods(data),
        "skill": {period: metrics[period]["summary"]["model"] for period in ("validation", "test")},
        "checks": samples,
        "input": {
            "name": "curve_known",
            "dtype": "float32",
            "shape": ["batch", config.context],
            "description": "the curve of bars t - context + 1 to t as known at t: final, then its provisional tail",
        },
        "output": {
            "name": "forecast",
            "dtype": "float32",
            "shape": ["batch", tail + config.horizon],
            "description": f"the final curve of bars t - {tail} + 1 to t + {config.horizon}, as prices",
        },
        "onnxCheck": {"sets": ONNX_CHECK_SETS, "largestRelativeDifference": difference},
    }
    return contract


def run_name(config: Config) -> str:
    """Returns what the name of a run tells after its moment.

    Args:
        config: The settings.

    Returns:
        The dataset and the seed, like TD-EURUSD-H01-TS377-s0, so that two runs of
        one dataset started at the same second differ by their seed.
    """
    name = f"{config.dataset}-s{config.seed}"
    return name


def train(config: Config, datasets: Path, runs: Path, progress: Progress | None = None) -> Path:
    """Trains, measures and exports a model.

    Args:
        config: The settings.
        datasets: The folder of the datasets of curves.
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
    generator = np.random.default_rng(config.seed)
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    data = curves.load(config.dataset, datasets)
    folder = create_run(runs, run_name(config))
    told.run(folder)
    report = Report(folder)
    settings = asdict(config)
    settings["device"] = str(device)
    settings["torch"] = torch.__version__
    write_json(folder / "config.json", settings)

    positions = {name: fs.positions(data, name, config.context, config.horizon) for name in curves.PERIODS}
    model = CurveForecaster(config.context, data.curve_tail, config.horizon).to(device)
    weights = sum(parameter.numel() for parameter in model.parameters())
    report.line(f"run {folder.name}, dataset {config.dataset}, device {device}")
    sizes = ", ".join(f"{name} {len(values):,}" for name, values in positions.items())
    report.line(f"positions: {sizes}; model {weights:,} weights")

    reference = floored(baseline_errors(data, positions["training"], config)["b0"], config.loss_floor)
    loss_weights = torch.from_numpy(1 / reference).float().to(device)
    validation_reference = floored(baseline_errors(data, positions["validation"], config)["b0"], config.loss_floor)
    optimizer = torch.optim.AdamW(model.parameters(), lr=config.learning_rate, weight_decay=config.weight_decay)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=config.max_epochs)

    plan = schedule.schedule(len(positions["training"]), config)
    told.total(plan.latest_end(0, 0, config.patience))
    told.message(f"epoch 1 of at most {config.max_epochs}, before the first validation")
    history_path = folder / "history.csv"
    with history_path.open("w", newline="", encoding="utf-8") as file:
        csv.writer(file).writerow(["epoch", "loss", "validation_skill", "learning_rate", "seconds"])
    best_skill = -np.inf
    best_point = 0.0
    best_state = copy.deepcopy(model.state_dict())
    since_best = 0
    validated = 0
    done = 0
    point = 0.0
    patience_out = False
    asked_to_stop = False
    model.train()
    for epoch in range(1, config.max_epochs + 1):
        order = generator.permutation(positions["training"])
        batches = _chunks(order, config.batch)
        learning_rate = scheduler.get_last_lr()[0]
        losses = []
        point_start = time.perf_counter()
        for index, batch in enumerate(batches):
            if told.stop_requested():
                asked_to_stop = True
                break
            sets = fs.cut(data, batch, config.context, config.horizon)
            curve_known, target = _tensors(sets, device)
            forecast = model(curve_known)
            errors = normalized_errors(forecast, target, curve_known)
            loss = torch.mean(errors**2 * loss_weights)
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
            losses.append(loss.detach())
            done += 1
            told.done(done)
            if index not in plan.points:
                continue

            point = epoch - 1 + (index + 1) / len(batches)
            loss_value = float(torch.stack(losses).mean())
            losses = []
            validation_errors = model_errors(model, data, positions["validation"], config, device)
            validation_skill = float(1 - np.mean(validation_errors / validation_reference))
            seconds = time.perf_counter() - point_start
            point_start = time.perf_counter()
            validated += 1
            improved = validation_skill > best_skill
            if improved:
                best_skill = validation_skill
                best_point = point
                best_state = copy.deepcopy(model.state_dict())
                since_best = 0
            else:
                since_best += 1
            mark = "best" if improved else "    "
            report.line(
                f"epoch {point:>6.2f}/{config.max_epochs}  loss {loss_value:.4f}  "
                f"validation skill {validation_skill:+.4f}  {mark}  {seconds:.0f} s"
            )
            with history_path.open("a", newline="", encoding="utf-8") as file:
                row = [f"{point:.2f}", f"{loss_value:.6f}", f"{validation_skill:.6f}", f"{learning_rate:.6g}"]
                row.append(f"{seconds:.1f}")
                csv.writer(file).writerow(row)
            told.total(plan.latest_end(validated, since_best, config.patience))
            told.message(
                f"epoch {point:.2f} of at most {config.max_epochs}, validation skill {validation_skill:+.4f}, "
                f"best {best_skill:+.4f} at epoch {best_point:.2f}"
            )
            if since_best >= config.patience:
                patience_out = True
                break
        scheduler.step()
        if patience_out:
            report.line(
                f"stopped at epoch {point:.2f}: no improvement in {config.patience} validations, "
                f"best at epoch {best_point:.2f}"
            )
            break
        if asked_to_stop:
            break

    outcome = STOPPED if asked_to_stop else SUCCEEDED
    if asked_to_stop and validated == 0:
        report.line(f"stopped when asked after {done} batches, before the first validation: nothing to measure")
        told.end(outcome)
        return folder
    if asked_to_stop:
        report.line(f"stopped when asked after {done} batches, best at epoch {best_point:.2f}")
    told.message("measuring and exporting the best version")
    model.load_state_dict(best_state)
    torch.save(best_state, folder / "model.pt")
    offsets = _offsets(data, config)
    metrics: dict[str, Any] = {"offsets": offsets.tolist(), "bestEpoch": best_point}
    for period in MEASURED:
        metrics[period] = _period_metrics(model, data, positions[period], config, device)
    write_json(folder / "metrics.json", metrics)
    _plot(metrics, offsets, folder / "skill.png")
    for period in MEASURED:
        for name, label in (("model", "model"), ("b1", "B1 slope")):
            summary = metrics[period]["summary"][name]
            parts = "  ".join(f"{key} {value:+.3f}" for key, value in summary.items())
            report.line(f"{period} skill, {label}: {parts}")

    difference = export_onnx(model, data, positions["test"], config, folder)
    report.line(f"ONNX Runtime against PyTorch: largest relative difference {difference:.1e}")
    if not difference <= onnx.TOLERANCE:
        raise ValueError(f"ONNX Runtime differs from PyTorch by {difference:.1e}")
    samples = _check_samples(data, positions["test"], config, folder)
    write_json(folder / "model.json", _contract(data, config, folder, difference, metrics, samples))
    minutes = (time.perf_counter() - start) / 60
    report.line(f"written {folder} in {minutes:.1f} min")
    told.end(outcome)
    return folder


def main() -> None:
    """Trains the model of the scenario, in the root given by ``--root``."""
    parser = argparse.ArgumentParser(prog="msfx.forecast.train", description="Trains the model of the scenario.")
    paths.add_root_argument(parser)
    arguments = parser.parse_args()
    root = arguments.root
    datasets = paths.datasets(root, curves.KIND)
    runs = paths.runs(root, SCHEME)
    train(Config(), datasets, runs)


if __name__ == "__main__":
    main()
