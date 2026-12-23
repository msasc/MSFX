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
"""The fixtures shared by the tests: the small datasets and the real ones.

The small datasets, of the trend spine and of the moving average, are
written and loaded in a temporary folder; the real datasets of the scenario,
of both curves, are loaded when the root of the training data is given with
``--root``, each test of them skipped if its dataset is not exported.

Author: Miquel Sas
"""

from collections.abc import Callable
from pathlib import Path

import numpy as np
import pytest
import small_dataset

from msfx.common import paths
from msfx.data import curves
from msfx.forecast import config

REAL_DATASETS = (config.DATASET, "TD-EURUSD-H01-SMA377", "TD-EURJPY-H01-TS377", "TD-SP500-M30-TS377")
"""The real datasets tested with ``--root``: the scenario, its trend spine,
the moving average of the same width, and the trend spine of another pair
and of an index in another time frame."""


def pytest_addoption(parser: pytest.Parser) -> None:
    """Adds the option of the root of the training data.

    Args:
        parser: The parser of the options of pytest.
    """
    parser.addoption("--root", type=Path, default=None, help="the root of the training data, for the real dataset")


@pytest.fixture(scope="session")
def arrays() -> dict[str, np.ndarray]:
    """The arrays of the small dataset of the trend spine, computed once."""
    values = small_dataset.make_arrays(small_dataset.TREND_SPINE)
    return values


@pytest.fixture(scope="session")
def sma_arrays() -> dict[str, np.ndarray]:
    """The arrays of the small dataset of the moving average, computed once."""
    values = small_dataset.make_arrays(small_dataset.SMA)
    return values


@pytest.fixture
def write(
    tmp_path: Path, arrays: dict[str, np.ndarray], sma_arrays: dict[str, np.ndarray]
) -> Callable[..., curves.Dataset]:
    """Writes a small dataset in a temporary folder, changed or not, and loads it.

    The function written takes the change, or None, and the kind of the
    curve, the trend spine by default.
    """

    def write_and_load(
        change: small_dataset.Change | None = None, kind: str = small_dataset.TREND_SPINE
    ) -> curves.Dataset:
        values = sma_arrays if kind == small_dataset.SMA else arrays
        folder = small_dataset.write(tmp_path, values, change, kind)
        loaded = curves.load(folder.name, tmp_path)
        return loaded

    return write_and_load


@pytest.fixture(scope="session", params=REAL_DATASETS)
def real(request: pytest.FixtureRequest) -> curves.Dataset:
    """Each real dataset, skipping the test without ``--root`` or without the dataset."""
    root = request.config.getoption("--root")
    if root is None:
        pytest.skip("the root of the training data is not given with --root")
    name = request.param
    folder = paths.datasets(root, curves.KIND)
    if not (folder / name / "manifest.json").exists():
        pytest.skip(f"the dataset {name} is not exported")
    dataset = curves.load(name, folder)
    return dataset
