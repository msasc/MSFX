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
"""Prices with nothing to find, or with a weak direction planted.

The real changes of each bar, of all the currencies, are multiplied by the same
random sign: the volatility and how the currencies move together stay, and any
relation between a bar and the next ones is lost. Then, if asked, each
currency receives part of what the others moved before, spread over some bars.
Nothing of a real relation can be seen with them, so the method is checked
before looking at any real result.

Author: Miquel Sas
"""

from dataclasses import dataclass

import numpy as np

from msfx.experiments.direction.quotes import Quotes
from msfx.experiments.direction.samples import volatility

HALVES = 10
"""The times the strength of what is planted is adjusted."""


@dataclass(frozen=True)
class Planted:
    """Prices with a direction planted.

    Attributes:
        quotes: The quotes.
        gain: The gain of who knew what was planted.
        direction: The share of the changes whose direction it would tell.
    """

    quotes: Quotes
    gain: float
    direction: float


def plant(quotes: Quotes, direction: float, reach: int, horizon: int, generator: np.random.Generator) -> Planted:
    """Makes prices with a direction planted.

    Args:
        quotes: The real quotes.
        direction: The share of the changes whose direction is told by what is
            planted, a half for nothing.
        reach: The bars over which a move of the others reaches a currency.
        horizon: The bars of the change to forecast.
        generator: The random numbers.

    Returns:
        The prices, with the real times.
    """
    logs = np.log(quotes.closes)
    changes = np.diff(logs, axis=0, prepend=logs[:1])
    changes *= generator.choice([-1.0, 1.0], size=(len(changes), 1))
    count = changes.shape[1]
    unit = volatility(changes)
    before = np.concatenate([unit[:1], unit[:-1]])
    # Which others move each currency, and how much: random, never itself.
    weights = generator.standard_normal((count, count))
    np.fill_diagonal(weights, 0)
    pushes = (changes / before) @ weights.T
    drift = np.zeros_like(pushes)
    known = np.zeros_like(pushes)
    for lag in range(1, reach + 1):
        drift[lag:] += pushes[:-lag] / reach
    # What is known at a bar of the drift of the next ones, all in the horizon.
    for age in range(reach):
        ahead = min(horizon, reach - age)
        known[age:] += pushes[: len(pushes) - age] * ahead / reach
    sums = np.cumsum(changes, axis=0)
    after = (sums[horizon:] - sums[:-horizon]) / unit[:-horizon]
    scales = np.sqrt(np.mean(after**2, axis=0) / np.mean(known**2, axis=0))
    low, high = 0.0, 0.5
    planted, share, right = sums, 0.0, 0.5
    # The strength that tells the direction asked, found by halves.
    for _ in range(HALVES if direction > 0.5 else 0):
        strength = (low + high) / 2
        planted = np.cumsum(changes + drift * strength * scales * before, axis=0)
        told = known[:-horizon] * strength * scales
        target = (planted[horizon:] - planted[:-horizon]) / unit[:-horizon]
        share = float(1 - np.sum((target - told) ** 2) / np.sum(target**2))
        right = float(np.mean(np.sign(told) == np.sign(target)))
        if right < direction:
            low = strength
        else:
            high = strength
    closes = np.exp(logs[0] + planted)
    return Planted(quotes=Quotes(time=quotes.time, closes=closes), gain=share, direction=right)
