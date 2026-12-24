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
"""Tests the reading and the checks of a dataset of prices, and the averages of its closes.

Author: Miquel Sas
"""

from pathlib import Path
from typing import Any

import numpy as np
import pytest
import small_averages

from msfx.averages.average import read
from msfx.common import paths
from msfx.data import prices

REAL_DATASETS = ("TD-EURUSD-H01", "TD-EURJPY-H01", "TD-SP500-M30")
"""The real datasets tested with ``--root``, each skipped if not generated."""


def test_a_small_dataset_passes_the_checks(tmp_path: Path) -> None:
    """The dataset has the times and the bars, and no problems."""
    small_averages.write(tmp_path)
    data = prices.load(small_averages.NAME, tmp_path)
    assert prices.check(data) == []
    assert data.size == small_averages.SIZE
    assert data.period("test").end == data.size


def test_problems_are_found(tmp_path: Path) -> None:
    """A high below the close and a cut that does not follow are told."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        arrays["bars"][10, 1] = arrays["bars"][10, 3] / 2
        manifest["cut"]["test"]["fromIndex"] += 1

    small_averages.write(tmp_path, change=change)
    problems = prices.check(prices.load(small_averages.NAME, tmp_path))
    assert any("a high below" in problem for problem in problems)
    assert any("the test period starts at" in problem for problem in problems)


def test_other_kinds_are_not_read(tmp_path: Path) -> None:
    """A dataset of another kind is refused."""

    def images(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        manifest["kind"] = "images"

    small_averages.write(tmp_path, change=images)
    with pytest.raises(ValueError, match="not a dataset of kind prices"):
        prices.load(small_averages.NAME, tmp_path)


@pytest.mark.parametrize("kind", [small_averages.WMA, small_averages.EMA])
def test_the_weights_give_the_average(tmp_path: Path, kind: str) -> None:
    """The closes by the weights are the average of its definition, from the first whole window."""
    small_averages.write(tmp_path)
    data = prices.load(small_averages.NAME, tmp_path)
    closes = np.asarray(data.bars[:, 3])
    average = small_averages.average_of(kind)
    curve = average.curve(closes)
    first = len(average.weights) - 1
    assert np.all(np.isnan(curve[:first]))
    expected = small_averages.curve_of(kind, closes)
    # The exponential one leaves out of its window less than a thousandth.
    tolerance = 1e-4 if kind == small_averages.EMA else 1e-12
    np.testing.assert_allclose(curve[first:], expected[first:], rtol=tolerance)


def test_a_wrong_average_is_not_read() -> None:
    """An average without weights that add up to one, or none, is refused."""
    content = small_averages.request_of(small_averages.WMA)
    doubled = dict(content, weights=[2 * weight for weight in content["weights"]])
    with pytest.raises(ValueError, match="add up to 2.0"):
        read(doubled)
    with pytest.raises(ValueError, match="no average given"):
        read(None)


def test_an_average_is_described_as_given() -> None:
    """What a run writes of its average reads back as the same one, to the last bit."""
    content = small_averages.request_of(small_averages.WMA)
    assert read(content).describe() == content


@pytest.mark.parametrize("name", REAL_DATASETS)
def test_real_datasets_pass_the_checks(request: pytest.FixtureRequest, name: str) -> None:
    """The prices that Java exported have no problems."""
    root = request.config.getoption("--root")
    if root is None:
        pytest.skip("the root of the training data is not given with --root")
    folder = paths.datasets(root, prices.KIND)
    if not (folder / name / "manifest.json").exists():
        pytest.skip(f"the dataset {name} is not generated")
    data = prices.load(name, folder)
    assert prices.check(data) == []
