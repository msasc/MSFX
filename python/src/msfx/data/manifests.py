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
"""The manifest of a dataset, whatever its kind.

Every dataset is a folder with a ``manifest.json`` that tells how it was
built, its ``kind`` among them, the reader that maps it: ``prices`` for the
prices of a series, ``curves`` for those with a curve. The manifests are read alone to list the datasets
without mapping their arrays.

Author: Miquel Sas
"""

import json
from pathlib import Path
from typing import Any

NAME = "manifest.json"
"""The name of the manifest in the folder of a dataset."""


def read(folder: Path) -> dict[str, Any]:
    """Reads the manifest of a dataset.

    Args:
        folder: The folder of the dataset.

    Returns:
        The manifest.
    """
    path = folder / NAME
    with path.open(encoding="utf-8") as file:
        manifest = json.load(file)
    return manifest
