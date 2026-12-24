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
"""The scheme of the averages as TRX launches it: its settings, their validation, its run.

The dataset, the prices of a series, and the average are chosen in TRX, which
gives the average with its weights; the settings are the rest of a
``Config``. The bars back are a number, proposed as four times the period of the average, and
the horizon a fraction of them, proposed as one sixteenth, turned into bars
rounding half up (``msfx.common.factors``). The
validation checks the values, reads and checks the dataset, and counts the
valid positions of each period; the total work is the latest end before the
first validation, of each network trained (``msfx.common.schedule``).

PyTorch is imported only to run, so that proposing and validating start
quickly.

Author: Miquel Sas
"""

from pathlib import Path
from typing import Any

from msfx.averages import sets
from msfx.averages.average import Average, read
from msfx.averages.config import CONTEXT_WIDTHS, SCHEME, Config
from msfx.common import paths, schedule
from msfx.common.factors import bars
from msfx.common.progress import Progress
from msfx.common.scheme import INTEGER, NUMBER, Request, Scheme, Setting, Validation, check_values
from msfx.data import prices

SETTINGS = (
    Setting(
        "context",
        INTEGER,
        "Bars back",
        "The bars the model sees, up to the bar t included: at least the window of the average.",
        periods=CONTEXT_WIDTHS,
    ),
    Setting(
        "horizon_fraction",
        NUMBER,
        "Horizon fraction",
        "The bars after t that the model forecasts, as a fraction of the bars back.",
    ),
    Setting(
        "correction",
        INTEGER,
        "Correction",
        "1 to train a correction of the line too, kept only if it beats the price held; 0 for none.",
    ),
    Setting("batch", INTEGER, "Batch", "The positions of a training batch."),
    Setting("learning_rate", NUMBER, "Learning rate", "The initial learning rate, lowered along a cosine."),
    Setting("weight_decay", NUMBER, "Weight decay", "The weight decay of AdamW."),
    Setting("max_epochs", INTEGER, "Most epochs", "The most epochs, if the validation keeps improving."),
    Setting("validations_per_epoch", INTEGER, "Validations per epoch", "The validations along each epoch."),
    Setting("patience", INTEGER, "Patience", "The validations without improvement that stop the training."),
    Setting("seed", INTEGER, "Seed", "The seed of the weights and of the order of the batches; it names the run."),
)
"""The settings of a run, in the order of the dialog."""
LOWEST = {
    "context": 1,
    "horizon_fraction": 0.0,
    "correction": 0,
    "batch": 1,
    "learning_rate": 0.0,
    "weight_decay": 0.0,
    "max_epochs": 1,
    "validations_per_epoch": 1,
    "patience": 1,
    "seed": 0,
}
"""The lowest value of each setting."""
EXCLUDED = ("horizon_fraction", "learning_rate")
"""The settings whose lowest value is excluded."""


def propose(manifest: dict[str, Any]) -> list[dict[str, Any]]:
    """Proposes the settings for a dataset of prices.

    Args:
        manifest: The manifest of the dataset, not used: the values proposed are
            the same for every series.

    Returns:
        The settings with their values, the defaults of ``Config``; the bars back
        are those of its average, and TRX proposes them by the one chosen.
    """
    defaults = Config()
    proposed = [setting.describe(getattr(defaults, setting.name)) for setting in SETTINGS]
    return proposed


def to_config(dataset: str, average: Average, values: dict[str, Any]) -> Config:
    """Builds the settings of a run from the values checked.

    Args:
        dataset: The name of the dataset.
        average: The average.
        values: The values by name.

    Returns:
        The settings, the horizon in bars from its fraction.
    """
    given = {setting.name: values[setting.name] for setting in SETTINGS}
    floats = {setting.name: float(given[setting.name]) for setting in SETTINGS if setting.type == NUMBER}
    given.update(floats)
    horizon = bars(given["context"], given["horizon_fraction"])
    config = Config(dataset=dataset, average=average.code, horizon=horizon, **given)
    return config


def validate(root: Path, request: Request) -> Validation:
    """Validates the settings of a run.

    Args:
        root: The root of the training data.
        request: The dataset, of prices, the average and the values of the
            settings.

    Returns:
        The validation: the problems, the total work and the positions.
    """
    values = request.values
    problems = check_values(SETTINGS, LOWEST, EXCLUDED, values)
    correction = values.get("correction")
    if isinstance(correction, int) and correction > 1:
        problems.append("Correction: 0 or 1")
    if problems:
        return Validation(problems, 0, {})
    try:
        average = read(request.average)
    except (ValueError, KeyError) as exc:
        return Validation([f"the average can not be read: {exc}"], 0, {})
    folder = paths.datasets(root, prices.KIND)
    try:
        data = prices.load(request.dataset, folder)
    except (OSError, ValueError, KeyError) as exc:
        return Validation([f"the dataset can not be read: {exc}"], 0, {})
    config = to_config(request.dataset, average, values)
    least = sets.least_context(len(average.weights))
    if config.context < least:
        problems.append(f"Bars back: {config.context} bars, at least {least} for this average")
    elif config.horizon < 1:
        problems.append("Horizon fraction: no bars, at least one")
    if problems:
        return Validation(problems, 0, {})
    checks = prices.check(data)
    problems.extend(f"the dataset: {problem}" for problem in checks)
    counts = _count(data, config)
    for period, count in counts.items():
        if count == 0:
            problems.append(f"no valid positions in the {period} period with these bars back and horizon")
    blocks = sets.block_count(counts["validation"], config.horizon)
    if config.correction == 1 and blocks < sets.LEAST_BLOCKS:
        problems.append(
            f"Correction: the validation period has {blocks} blocks of bars to judge it, at least {sets.LEAST_BLOCKS}"
        )
    if problems:
        return Validation(problems, 0, counts)
    plan = schedule.schedule(counts["training"], config)
    stages = 1 + config.correction
    work = stages * plan.latest_end(0, 0, config.patience)
    return Validation(problems, work, counts)


def _count(data: prices.Dataset, config: Config) -> dict[str, int]:
    """Counts the valid positions of each period.

    Args:
        data: The dataset.
        config: The settings.

    Returns:
        The positions by period.
    """
    context = config.context
    horizon = config.horizon
    counts = {period: len(sets.positions(data, period, context, horizon)) for period in prices.PERIODS}
    return counts


def run(root: Path, request: Request, progress: Progress) -> Path:
    """Validates the settings and runs the training.

    Args:
        root: The root of the training data.
        request: The dataset, of prices, the average and the values of the
            settings.
        progress: Where the progress is told and the stop asked.

    Returns:
        The folder of the run.

    Raises:
        ValueError: If the settings have problems.
    """
    validation = validate(root, request)
    if validation.problems:
        raise ValueError("; ".join(validation.problems))
    # Imported here: PyTorch takes seconds to load.
    from msfx.averages import train

    datasets = paths.datasets(root, prices.KIND)
    average = read(request.average)
    config = to_config(request.dataset, average, request.values)
    runs = paths.runs(root, SCHEME)
    folder = train.train(config, average, datasets, runs, progress)
    return folder


AVERAGES = Scheme(name=SCHEME, kinds=(prices.KIND,), propose=propose, validate=validate, run=run, average=True)
"""The scheme of the averages."""
