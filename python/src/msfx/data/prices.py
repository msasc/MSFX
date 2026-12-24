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
"""Reads a dataset of the prices of a series, and what every dataset shares.

A dataset of prices is a folder with the whole series of an instrument in a
time frame, exported by Java: the times, the bars, and a JSON manifest with
the calendar cut (ADR 0031). Nothing computed from the prices is in it: an
average that looks only back is computed from the closes with the weights the
library gives for it, so one dataset serves every average (ADR 0039).

The dataset of a curve (``msfx.data.curves``) is one of prices with the curve
beside them, and takes from here the reading of the arrays, the periods of
the cut and their checks.

Author: Miquel Sas
"""

from dataclasses import dataclass
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import numpy as np

from msfx.data import manifests

FORMAT = 1
"""The version of the layout of the datasets of prices."""
KIND = "prices"
"""The kind of the datasets of prices, written in their manifest and the name
of their folder."""
PERIODS = ("training", "validation", "test")
"""The periods of the calendar cut, in order."""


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
    """A dataset of prices, its manifest and its arrays mapped from the files.

    Attributes:
        name: The name of the dataset, its folder.
        manifest: The manifest.
        time: The start of each bar, UTC milliseconds, int64 (n).
        bars: The open, high, low and close, float64 (n, 4).
    """

    name: str
    manifest: dict[str, Any]
    time: np.ndarray
    bars: np.ndarray

    @property
    def size(self) -> int:
        """The number of bars."""
        return len(self.time)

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
    """Loads a dataset of prices: reads the manifest and maps the arrays.

    Args:
        name: The name of the dataset, its folder.
        root: The folder of the datasets of prices.

    Returns:
        The dataset.

    Raises:
        ValueError: If the manifest is not of a dataset of prices of the format
            this module reads, or an array does not have the type or the shape
            the manifest gives.
    """
    manifest, arrays = read_arrays(name, root, KIND, FORMAT)
    dataset = Dataset(name=name, manifest=manifest, time=arrays["time"], bars=arrays["bars"])
    return dataset


def read_arrays(name: str, root: Path, kind: str, version: int) -> tuple[dict[str, Any], dict[str, np.ndarray]]:
    """Reads the manifest of a dataset and maps its arrays, read-only.

    Args:
        name: The name of the dataset, its folder.
        root: The folder of the datasets of the kind.
        kind: The kind expected.
        version: The version of the layout expected.

    Returns:
        The manifest, and the arrays by the name of their file without the
        extension.

    Raises:
        ValueError: If the manifest is of another kind or version, or an array
            does not have the type or the shape the manifest gives.
    """
    folder = root / name
    manifest = manifests.read(folder)
    found_kind = manifest.get("kind")
    if found_kind != kind:
        raise ValueError(f"{name}: kind {found_kind}, not a dataset of kind {kind}; export it again")
    found_version = manifest["format"]
    if found_version != version:
        raise ValueError(f"{name}: format {found_version}, this module reads format {version}; export it again")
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
    return manifest, arrays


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
    """Checks the prices of a dataset, of any kind.

    The times increase, the bars are coherent and positive, and the cut is
    contiguous and matches the dates of its periods.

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
    problems.extend(_check_cut(dataset))
    return problems


def describe_periods(dataset: Dataset) -> list[dict[str, Any]]:
    """Describes the periods of the calendar cut, for the contract of a model.

    Args:
        dataset: The dataset.

    Returns:
        For each period, its name, its dates as the manifest gives them, and the
        times of its first and last bar, UTC milliseconds.
    """
    periods = []
    for name in PERIODS:
        period = dataset.period(name)
        entry = dataset.manifest["cut"][name]
        described = {
            "name": name,
            "from": entry["from"],
            "to": entry["to"],
            "firstTime": int(dataset.time[period.start]),
            "lastTime": int(dataset.time[period.end - 1]),
        }
        periods.append(described)
    return periods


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
