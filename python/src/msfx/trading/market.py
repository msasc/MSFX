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
"""The market the simulator replays: what does not depend on who decides.

For each bar, its prices, the unit of the distances of the orders and the
nights passed since the bar before.

Author: Miquel Sas
"""

from dataclasses import dataclass
from datetime import UTC, date, datetime, timedelta
from zoneinfo import ZoneInfo

import numpy as np

UNIT_BARS = 24
"""The bars of a range, a day of hourly bars."""
UNIT_RANGES = 20
"""The ranges averaged in the unit, one after another."""
UNIT_WINDOW = UNIT_BARS * UNIT_RANGES
"""The bars the unit looks back, the bar itself included."""
NEW_YORK = ZoneInfo("America/New_York")
"""The zone of the hour of the swap."""
TO_MIDNIGHT = timedelta(hours=7)
"""From 17:00, when the swap is charged, to the midnight after it."""


@dataclass(frozen=True)
class Market:
    """The bars of a series, and what the simulator needs of each.

    Attributes:
        time: The start of each bar, UTC milliseconds, int64 (n).
        bars: The open, high, low and close, float64 (n, 4).
        unit: The average range of 24 bars over the last 480, as a fraction of
            the price, float64 (n), NaN before the first whole window.
        nights: The nights charged between the start of the bar before and that
            of the bar, int64 (n).
    """

    time: np.ndarray
    bars: np.ndarray
    unit: np.ndarray
    nights: np.ndarray


def create(time: np.ndarray, bars: np.ndarray) -> Market:
    """Creates the market of a series.

    Args:
        time: The start of each bar, UTC milliseconds.
        bars: The open, high, low and close.

    Returns:
        The market.
    """
    times = np.asarray(time, dtype=np.int64)
    prices = np.asarray(bars, dtype=np.float64)
    unit = average_ranges(prices)
    nights = count_nights(times)
    market = Market(times, prices, unit, nights)
    return market


def average_ranges(bars: np.ndarray) -> np.ndarray:
    """Computes the unit of each bar, with it and the bars before.

    Args:
        bars: The open, high, low and close.

    Returns:
        The average of the ranges, high to low, of 20 groups of 24 bars one
        after another up to the bar, as a fraction of the low.
    """
    size = len(bars)
    unit = np.full(size, np.nan)
    if size < UNIT_WINDOW:
        return unit
    highs = np.lib.stride_tricks.sliding_window_view(bars[:, 1], UNIT_BARS).max(axis=1)
    lows = np.lib.stride_tricks.sliding_window_view(bars[:, 2], UNIT_BARS).min(axis=1)
    ranges = highs / lows - 1
    count = size - UNIT_WINDOW + 1
    total = np.zeros(count)
    for number in range(UNIT_RANGES):
        first = number * UNIT_BARS
        total += ranges[first : first + count]
    unit[UNIT_WINDOW - 1 :] = total / UNIT_RANGES
    return unit


def trading_day(millis: int) -> date:
    """Returns the day a moment belongs to, the days starting at 17:00 of New York.

    Args:
        millis: The moment, UTC milliseconds.

    Returns:
        The day, that of the midnight that follows its start.
    """
    moment = datetime.fromtimestamp(millis / 1000, UTC)
    local = moment.astimezone(NEW_YORK).replace(tzinfo=None)
    day = (local + TO_MIDNIGHT).date()
    return day


def count_nights(time: np.ndarray) -> np.ndarray:
    """Counts the nights from each bar to the next, to charge the swap.

    A night is a 17:00 of New York passed. Those of a weekend are charged
    together in the bar that crosses it, so the total is that of a triple swap
    without telling its day.

    Args:
        time: The start of each bar, UTC milliseconds.

    Returns:
        For each bar, the nights since the start of the bar before, zero for the
        first.
    """
    days = np.array([trading_day(int(millis)).toordinal() for millis in time], dtype=np.int64)
    nights = np.zeros(len(days), dtype=np.int64)
    nights[1:] = np.diff(days)
    return nights
