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
curve, here the trend spine, with its deviation sigma, and the values of the
spine and sigma as known at each bar, the provisional tails. Bar i is row i
of every array. The curve is final at a bar t up to t - tail, its
provisional bars; the later values known at t are those of the provisional
file.

This module reads and checks the dataset, whatever the scheme that uses it;
how a scheme cuts its sets is the scheme's own (``msfx.forecast.sets``).

Author: Miquel Sas
"""

from dataclasses import dataclass
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import numpy as np

from msfx.data import manifests

FORMAT = 1
"""The version of the layout of the datasets that this module reads."""
KIND = "curves"
"""The kind of the datasets that this module reads, written in their manifest
and the name of their folder."""
PERIODS = ("training", "validation", "test")
"""The periods of the calendar cut, in order."""
PROVISIONAL_LIMIT = 0.01
"""The largest difference allowed between the oldest provisional value of
the spine, one bar from being final, and the final one, as a share of
sigma."""


@dataclass(frozen=True)
class Period:
    """A period of the calendar cut: a range of bars.

    Attributes:
        name: The name, training, validation or test.
        start: The index of the first bar.
        end: The index after the last bar.
    """

    name: str
    start: int
    end: int


@dataclass(frozen=True)
class Dataset:
    """A dataset, its manifest and its arrays mapped from the files.

    Attributes:
        name: The name of the dataset, its folder.
        manifest: The manifest.
        time: The start of each bar, UTC milliseconds, int64 (n).
        bars: The open, high, low and close, float64 (n, 4).
        spine: The final spine and sigma, float64 (n, 2).
        prov_spine: At row t, the spine of the last bars as known at t, oldest
            first, float32 (n, half width).
        prov_sigma: At row t, sigma of the last bars as known at t, oldest
            first, float32 (n, sigma tail).
    """

    name: str
    manifest: dict[str, Any]
    time: np.ndarray
    bars: np.ndarray
    spine: np.ndarray
    prov_spine: np.ndarray
    prov_sigma: np.ndarray

    @property
    def size(self) -> int:
        """The number of bars."""
        return len(self.time)

    @property
    def half_width(self) -> int:
        """The provisional bars of the spine at each bar, its half width."""
        return self.prov_spine.shape[1]

    @property
    def sigma_tail(self) -> int:
        """The provisional bars of sigma at each bar, twice the half width."""
        return self.prov_sigma.shape[1]

    @property
    def sigma_from(self) -> int:
        """The first bar whose final sigma has its whole window."""
        return self.manifest["final"]["sigmaFrom"]

    @property
    def curve_tail(self) -> int:
        """The provisional bars of the curve forecast at each bar."""
        return self.half_width

    @property
    def curve_from(self) -> int:
        """The first bar whose final curve has its whole window."""
        return self.manifest["final"]["spineFrom"]

    def period(self, name: str) -> Period:
        """Returns a period of the calendar cut.

        Args:
            name: The name of the period, training, validation or test.

        Returns:
            The period.
        """
        entry = self.manifest["cut"][name]
        period = Period(name, entry["fromIndex"], entry["toIndex"])
        return period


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
            is not the one this module reads, or an array does not have the
            type or the shape the manifest gives.
    """
    folder = root / name
    manifest = manifests.read(folder)
    kind = manifest.get("kind")
    if kind != KIND:
        raise ValueError(f"{name}: kind {kind}, not a dataset of a curve; export it again")
    version = manifest["format"]
    if version != FORMAT:
        raise ValueError(f"{name}: format {version}, this module reads format {FORMAT}")
    size = manifest["series"]["bars"]
    arrays = {}
    for entry in manifest["files"]:
        file_name = entry["name"]
        array = np.load(folder / file_name, mmap_mode="r")
        shape = _parse_shape(entry["shape"], size)
        if array.dtype.name != entry["dtype"] or array.shape != shape:
            raise ValueError(
                f"{name}/{file_name}: {array.dtype.name} {array.shape}, the manifest says {entry['dtype']} {shape}"
            )
        key = file_name.removesuffix(".npy")
        arrays[key] = array
    dataset = Dataset(
        name=name,
        manifest=manifest,
        time=arrays["time"],
        bars=arrays["bars"],
        spine=arrays["spine"],
        prov_spine=arrays["prov_spine"],
        prov_sigma=arrays["prov_sigma"],
    )
    return dataset


def _parse_shape(text: str, size: int) -> tuple[int, ...]:
    """Parses a shape of the manifest, like ``[n, 188]``.

    Args:
        text: The shape, its dimensions in brackets, n for the number of bars.
        size: The number of bars.

    Returns:
        The shape.
    """
    parts = text.strip("[]").split(",")
    dimensions = []
    for part in parts:
        part = part.strip()
        dimension = size if part == "n" else int(part)
        dimensions.append(dimension)
    return tuple(dimensions)


def check(dataset: Dataset) -> list[str]:
    """Checks a dataset.

    The times increase; the bars are coherent and positive; the final spine
    and sigma are finite and sigma is not negative; the provisional values are
    NaN exactly before the first bar; the cut is contiguous and matches the
    dates of its periods; and the oldest provisional value of the spine, one
    bar from being final, is close to the final one, which would not hold with
    a wrong layout of the files.

    Args:
        dataset: The dataset.

    Returns:
        The problems found, empty if there are none.
    """
    problems = []
    increasing = np.all(np.diff(dataset.time) > 0)
    if not increasing:
        problems.append("the times do not increase")

    bars = np.asarray(dataset.bars)
    opens = bars[:, 0]
    highs = bars[:, 1]
    lows = bars[:, 2]
    closes = bars[:, 3]
    coherent = np.all(highs >= np.maximum(opens, closes)) and np.all(lows <= np.minimum(opens, closes))
    if not coherent:
        problems.append("a high below the open or the close, or a low above them")
    if not np.all(lows > 0):
        problems.append("a price not positive")

    spine = np.asarray(dataset.spine)
    if not np.all(np.isfinite(spine)):
        problems.append("a final spine or sigma not finite")
    if not np.all(spine[:, 1] >= 0):
        problems.append("a final sigma negative")

    problems.extend(_check_provisional_nans("spine", dataset.prov_spine))
    problems.extend(_check_provisional_nans("sigma", dataset.prov_sigma))
    problems.extend(_check_cut(dataset))

    ratio = provisional_spine_gap(dataset)
    if not ratio <= PROVISIONAL_LIMIT:
        problems.append(f"the oldest provisional spine differs from the final one by {ratio:.2%} of sigma")
    return problems


def provisional_spine_gap(dataset: Dataset) -> float:
    """Measures the oldest provisional value of the spine against the final.

    At bar t, the oldest provisional value is the one of bar t - half width +
    1, whose window lacks only its last bar: it must be very close to the
    final value of that bar.

    Args:
        dataset: The dataset.

    Returns:
        The largest difference over all the bars, as a share of the final sigma
        of the bar.
    """
    first = dataset.half_width - 1
    oldest = np.asarray(dataset.prov_spine[first:, 0], dtype=np.float64)
    spine = np.asarray(dataset.spine)
    final = spine[: dataset.size - first, 0]
    sigma = spine[: dataset.size - first, 1]
    positive = sigma > 0
    ratios = np.abs(oldest[positive] - final[positive]) / sigma[positive]
    largest = float(np.max(ratios))
    return largest


def _check_provisional_nans(line: str, provisional: np.ndarray) -> list[str]:
    """Checks that a provisional file has NaN exactly before the first bar.

    Row t holds the bars t - tail + 1 to t, so column k is before the first
    bar when k < tail - 1 - t.

    Args:
        line: The name of the line, spine or sigma.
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
    return [f"the provisional {line} has NaN where a bar exists, or a value before the first bar"]


def _check_cut(dataset: Dataset) -> list[str]:
    """Checks that the periods follow each other and match their dates.

    Args:
        dataset: The dataset.

    Returns:
        The problems found, or none.
    """
    problems = []
    expected_start = 0
    for name in PERIODS:
        period = dataset.period(name)
        if period.start != expected_start:
            problems.append(f"the {name} period starts at {period.start}, not at {expected_start}")
        expected_start = period.end
        entry = dataset.manifest["cut"][name]
        start_time = _millis(entry["from"])
        at_or_after = period.start >= dataset.size or dataset.time[period.start] >= start_time
        before = period.start == 0 or dataset.time[period.start - 1] < start_time
        if not (at_or_after and before):
            problems.append(f"the first bar of the {name} period is not the first bar of {entry['from']}")
    if expected_start != dataset.size:
        problems.append(f"the cut ends at {expected_start}, not at the last bar")
    return problems


def _millis(text: str) -> int:
    """Converts a day or a time of the manifest to UTC milliseconds.

    Args:
        text: A day, like 2019-01-01, or a time, like 2003-05-04T21:00:00Z.

    Returns:
        The milliseconds since the epoch.
    """
    moment = datetime.fromisoformat(text)
    if moment.tzinfo is None:
        moment = moment.replace(tzinfo=UTC)
    millis = int(moment.timestamp() * 1000)
    return millis
