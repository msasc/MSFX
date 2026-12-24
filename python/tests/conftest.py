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
"""The option of the tests for the real datasets.

The small datasets are made by the tests (``small_averages``); the real ones
are tested when the root of the training data is given with ``--root``.

Author: Miquel Sas
"""

from pathlib import Path

import pytest


def pytest_addoption(parser: pytest.Parser) -> None:
    """Adds the option of the root of the training data.

    Args:
        parser: The parser of the options of pytest.
    """
    parser.addoption("--root", type=Path, default=None, help="the root of the training data, for the real datasets")
