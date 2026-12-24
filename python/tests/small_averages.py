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
"""Small datasets of prices for the tests, and averages from their definitions.

The averages are implemented here from their definitions, independent of the
Java ones: the weights of a weighted average, of the smoothing of one, and
the exponential average as Java computes it, starting at the first close of
its window. They are given to the runs as TRX gives them, with the request.
The bars are a random walk of hourly bars, or one with a trend planted in it.

Author: Miquel Sas
"""

import json
from collections.abc import Callable
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import numpy as np

from msfx.averages.average import Average, read
from msfx.data import prices

WMA = "WMA"
"""The kind of the indicator of the weighted average, as Java names it."""
EMA = "EMA"
"""The kind of the indicator of the exponential average, as Java names it."""
PERIOD = 21
"""The period of the averages of the small datasets."""
SMOOTHING = 3
"""The smoothing of the weighted average."""
SIZE = 6000
"""The hourly bars of a small dataset."""
LONG = 70_000
"""The bars of a dataset long enough to judge a correction."""
NAME = "SMALL"
"""The name of the small dataset."""
HOUR = 3_600_000
"""One hour, in milliseconds."""
START = 1_577_836_800_000
"""2020-01-01 00:00 UTC, in milliseconds."""

Change = Callable[[dict[str, np.ndarray], dict[str, Any]], None]
"""A change made to the arrays and the manifest of a small dataset."""


def falling(period: int) -> np.ndarray:
    """Returns the weights of a weighted average.

    Args:
        period: The bars averaged.

    Returns:
        The weights, the bar itself first.
    """
    values = np.arange(period, 0, -1, dtype=np.float64)
    weights = values / np.sum(values)
    return weights


def exponential(period: int) -> np.ndarray:
    """Returns the weights of an exponential average over its window.

    Args:
        period: The period.

    Returns:
        The weights, the bar itself first, the oldest one taking those of all
        the bars before the window.
    """
    alpha = 2 / (period + 1)
    window = int(np.ceil(np.log(0.001) / np.log(1 - alpha)))
    weights = alpha * (1 - alpha) ** np.arange(window + 1)
    weights[window] = (1 - alpha) ** window
    return weights


def weights_of(kind: str) -> np.ndarray:
    """Returns the weights of the average of a small dataset.

    Args:
        kind: The kind of the average.

    Returns:
        The weights: of the exponential, or of the weighted one smoothed.
    """
    if kind == EMA:
        return exponential(PERIOD)
    weights = np.convolve(falling(PERIOD), falling(SMOOTHING))
    return weights


def curve_of(kind: str, closes: np.ndarray) -> np.ndarray:
    """Computes the average of the closes, over the whole series.

    Args:
        kind: The kind of the average.
        closes: The closes.

    Returns:
        The average at each bar, NaN before the first window of a weighted one.
    """
    curve = np.full(len(closes), np.nan)
    if kind == EMA:
        alpha = 2 / (PERIOD + 1)
        value = closes[0]
        for index, close in enumerate(closes):
            value = alpha * close + (1 - alpha) * value if index > 0 else close
            curve[index] = value
        return curve
    weights = weights_of(kind)
    for index in range(len(weights) - 1, len(closes)):
        window = closes[index - len(weights) + 1 : index + 1][::-1]
        curve[index] = float(np.dot(weights, window))
    return curve


def random_bars(size: int, seed: int = 0) -> np.ndarray:
    """Makes hourly bars of a random walk.

    Args:
        size: The number of bars.
        seed: The seed.

    Returns:
        The bars, open, high, low and close.
    """
    generator = np.random.default_rng(seed)
    changes = generator.normal(0, 0.002, size)
    closes = 1.1 * np.exp(np.cumsum(changes))
    opens = np.concatenate([[1.1], closes[:-1]])
    highs = np.maximum(opens, closes) * (1 + generator.uniform(0, 0.001, size))
    lows = np.minimum(opens, closes) * (1 - generator.uniform(0, 0.001, size))
    bars = np.stack([opens, highs, lows, closes], axis=1)
    return bars


def trending_bars(size: int) -> np.ndarray:
    """Makes hourly bars whose drift changes sign now and then: a trend that lasts.

    Args:
        size: The number of bars.

    Returns:
        The bars, open, high, low and close.
    """
    generator = np.random.default_rng(1)
    drift = 0.001
    changes = np.empty(size)
    for index in range(size):
        if generator.random() < 1 / 100:
            drift = -drift
        changes[index] = drift + generator.normal(0, 0.002)
    closes = 1.1 * np.exp(np.cumsum(changes))
    opens = np.concatenate([[1.1], closes[:-1]])
    bars = np.stack([opens, np.maximum(opens, closes), np.minimum(opens, closes), closes], axis=1)
    return bars


def request_of(kind: str) -> dict[str, Any]:
    """Returns an average as TRX gives it with a request.

    Args:
        kind: The kind of the average.

    Returns:
        The average with its weights.
    """
    smoothing = 1 if kind == EMA else SMOOTHING
    code = f"{kind}{PERIOD}" if kind == EMA else f"{kind}{PERIOD}S{SMOOTHING}"
    weights = weights_of(kind).tolist()
    content = {"kind": kind, "code": code, "period": PERIOD, "smoothing": smoothing, "weights": weights}
    return content


def average_of(kind: str) -> Average:
    """Returns an average, read from its request.

    Args:
        kind: The kind of the average.

    Returns:
        The average.
    """
    average = read(request_of(kind))
    return average


def write(root: Path, bars: np.ndarray | None = None, change: Change | None = None) -> Path:
    """Writes a small dataset, changed or not, in a folder of datasets.

    Args:
        root: The folder of the datasets of prices.
        bars: The bars, a random walk if None.
        change: A change of the arrays and the manifest, or None.

    Returns:
        The folder of the dataset.
    """
    series = random_bars(SIZE) if bars is None else bars
    size = len(series)
    times = START + HOUR * np.arange(size, dtype=np.int64)
    arrays = {"time": times, "bars": series}
    # The cut, 70 / 15 / 15 %, at whole days.
    validation = int(size * 0.70) // 24 * 24
    test = int(size * 0.85) // 24 * 24
    starts = {"training": 0, "validation": validation, "test": test}
    ends = {"training": validation, "validation": test, "test": size}
    cut = {}
    for name, start in starts.items():
        end = ends[name]
        first = datetime.fromtimestamp(times[start] / 1000, UTC)
        last = datetime.fromtimestamp(times[end - 1] / 1000, UTC)
        cut[name] = {
            "from": first.date().isoformat(),
            "to": last.date().isoformat(),
            "fromIndex": start,
            "toIndex": end,
        }
    manifest = {
        "format": prices.FORMAT,
        "kind": prices.KIND,
        "name": NAME,
        "series": {"server": "TEST", "instrument": "SMALL", "timeFrame": "H01", "bars": size},
        "files": [
            {"name": "time.npy", "dtype": "int64", "shape": "[n]"},
            {"name": "bars.npy", "dtype": "float64", "shape": "[n, 4]"},
        ],
        "cut": cut,
    }
    if change is not None:
        change(arrays, manifest)
    folder = root / NAME
    folder.mkdir(parents=True, exist_ok=True)
    for key, array in arrays.items():
        np.save(folder / f"{key}.npy", array)
    with (folder / "manifest.json").open("w", encoding="utf-8") as file:
        json.dump(manifest, file)
    return folder
