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
"""The folders of the training data, under a root outside the repository.

The root is never written in the code: Java finds it in its class path and
passes it to every command, and a command run by hand takes it with
``--root``. Under it, the datasets exported by Java are kept by kind, and the
runs by training scheme (ADR 0033).

Author: Miquel Sas
"""

import argparse
from pathlib import Path

DATASETS = "datasets"
"""The folder of the datasets exported by Java, one folder per kind."""
RUNS = "runs"
"""The folder of the training runs, one folder per scheme."""


def datasets(root: Path, kind: str) -> Path:
    """Returns the folder of the datasets of a kind.

    Args:
        root: The root of the training data.
        kind: The kind of dataset, like curves.

    Returns:
        The folder.
    """
    folder = root / DATASETS / kind
    return folder


def runs(root: Path, scheme: str) -> Path:
    """Returns the folder of the runs of a scheme.

    Args:
        root: The root of the training data.
        scheme: The name of the scheme, like forecast.

    Returns:
        The folder.
    """
    folder = root / RUNS / scheme
    return folder


def add_root_argument(parser: argparse.ArgumentParser) -> None:
    """Adds the argument of the root to the parser of a command.

    Args:
        parser: The parser.
    """
    parser.add_argument("--root", type=Path, required=True, help="the root of the training data")
