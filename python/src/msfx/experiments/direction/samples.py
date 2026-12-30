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
"""What a model sees at a bar, what it forecasts, and the periods.

Everything is in units of the volatility at the bar, known at it, so the
currencies and the years can be learned together. At bar t a model sees the
moves of the price over the last bar, the 3 before, the 12 before and the 48
before, each divided by the square root of its bars. It forecasts the change
from the close of t to the close of some bars later.

The moves and the changes are cut at ``LIMIT`` deviations: without it, one
hour like that of 2015-01-15, when the Swiss franc was released, would decide
the result of years.

Author: Miquel Sas
"""

from dataclasses import dataclass
from zoneinfo import ZoneInfo

import numpy as np

from msfx.experiments.direction.quotes import CLOSED, Quotes

BACK = (0, 1, 4, 16, 64)
"""The edges, in bars back from t, of the moves a model sees."""
SPAN = 200
"""The bars back at which a change counts a third as much as the last one in
the volatility."""
WARMUP = 1000
"""The first bars, left out: their volatility is not settled."""
LIMIT = 6.0
"""The most deviations of a move or a change."""
FIRST_TEST = 2009
"""The first year of test."""
TEST_YEARS = 2
"""The years of each test."""
DAY_END_HOURS = (16, 17, 18)
"""The hours of New York around the end of its day, where the spread widens."""


@dataclass(frozen=True)
class Samples:
    """The positions of all the currencies.

    Attributes:
        time: The start of the bar t, datetime64[ms], (n).
        end: The start of the last bar of the change, datetime64[ms], (n).
        moves: The moves up to t, (n, currencies, moves).
        target: The change after t, (n, currencies).
        day_end: Whether t is around the end of the day in New York, (n).
    """

    time: np.ndarray
    end: np.ndarray
    moves: np.ndarray
    target: np.ndarray
    day_end: np.ndarray


@dataclass(frozen=True)
class Window:
    """A test and what is learned before it, as ranges of positions.

    No change of a range reaches the next one.

    Attributes:
        name: The years of the test.
        years: The positions of each year before the test.
        test: The positions of the test.
    """

    name: str
    years: tuple[slice, ...]
    test: slice


def volatility(changes: np.ndarray) -> np.ndarray:
    """Returns the deviation of the change of a bar, known at each bar.

    Args:
        changes: The changes of the log of the closes, (n, currencies).

    Returns:
        The exponential mean of the squares of the changes up to each bar, its
        square root, (n, currencies).
    """
    keep = np.exp(-1 / SPAN)
    squares = changes * changes * (1 - keep)
    variances = np.empty_like(squares)
    variance = np.mean(changes[:SPAN] ** 2, axis=0)
    for index in range(len(squares)):
        variance = variance * keep + squares[index]
        variances[index] = variance
    return np.sqrt(variances)


def day_ends(time: np.ndarray) -> np.ndarray:
    """Tells the bars around the end of the day in New York.

    Args:
        time: The start of the bars, datetime64[ms], UTC.

    Returns:
        Whether each bar starts from 16:00 to 18:59 in New York.
    """
    zone = ZoneInfo("America/New_York")
    utc = ZoneInfo("UTC")
    moments = time.astype("datetime64[s]").tolist()
    hours = np.array([moment.replace(tzinfo=utc).astimezone(zone).hour for moment in moments])
    return np.isin(hours, DAY_END_HOURS)


def build(quotes: Quotes, horizon: int) -> Samples:
    """Builds the positions.

    Args:
        quotes: The quotes.
        horizon: The bars of the change to forecast.

    Returns:
        The samples, of every bar with its moves and its change known.
    """
    logs = np.log(quotes.closes)
    changes = np.diff(logs, axis=0, prepend=logs[:1])
    unit = volatility(changes)
    t = np.arange(WARMUP, len(logs) - horizon)
    parts = []
    for start, end in zip(BACK, BACK[1:], strict=False):
        move = (logs[t - start] - logs[t - end]) / (unit[t] * np.sqrt(end - start))
        parts.append(np.clip(move, -LIMIT, LIMIT))
    target = (logs[t + horizon] - logs[t]) / (unit[t] * np.sqrt(horizon))
    samples = Samples(
        time=quotes.time[t],
        end=quotes.time[t + horizon],
        moves=np.stack(parts, axis=2),
        target=np.clip(target, -LIMIT, LIMIT),
        day_end=day_ends(quotes.time[t]),
    )
    return samples


def between(samples: Samples, start: np.datetime64, end: np.datetime64) -> slice:
    """Returns the positions between two moments, their changes included.

    Args:
        samples: The samples.
        start: The first moment.
        end: The moment after the last one.

    Returns:
        The range of the positions from the start whose change ends before the
        end.
    """
    first = int(np.searchsorted(samples.time, start))
    last = int(np.searchsorted(samples.end, end))
    return slice(first, max(first, last))


def windows(samples: Samples) -> list[Window]:
    """Returns the tests, two years each, up to the closed period.

    Args:
        samples: The samples.

    Returns:
        The windows, in order.
    """

    def january(year: int) -> np.datetime64:
        return np.datetime64(f"{year}-01-01", "ms")

    first_year = samples.time[0].astype("datetime64[Y]").astype(int) + 1970
    closed_year = CLOSED.astype("datetime64[Y]").astype(int) + 1970
    result = []
    for year in range(FIRST_TEST, closed_year, TEST_YEARS):
        years = tuple(between(samples, january(one), january(one + 1)) for one in range(first_year, year))
        window = Window(
            name=f"{year}-{year + TEST_YEARS - 1}",
            years=years,
            test=between(samples, january(year), january(year + TEST_YEARS)),
        )
        result.append(window)
    return result


def sources(samples: Samples, currency: int, shift: int | None) -> np.ndarray:
    """Returns what a model of a currency sees, by position.

    Args:
        samples: The samples.
        currency: The index of the currency.
        shift: The positions by which the other currencies are moved, going
            around the end: zero for the real ones, more for a control; None
            for only the currency itself.

    Returns:
        The moves of the currency, then those of the others in their order,
        (n, inputs).
    """
    own = samples.moves[:, currency]
    if shift is None:
        return own
    others = np.delete(samples.moves, currency, axis=1).reshape(len(own), -1)
    if shift != 0:
        others = np.roll(others, shift, axis=0)
    return np.concatenate([own, others], axis=1)
