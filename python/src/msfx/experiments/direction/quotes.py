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
"""The mid prices of the currencies, read from the files of Dukascopy.

The bid falls and comes back when the spread widens at the end of the day in
New York, without the market moving: a false direction. So the prices are the
mean of the bid and the ask. The bars from ``CLOSED`` on are dropped here, as
they are read, so nothing else can look at the closed period by mistake.

Author: Miquel Sas
"""

from dataclasses import dataclass
from pathlib import Path

import numpy as np

CURRENCIES = ("EURUSD", "EURJPY", "GBPUSD", "USDCHF", "AUDUSD")
"""The currencies, each forecast from itself and the others."""
CLOSED = np.datetime64("2025-01-01", "ms")
"""The start of the closed period, not read until a source is accepted."""


@dataclass(frozen=True)
class Quotes:
    """The hourly closes of the currencies, on the bars that all of them have.

    Attributes:
        time: The start of each bar, UTC, datetime64[ms], (n).
        closes: The mid closes, (n, currencies).
    """

    time: np.ndarray
    closes: np.ndarray


def read_side(folder: Path, currency: str, side: str) -> tuple[np.ndarray, np.ndarray]:
    """Reads the closes of one side of a currency.

    Args:
        folder: The folder of the files.
        currency: The currency.
        side: BID or ASK.

    Returns:
        The start of the bars before the closed period, ascending, and their
        closes.
    """
    files = sorted(folder.glob(f"{currency}_H01_{side}_*.csv"))
    if len(files) != 1:
        raise ValueError(f"{len(files)} files of {currency} H01 {side} in {folder}, one expected")
    texts = np.loadtxt(files[0], delimiter=",", skiprows=1, usecols=0, dtype="U19")
    closes = np.loadtxt(files[0], delimiter=",", skiprows=1, usecols=4)
    time = texts.astype("datetime64[ms]")
    if np.any(np.diff(time) <= np.timedelta64(0, "ms")):
        raise ValueError(f"The bars of {files[0].name} are not in ascending order")
    if not np.all(closes > 0):
        raise ValueError(f"{files[0].name} has closes that are not positive")
    known = time < CLOSED
    return time[known], closes[known]


def read(folder: Path) -> Quotes:
    """Reads the mid closes of all the currencies.

    Args:
        folder: The folder of the files, one per currency and side.

    Returns:
        The quotes, on the bars that every file has.
    """
    sides = [read_side(folder, currency, side) for currency in CURRENCIES for side in ("BID", "ASK")]
    common = sides[0][0]
    for time, _ in sides[1:]:
        common = np.intersect1d(common, time, assume_unique=True)
    columns = [closes[np.searchsorted(time, common)] for time, closes in sides]
    mids = [(columns[index] + columns[index + 1]) / 2 for index in range(0, len(columns), 2)]
    quotes = Quotes(time=common, closes=np.stack(mids, axis=1))
    return quotes
