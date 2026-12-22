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
"""The fixtures shared by the tests: the small dataset and the real one.

The small dataset is written and loaded in a temporary folder; the real
dataset of the scenario is loaded when the root of the training data is
given with ``--root``.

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


def pytest_addoption(parser: pytest.Parser) -> None:
    """Adds the option of the root of the training data.

    Args:
        parser: The parser of the options of pytest.
    """
    parser.addoption("--root", type=Path, default=None, help="the root of the training data, for the real dataset")


@pytest.fixture(scope="session")
def arrays() -> dict[str, np.ndarray]:
    """The arrays of the small dataset, computed once."""
    values = small_dataset.make_arrays()
    return values


@pytest.fixture
def write(tmp_path: Path, arrays: dict[str, np.ndarray]) -> Callable[..., curves.Dataset]:
    """Writes the small dataset in a temporary folder, changed or not, and loads it."""

    def write_and_load(change: small_dataset.Change | None = None) -> curves.Dataset:
        small_dataset.write(tmp_path, arrays, change)
        loaded = curves.load(small_dataset.NAME, tmp_path)
        return loaded

    return write_and_load


@pytest.fixture(scope="session")
def real(request: pytest.FixtureRequest) -> curves.Dataset:
    """The dataset of the scenario, skipping the test without ``--root`` or without the dataset."""
    root = request.config.getoption("--root")
    if root is None:
        pytest.skip("the root of the training data is not given with --root")
    folder = paths.datasets(root, curves.KIND)
    if not (folder / config.DATASET / "manifest.json").exists():
        pytest.skip("the dataset of the scenario is not exported")
    dataset = curves.load(config.DATASET, folder)
    return dataset
