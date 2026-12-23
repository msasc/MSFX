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
"""Small datasets for the tests, and their curves computed from their definitions.

The curves are implemented here from their definitions in the manifest,
independent of the Java ones: the trend spine, a Gaussian kernel of a sixth
of the window over the mean of the open, high, low and close, cut at the ends
of the series; and the simple moving average of the closes, without a value
before its first whole window. They make the small datasets, a random walk of
hourly bars with the layout of an export, one per curve, and check the values
that Java exported in the real datasets.

Author: Miquel Sas
"""

import json
from collections.abc import Callable
from pathlib import Path
from typing import Any

import numpy as np

from msfx.data import curves

TREND_SPINE = "TREND_SPINE"
"""The kind of the indicator of the trend spine, as Java names it."""
SMA = "SMA"
"""The kind of the indicator of the simple moving average, as Java names it."""
HALF = 30
"""The half width of the spine of the small dataset, its provisional bars."""
PERIOD = 2 * HALF + 1
"""The period of the curves of the small datasets, 61."""
SIZE = 1800
"""The hourly bars of the small dataset, from 2020-01-01 to mid March."""
VALIDATION_START = 31 * 24
"""The first bar of 2020-02-01, the start of the validation period."""
TEST_START = (31 + 29) * 24
"""The first bar of 2020-03-01, the start of the test period."""
CONTEXT = 150
"""The context of the sets cut from the small dataset."""
HORIZON = 15
"""The horizon of the sets cut from the small dataset."""
NAME = "SMALL"
"""The name of the small dataset of the trend spine."""
SMA_NAME = "SMALL-SMA"
"""The name of the small dataset of the moving average."""
HOUR = 3_600_000
"""One hour, in milliseconds."""
START = 1_577_836_800_000
"""2020-01-01 00:00 UTC, in milliseconds."""

Change = Callable[[dict[str, np.ndarray], dict[str, Any]], None]
"""A change made to the arrays and the manifest of the small dataset."""


def weights(half: int) -> np.ndarray:
    """Returns the weights of the window of the spine.

    Args:
        half: The half width.

    Returns:
        The weights, from the bar half before to the bar half after.
    """
    window = 2 * half + 1
    deviation = window / 6
    offsets = np.arange(-half, half + 1)
    values = np.exp(-0.5 * (offsets / deviation) ** 2)
    return values


def weighted_mean(values: np.ndarray, kernel: np.ndarray) -> np.ndarray:
    """Returns the weighted mean of the values over the window of each bar.

    The window is cut at the ends: the weights of the bars that exist are
    the only ones summed.

    Args:
        values: The values.
        kernel: The weights of the window, symmetric.

    Returns:
        The mean at each bar.
    """
    half = len(kernel) // 2
    padded = np.pad(values, half)
    present = np.pad(np.ones(len(values)), half)
    sums = np.convolve(padded, kernel, mode="valid")
    weight_sums = np.convolve(present, kernel, mode="valid")
    means = sums / weight_sums
    return means


def spine(bars: np.ndarray, half: int) -> np.ndarray:
    """Computes the trend spine of some bars, cut at both ends.

    Args:
        bars: The bars, open, high, low and close.
        half: The half width.

    Returns:
        The spine at each bar.
    """
    kernel = weights(half)
    prices = bars.mean(axis=1)
    values = weighted_mean(prices, kernel)
    return values


def moving_average(bars: np.ndarray, period: int) -> np.ndarray:
    """Computes the simple moving average of the closes of some bars.

    Args:
        bars: The bars, open, high, low and close.
        period: The bars averaged.

    Returns:
        The average at each bar, NaN before the first whole window.
    """
    closes = bars[:, 3]
    sums = np.convolve(closes, np.ones(period), mode="valid")
    values = np.full(len(closes), np.nan)
    values[period - 1 :] = sums / period
    return values


def known_at(bars: np.ndarray, t: int, half: int) -> np.ndarray:
    """Computes the provisional spine as known at a bar.

    Args:
        bars: The bars of the series.
        t: The index of the bar.
        half: The half width.

    Returns:
        The spine of the last half bars up to t, oldest first, NaN before the
        first bar.
    """
    # The values of the tail need the bars of their windows: a slice longer
    # than that gives the same values.
    first = max(0, t - 4 * half)
    values = spine(bars[first : t + 1], half)
    known = np.full(half, np.nan)
    count = min(half, len(values))
    known[half - count :] = values[len(values) - count :]
    return known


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


def make_arrays(kind: str = TREND_SPINE) -> dict[str, np.ndarray]:
    """Computes the arrays of a small dataset.

    Args:
        kind: The kind of the indicator of the curve.

    Returns:
        The arrays, by the name of their file without the extension.
    """
    bars = random_bars(SIZE)
    times = START + HOUR * np.arange(SIZE, dtype=np.int64)
    if kind == SMA:
        arrays = {"time": times, "bars": bars, "curve": moving_average(bars, PERIOD)}
        return arrays
    prov_curve = np.empty((SIZE, HALF), dtype=np.float32)
    for t in range(SIZE):
        prov_curve[t] = known_at(bars, t, HALF)
    arrays = {"time": times, "bars": bars, "curve": spine(bars, HALF), "prov_curve": prov_curve}
    return arrays


def manifest(kind: str = TREND_SPINE) -> dict[str, Any]:
    """Returns the manifest of a small dataset.

    Args:
        kind: The kind of the indicator of the curve.

    Returns:
        The manifest.
    """
    tail = 0 if kind == SMA else HALF
    files = [
        {"name": "time.npy", "dtype": "int64", "shape": "[n]"},
        {"name": "bars.npy", "dtype": "float64", "shape": "[n, 4]"},
        {"name": "curve.npy", "dtype": "float64", "shape": "[n]"},
    ]
    if tail > 0:
        files.append({"name": "prov_curve.npy", "dtype": "float32", "shape": f"[n, {tail}]"})
    final = (
        {"curveFrom": PERIOD - 1, "curveTo": SIZE - 1}
        if kind == SMA
        else {"curveFrom": HALF, "curveTo": SIZE - 1 - HALF}
    )
    cut = {
        "training": {"from": "2020-01-01T00:00:00Z", "to": "2020-01-31", "fromIndex": 0, "toIndex": VALIDATION_START},
        "validation": {"from": "2020-02-01", "to": "2020-02-29", "fromIndex": VALIDATION_START, "toIndex": TEST_START},
        "test": {"from": "2020-03-01", "to": "2020-03-15T23:00:00Z", "fromIndex": TEST_START, "toIndex": SIZE},
    }
    name = SMA_NAME if kind == SMA else NAME
    content = {
        "format": curves.FORMAT,
        "kind": curves.KIND,
        "name": name,
        "series": {
            "server": "TEST",
            "instrument": name,
            "timeFrame": "H01",
            "bars": SIZE,
            "firstBar": "2020-01-01T00:00:00Z",
            "lastBar": "2020-03-15T23:00:00Z",
        },
        "indicator": {"kind": kind, "name": kind, "period": PERIOD, "provisionalBars": tail},
        "final": final,
        "files": files,
        "cut": cut,
    }
    return content


def write(root: Path, arrays: dict[str, np.ndarray], change: Change | None = None, kind: str = TREND_SPINE) -> Path:
    """Writes a small dataset, changed or not, in a folder of datasets.

    Args:
        root: The folder of the datasets.
        arrays: The arrays of the small dataset of the kind, copied before any
            change.
        change: A change of the arrays and the manifest, or None.
        kind: The kind of the indicator of the curve.

    Returns:
        The folder of the dataset.
    """
    copies = {key: array.copy() for key, array in arrays.items()}
    content = manifest(kind)
    if change is not None:
        change(copies, content)
    folder = root / content["name"]
    folder.mkdir(parents=True, exist_ok=True)
    for key, array in copies.items():
        np.save(folder / f"{key}.npy", array)
    with (folder / "manifest.json").open("w", encoding="utf-8") as file:
        json.dump(content, file)
    return folder
