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
"""The forecast scheme as TRX launches it: its settings, their validation, its run.

The settings are those of a ``Config`` but the dataset, chosen in TRX, and
the size of the evaluation chunks, which is not a setting of the training.
The context and the horizon are given as factors of the width of the curve
of the dataset, proposed as those of the scenario, 4 and 1.5, and turned into
bars rounding half up (``config.bars``); the rest are proposed as the
defaults of ``Config``. The validation checks the values, reads and checks
the dataset, checks the bars of the context and the horizon, and counts the
valid positions of each period; the total work is the latest end before the
first validation (``schedule``).

PyTorch is imported only to run, so that proposing and validating start
quickly.

Author: Miquel Sas
"""

from dataclasses import fields
from pathlib import Path
from typing import Any

from msfx.common import paths
from msfx.common.progress import Progress
from msfx.common.scheme import INTEGER, NUMBER, Scheme, Setting, Validation
from msfx.data import curves
from msfx.forecast import baselines, schedule
from msfx.forecast import sets as fs
from msfx.forecast.config import SCHEME, Config, bars

SETTINGS = (
    Setting(
        "context_factor",
        NUMBER,
        "Context factor",
        "The bars the model sees, up to the bar t included, as a factor of the width of the curve.",
    ),
    Setting(
        "horizon_factor",
        NUMBER,
        "Horizon factor",
        "The bars after t that the model forecasts, as a factor of the width of the curve.",
    ),
    Setting("batch", INTEGER, "Batch", "The positions of a training batch."),
    Setting("learning_rate", NUMBER, "Learning rate", "The initial learning rate, lowered along a cosine."),
    Setting("weight_decay", NUMBER, "Weight decay", "The weight decay of AdamW."),
    Setting("max_epochs", INTEGER, "Most epochs", "The most epochs, if the validation keeps improving."),
    Setting("validations_per_epoch", INTEGER, "Validations per epoch", "The validations along each epoch."),
    Setting("patience", INTEGER, "Patience", "The validations without improvement that stop the training."),
    Setting(
        "loss_floor",
        NUMBER,
        "Loss floor",
        "The floor of the errors of B0 that weigh the loss, as a share of their mean.",
    ),
    Setting("seed", INTEGER, "Seed", "The seed of the weights and of the order of the batches; it names the run."),
)
"""The settings of a run, in the order of the dialog."""
LOWEST = {
    "context_factor": 0.0,
    "horizon_factor": 0.0,
    "batch": 1,
    "learning_rate": 0.0,
    "weight_decay": 0.0,
    "max_epochs": 1,
    "validations_per_epoch": 1,
    "patience": 1,
    "loss_floor": 0.0,
    "seed": 0,
}
"""The lowest value of each setting: included for the integers and the
weight decay and loss floor, excluded for the factors and the learning rate;
the bars of the factors are checked against the dataset."""
EXCLUDED = ("context_factor", "horizon_factor", "learning_rate")
"""The settings whose lowest value is excluded."""
LEAST_CONTEXT = baselines.SLOPE_BARS + 1
"""The fewest bars of the context: the bars over which B1 measures the last
slope, and the bar before them."""


def propose(manifest: dict[str, Any]) -> list[dict[str, Any]]:
    """Proposes the settings for a dataset of a curve.

    Args:
        manifest: The manifest of the dataset, not used: the factors proposed
            are those of the scenario, whatever the width of the curve.

    Returns:
        The settings with their values, the defaults of ``Config``.
    """
    defaults = Config()
    values = {field.name: getattr(defaults, field.name) for field in fields(Config)}
    proposed = [setting.describe(values[setting.name]) for setting in SETTINGS]
    return proposed


def _check_values(values: dict[str, Any]) -> list[str]:
    """Checks the type and the range of each value.

    Args:
        values: The values by name.

    Returns:
        The problems, in plain words.
    """
    problems = []
    for setting in SETTINGS:
        value = values.get(setting.name)
        lowest = LOWEST[setting.name]
        if setting.type == INTEGER:
            right = isinstance(value, int) and not isinstance(value, bool) and value >= lowest
            if not right:
                problems.append(f"{setting.label}: a whole number of at least {lowest}")
            continue
        number = isinstance(value, int | float) and not isinstance(value, bool)
        if setting.name in EXCLUDED:
            right = number and value > lowest
            if not right:
                problems.append(f"{setting.label}: a number greater than {lowest}")
            continue
        right = number and value >= lowest
        if not right:
            problems.append(f"{setting.label}: a number of at least {lowest}")
    return problems


def to_config(dataset: str, width: int, values: dict[str, Any]) -> Config:
    """Builds the settings of a run from the values checked.

    Args:
        dataset: The name of the dataset.
        width: The width of the curve of the dataset.
        values: The values by name.

    Returns:
        The settings, the context and the horizon in bars from their factors,
        the evaluation chunks as the default.
    """
    given = {setting.name: values[setting.name] for setting in SETTINGS}
    floats = {setting.name: float(given[setting.name]) for setting in SETTINGS if setting.type == NUMBER}
    given.update(floats)
    context = bars(width, given["context_factor"])
    horizon = bars(width, given["horizon_factor"])
    config = Config(dataset=dataset, context=context, horizon=horizon, **given)
    return config


def validate(root: Path, dataset: str, values: dict[str, Any]) -> Validation:
    """Validates the settings of a run.

    Args:
        root: The root of the training data.
        dataset: The name of the dataset, a dataset of a curve.
        values: The values of the settings by name.

    Returns:
        The validation: the problems, the total work and the positions.
    """
    problems = _check_values(values)
    if problems:
        return Validation(problems, 0, {})
    folder = paths.datasets(root, curves.KIND)
    try:
        data = curves.load(dataset, folder)
    except (OSError, ValueError, KeyError) as exc:
        return Validation([f"the dataset can not be read: {exc}"], 0, {})
    config = to_config(dataset, data.width, values)
    least = max(data.curve_tail, LEAST_CONTEXT)
    if config.context < least:
        problems.append(f"Context factor: {config.context} bars, at least {least} for this curve")
    if config.horizon < 1:
        problems.append("Horizon factor: no bars, at least one")
    if problems:
        return Validation(problems, 0, {})
    checks = curves.check(data)
    problems.extend(f"the dataset: {problem}" for problem in checks)
    positions = {}
    for period in curves.PERIODS:
        valid = fs.positions(data, period, config.context, config.horizon)
        positions[period] = len(valid)
        if len(valid) == 0:
            problems.append(f"no valid positions in the {period} period with this context and horizon")
    if problems:
        return Validation(problems, 0, positions)
    plan = schedule.schedule(positions["training"], config)
    work = plan.latest_end(0, 0, config.patience)
    return Validation(problems, work, positions)


def run(root: Path, dataset: str, values: dict[str, Any], progress: Progress) -> Path:
    """Validates the settings and runs the training.

    Args:
        root: The root of the training data.
        dataset: The name of the dataset, a dataset of a curve.
        values: The values of the settings by name.
        progress: Where the progress is told and the stop asked.

    Returns:
        The folder of the run.

    Raises:
        ValueError: If the settings have problems.
    """
    validation = validate(root, dataset, values)
    if validation.problems:
        raise ValueError("; ".join(validation.problems))
    # Imported here: PyTorch takes seconds to load, and only the run needs it.
    from msfx.forecast import train

    datasets = paths.datasets(root, curves.KIND)
    data = curves.load(dataset, datasets)
    config = to_config(dataset, data.width, values)
    runs = paths.runs(root, SCHEME)
    folder = train.train(config, datasets, runs, progress)
    return folder


FORECAST = Scheme(name=SCHEME, kinds=(curves.KIND,), propose=propose, validate=validate, run=run)
"""The forecast scheme."""
