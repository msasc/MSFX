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
"""Reads a dataset of a curve exported by Java and checks it.

A dataset of a curve is a folder with the whole series of an instrument in
NumPy files and a JSON manifest (ADR 0031): the times, the bars, the final
curve of an indicator of the chart, the trend spine or the simple moving
average, and, if the indicator has provisional bars, the curve as known at
each bar, its provisional tail. Bar i is row i of every array. The curve is
final at a bar t up to t - tail; the later values known at t are those of the
provisional file. An indicator that looks only back, like the moving
average, has no provisional bars: its curve at t is already final, and the
dataset has no provisional file.

This module reads and checks the dataset, whatever the scheme that uses it;
how a scheme cuts its sets is the scheme's own (``msfx.forecast.sets``).

Author: Miquel Sas
"""

from dataclasses import dataclass
from pathlib import Path

import numpy as np

from msfx.data import prices

FORMAT = 2
"""The version of the layout of the datasets that this module reads: 2 has
the curve of any indicator and no sigma."""
KIND = "curves"
"""The kind of the datasets that this module reads, written in their manifest
and the name of their folder."""
PROVISIONAL_LIMIT = 1.0
"""The largest difference allowed between the oldest provisional value of
the curve, one bar from being final, and the final one, in units of the mean
change of the curve per bar."""


@dataclass(frozen=True)
class Dataset(prices.Dataset):
    """A dataset of a curve, its manifest and its arrays mapped from the files.

    Attributes:
        name: The name of the dataset, its folder.
        manifest: The manifest.
        time: The start of each bar, UTC milliseconds, int64 (n).
        bars: The open, high, low and close, float64 (n, 4).
        curve: The final curve, float64 (n), NaN at the first bars if the
            indicator leaves them without a value.
        prov_curve: At row t, the curve of the last bars as known at t, oldest
            first, float32 (n, tail); with no provisional bars, empty (n, 0).
    """

    curve: np.ndarray
    prov_curve: np.ndarray

    @property
    def width(self) -> int:
        """The width of the curve, the period of its indicator."""
        return self.manifest["indicator"]["period"]

    @property
    def curve_tail(self) -> int:
        """The provisional bars of the curve at each bar, zero if none."""
        return self.prov_curve.shape[1]

    @property
    def curve_from(self) -> int:
        """The first bar whose final curve has its whole window."""
        return self.manifest["final"]["curveFrom"]


def load(name: str, root: Path) -> Dataset:
    """Loads a dataset: reads the manifest and maps the arrays.

    The arrays are mapped read-only, so opening is immediate and only the
    rows used are read.

    Args:
        name: The name of the dataset, its folder.
        root: The folder of the datasets of a curve.

    Returns:
        The dataset.

    Raises:
        ValueError: If the manifest is not of a dataset of a curve, its format
            is not the one this module reads, an array does not have the type
            or the shape the manifest gives, or the provisional file does not
            match the provisional bars of the indicator.
    """
    manifest, arrays = prices.read_arrays(name, root, KIND, FORMAT)
    size = manifest["series"]["bars"]
    tail = manifest["indicator"]["provisionalBars"]
    provisional = arrays.get("prov_curve")
    if provisional is None:
        provisional = np.empty((size, 0), dtype=np.float32)
    if provisional.shape[1] != tail:
        raise ValueError(f"{name}: {provisional.shape[1]} provisional bars, the indicator has {tail}")
    dataset = Dataset(
        name=name,
        manifest=manifest,
        time=arrays["time"],
        bars=arrays["bars"],
        curve=arrays["curve"],
        prov_curve=provisional,
    )
    return dataset


def check(dataset: Dataset) -> list[str]:
    """Checks a dataset.

    The prices and the cut are right (``msfx.data.prices``); the final curve
    is finite and positive from its first bar with a whole window; the
    provisional values, if any, are NaN exactly before the first bar; and the
    oldest
    provisional value of the curve, one bar from being final, is close to the
    final one, which would not hold with a wrong layout of the file.

    Args:
        dataset: The dataset.

    Returns:
        The problems found, empty if there are none.
    """
    problems = prices.check(dataset)
    curve = np.asarray(dataset.curve[dataset.curve_from :])
    if not (np.all(np.isfinite(curve)) and np.all(curve > 0)):
        problems.append("a final curve not finite or not positive")

    if dataset.curve_tail > 0:
        problems.extend(_check_provisional_nans(dataset.prov_curve))
        gap = provisional_gap(dataset)
        if not gap <= PROVISIONAL_LIMIT:
            problems.append(f"the oldest provisional curve differs from the final one by {gap:.2f} bars of change")
    return problems


def change_per_bar(dataset: Dataset) -> float:
    """Measures how much the final curve moves per bar, over the whole series.

    Args:
        dataset: The dataset.

    Returns:
        The mean absolute change of the log of the curve from one bar to the
        next, the unit of the errors of the forecasts.
    """
    curve = np.asarray(dataset.curve[dataset.curve_from :])
    changes = np.diff(np.log(curve))
    mean = float(np.mean(np.abs(changes)))
    return mean


def provisional_gap(dataset: Dataset) -> float:
    """Measures the oldest provisional value of the curve against the final.

    At bar t, the oldest provisional value is the one of bar t - tail + 1,
    whose window lacks only its last bar: it must be very close to the final
    value of that bar.

    Args:
        dataset: The dataset, with provisional bars.

    Returns:
        The largest difference over all the bars, between the logs, in units
        of the mean change of the curve per bar.
    """
    first = max(dataset.curve_tail - 1, dataset.curve_from)
    oldest = np.asarray(dataset.prov_curve[first:, 0], dtype=np.float64)
    final = np.asarray(dataset.curve[first - dataset.curve_tail + 1 : dataset.size - dataset.curve_tail + 1])
    differences = np.abs(np.log(oldest) - np.log(final))
    largest = float(np.max(differences)) / change_per_bar(dataset)
    return largest


def _check_provisional_nans(provisional: np.ndarray) -> list[str]:
    """Checks that the provisional file has NaN exactly before the first bar.

    Row t holds the bars t - tail + 1 to t, so column k is before the first
    bar when k < tail - 1 - t.

    Args:
        provisional: The provisional values, (n, tail).

    Returns:
        The problem found, or none.
    """
    tail = provisional.shape[1]
    head = np.asarray(provisional[: tail - 1])
    rows = np.arange(head.shape[0])[:, None]
    columns = np.arange(tail)[None, :]
    expected = columns < tail - 1 - rows
    head_ok = np.array_equal(np.isnan(head), expected)
    rest_ok = not np.any(np.isnan(provisional[tail - 1 :]))
    if head_ok and rest_ok:
        return []
    return ["the provisional curve has NaN where a bar exists, or a value before the first bar"]
