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
"""A whole trial of the source: a model, its reference and its controls.

Author: Miquel Sas
"""

from dataclasses import dataclass

import numpy as np
import torch

from msfx.experiments.direction import linear, network
from msfx.experiments.direction.judge import Measured, measure, rules
from msfx.experiments.direction.quotes import Quotes
from msfx.experiments.direction.samples import build, windows

HORIZON = 14
"""The bars of the change that decides."""
INFORMATION = (4, 44)
"""The bars of the changes reported only as information."""
LINEAR_CONTROLS = 20
"""The controls of the linear model."""
NETWORK_CONTROLS = 5
"""The controls of the network."""
WEEK = 120
"""The bars of a week: a control moves the currencies by whole weeks, so the
hours of the day stay close to their own."""
YEAR = 52 * WEEK
"""The least bars by which a control moves the currencies."""


@dataclass(frozen=True)
class Trial:
    """The result of a model.

    Attributes:
        real: The model that sees the other currencies.
        own: The same model with only the currency itself.
        controls: The same model with the other currencies moved.
        rules: Whether it meets each rule, empty without controls.
    """

    real: Measured
    own: Measured
    controls: list[Measured]
    rules: dict[str, bool]

    @property
    def accepted(self) -> bool:
        """Whether the source is accepted by this model."""
        return len(self.rules) > 0 and all(self.rules.values())


def moved(positions: int, count: int) -> list[int]:
    """Returns how much the controls move the other currencies.

    Args:
        positions: The positions.
        count: The controls.

    Returns:
        The positions of each control, whole weeks, spread evenly between a
        year and all the positions but a year.
    """
    steps = np.linspace(YEAR, positions - YEAR, count) if count > 0 else np.array([])
    return [int(step // WEEK * WEEK) for step in steps]


def attempt(quotes: Quotes, model: str, horizon: int, controls: int, device: torch.device) -> Trial:
    """Tries the source with a model.

    Args:
        quotes: The quotes.
        model: linear or network.
        horizon: The bars of the change to forecast.
        controls: The controls, zero to apply no rules.
        device: The device of the network.

    Returns:
        The trial.
    """
    samples = build(quotes, horizon)
    tests = windows(samples)
    shifts: list[int | None] = [0, None, *moved(len(samples.time), controls)]
    if model == "linear":
        forecasts = (linear.forecast(samples, tests, shift) for shift in shifts)
    elif model == "network":
        forecasts = iter(network.forecast(samples, tests, shifts, device))
    else:
        raise ValueError(f"There is no model {model}")
    measured = [measure(samples, tests, values) for values in forecasts]
    real, own, others = measured[0], measured[1], measured[2:]
    met = rules(real, own, others) if controls > 0 else {}
    return Trial(real=real, own=own, controls=others, rules=met)
