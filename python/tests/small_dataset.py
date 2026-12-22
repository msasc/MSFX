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
"""A small dataset for the tests, and the spine computed from its definition.

The spine is implemented here from its definition in the manifest,
independent of the Java one: a Gaussian kernel of a sixth of the window over
the mean of the open, high, low and close, cut at the ends of the series, and
sigma, the weighted deviation of the residuals over the same window. It makes
the small dataset, a random walk of hourly bars with the layout of an export,
and checks the values that Java exported in the real dataset.

Author: Miquel Sas
"""

import json
from collections.abc import Callable
from pathlib import Path
from typing import Any

import numpy as np

from msfx.data import curves

HALF = 30
"""The half width of the spine of the small dataset, a period of 61."""
TAIL = 2 * HALF
"""The provisional bars of sigma of the small dataset."""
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
"""The name of the small dataset."""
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


def spine_and_sigma(bars: np.ndarray, half: int) -> tuple[np.ndarray, np.ndarray]:
    """Computes the spine and sigma of some bars, cut at both ends.

    Args:
        bars: The bars, open, high, low and close.
        half: The half width.

    Returns:
        The spine and sigma at each bar.
    """
    kernel = weights(half)
    prices = bars.mean(axis=1)
    spine = weighted_mean(prices, kernel)
    residuals = (prices - spine) ** 2
    sigma = np.sqrt(weighted_mean(residuals, kernel))
    return spine, sigma


def known_at(bars: np.ndarray, t: int, half: int) -> tuple[np.ndarray, np.ndarray]:
    """Computes the provisional spine and sigma as known at a bar.

    Args:
        bars: The bars of the series.
        t: The index of the bar.
        half: The half width.

    Returns:
        The spine of the last half bars and sigma of the last 2 * half bars up
        to t, oldest first, NaN before the first bar.
    """
    tail = 2 * half
    # The values of the tails need the bars of their windows and of the windows
    # of their fits: a slice longer than that gives the same values.
    first = max(0, t - 4 * tail)
    spine, sigma = spine_and_sigma(bars[first : t + 1], half)
    known_spine = np.full(half, np.nan)
    known_sigma = np.full(tail, np.nan)
    spine_count = min(half, len(spine))
    sigma_count = min(tail, len(sigma))
    known_spine[half - spine_count :] = spine[len(spine) - spine_count :]
    known_sigma[tail - sigma_count :] = sigma[len(sigma) - sigma_count :]
    return known_spine, known_sigma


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


def make_arrays() -> dict[str, np.ndarray]:
    """Computes the arrays of the small dataset.

    Returns:
        The arrays, by the name of their file without the extension.
    """
    bars = random_bars(SIZE)
    spine, sigma = spine_and_sigma(bars, HALF)
    prov_spine = np.empty((SIZE, HALF), dtype=np.float32)
    prov_sigma = np.empty((SIZE, TAIL), dtype=np.float32)
    for t in range(SIZE):
        known_spine, known_sigma = known_at(bars, t, HALF)
        prov_spine[t] = known_spine
        prov_sigma[t] = known_sigma
    times = START + HOUR * np.arange(SIZE, dtype=np.int64)
    arrays = {
        "time": times,
        "bars": bars,
        "spine": np.stack([spine, sigma], axis=1),
        "prov_spine": prov_spine,
        "prov_sigma": prov_sigma,
    }
    return arrays


def manifest() -> dict[str, Any]:
    """Returns the manifest of the small dataset.

    Returns:
        The manifest.
    """
    files = [
        {"name": "time.npy", "dtype": "int64", "shape": "[n]"},
        {"name": "bars.npy", "dtype": "float64", "shape": "[n, 4]"},
        {"name": "spine.npy", "dtype": "float64", "shape": "[n, 2]"},
        {"name": "prov_spine.npy", "dtype": "float32", "shape": f"[n, {HALF}]"},
        {"name": "prov_sigma.npy", "dtype": "float32", "shape": f"[n, {TAIL}]"},
    ]
    cut = {
        "training": {"from": "2020-01-01T00:00:00Z", "to": "2020-01-31", "fromIndex": 0, "toIndex": VALIDATION_START},
        "validation": {"from": "2020-02-01", "to": "2020-02-29", "fromIndex": VALIDATION_START, "toIndex": TEST_START},
        "test": {"from": "2020-03-01", "to": "2020-03-15T23:00:00Z", "fromIndex": TEST_START, "toIndex": SIZE},
    }
    content = {
        "format": curves.FORMAT,
        "kind": curves.KIND,
        "name": NAME,
        "series": {
            "server": "TEST",
            "instrument": NAME,
            "timeFrame": "H01",
            "bars": SIZE,
            "firstBar": "2020-01-01T00:00:00Z",
            "lastBar": "2020-03-15T23:00:00Z",
        },
        "indicator": {"name": "TrendSpine", "period": 2 * HALF + 1, "halfWidth": HALF},
        "final": {"spineFrom": HALF, "spineTo": SIZE - 1 - HALF, "sigmaFrom": TAIL, "sigmaTo": SIZE - 1 - TAIL},
        "files": files,
        "cut": cut,
    }
    return content


def write(root: Path, arrays: dict[str, np.ndarray], change: Change | None = None) -> Path:
    """Writes the small dataset, changed or not, in a folder of datasets.

    Args:
        root: The folder of the datasets.
        arrays: The arrays of the small dataset, copied before any change.
        change: A change of the arrays and the manifest, or None.

    Returns:
        The folder of the dataset.
    """
    copies = {key: array.copy() for key, array in arrays.items()}
    content = manifest()
    if change is not None:
        change(copies, content)
    folder = root / NAME
    folder.mkdir(parents=True, exist_ok=True)
    for key, array in copies.items():
        np.save(folder / f"{key}.npy", array)
    with (folder / "manifest.json").open("w", encoding="utf-8") as file:
        json.dump(content, file)
    return folder
