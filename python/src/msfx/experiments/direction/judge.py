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
"""The gain of a forecast and the rules to accept a source.

The gain is one less the squared error of the forecast divided by that of the
price held, which forecasts no change: zero is as good as nothing. The rules
are those of docs/direction-search.md, section 6, fixed before any result.

Consecutive positions share their changes and the currencies move together, so
an interval is estimated on blocks of positions with all their currencies,
drawn again at random.

Author: Miquel Sas
"""

from dataclasses import dataclass
from functools import lru_cache

import numpy as np

from msfx.experiments.direction.quotes import CURRENCIES
from msfx.experiments.direction.samples import Samples, Window

BLOCK = 500
"""The positions of a block."""
DRAWS = 10_000
"""The times the blocks are drawn to estimate an interval."""
INTERVAL = (0.01, 0.99)
"""The quantiles of the ends of an interval, of 98 %."""
LEAST_WINDOWS = 6
"""The least tests with a gain."""
LEAST_CURRENCIES = 4
"""The least currencies with a gain."""


@dataclass(frozen=True)
class Measured:
    """The measures of a forecast over all the tests.

    Attributes:
        gain: The gain.
        interval: The ends of its interval of 98 %.
        direction: The share of the changes whose direction is right, over
            those with a forecast; not a number if there is none.
        windows: The gain of each test.
        currencies: The gain of each currency.
        day: The gain without the bars around the end of the day.
        day_interval: The ends of its interval.
    """

    gain: float
    interval: tuple[float, float]
    direction: float
    windows: dict[str, float]
    currencies: dict[str, float]
    day: float
    day_interval: tuple[float, float]


@lru_cache(maxsize=4)
def draws(count: int) -> np.ndarray:
    """Draws the blocks, always the same ones.

    Args:
        count: The blocks.

    Returns:
        The times each block comes out in each draw, (draws, blocks).
    """
    generator = np.random.default_rng(0)
    times = generator.multinomial(count, np.full(count, 1 / count), size=DRAWS)
    return times.astype(np.float64)


def interval(saved: np.ndarray, held: np.ndarray) -> tuple[float, float]:
    """Estimates the interval of a gain.

    Args:
        saved: The squared error saved at each position, in order.
        held: The squared error of the price held.

    Returns:
        The ends of the interval of 98 %.
    """
    starts = np.arange(0, len(saved), BLOCK)
    tops = np.add.reduceat(saved, starts)
    bottoms = np.add.reduceat(held, starts)
    drawn = draws(len(starts))
    gains = (drawn @ tops) / (drawn @ bottoms)
    low, high = np.quantile(gains, INTERVAL)
    return float(low), float(high)


def measure(samples: Samples, windows: list[Window], forecast: np.ndarray) -> Measured:
    """Measures a forecast.

    Args:
        samples: The samples.
        windows: The windows.
        forecast: The forecasts, (n, currencies), at least those of the tests.

    Returns:
        The measures.
    """
    tests = np.concatenate([np.arange(window.test.start, window.test.stop) for window in windows])
    names = np.concatenate([np.full(window.test.stop - window.test.start, window.name) for window in windows])
    target = samples.target[tests]
    values = forecast[tests]
    held = target * target
    saved = held - (target - values) ** 2
    told = (values != 0) & (target != 0)
    right = np.sign(values) == np.sign(target)
    kept = ~samples.day_end[tests]
    saved_all, held_all = np.sum(saved, axis=1), np.sum(held, axis=1)
    measured = Measured(
        gain=float(np.sum(saved) / np.sum(held)),
        interval=interval(saved_all, held_all),
        direction=float(np.mean(right[told])) if np.any(told) else float("nan"),
        windows={w.name: float(np.sum(saved[names == w.name]) / np.sum(held[names == w.name])) for w in windows},
        currencies={name: float(np.sum(saved[:, i]) / np.sum(held[:, i])) for i, name in enumerate(CURRENCIES)},
        day=float(np.sum(saved[kept]) / np.sum(held[kept])),
        day_interval=interval(saved_all[kept], held_all[kept]),
    )
    return measured


def rules(real: Measured, own: Measured, controls: list[Measured]) -> dict[str, bool]:
    """Applies the rules to a model.

    Args:
        real: The model that sees the other currencies.
        own: The same model with only the currency itself.
        controls: The same model with the other currencies moved to other
            dates.

    Returns:
        Whether it meets each rule; the source is accepted if it meets all.
    """
    result = {
        "1 the interval of the gain is above zero": real.interval[0] > 0,
        "2 better than without the other currencies": real.gain > own.gain,
        "3 a gain in most tests and currencies": (
            sum(gain > 0 for gain in real.windows.values()) >= LEAST_WINDOWS
            and sum(gain > 0 for gain in real.currencies.values()) >= LEAST_CURRENCIES
        ),
        "4 it holds without the end of the day": real.day_interval[0] > 0,
        "5 better than all the controls": all(real.gain > control.gain for control in controls),
    }
    return result
