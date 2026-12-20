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
"""The folder of a training run and its report.

A run is one training of a scheme with one configuration. It leaves a folder,
named after the moment it started and what it trained, with the files the
scheme writes: its settings, its log, and its results.

Author: Miquel Sas
"""

import json
from datetime import datetime
from pathlib import Path
from typing import Any


def create_run(root: Path, name: str) -> Path:
    """Creates the folder of a run.

    Args:
        root: The folder of the runs of the scheme.
        name: What the run trains, like the name of its dataset.

    Returns:
        The folder, named after the moment and the name, like
        2026-12-20-174226-EURUSD-H01-W377.
    """
    stamp = datetime.now().strftime("%Y-%m-%d-%H%M%S")
    folder = root / f"{stamp}-{name}"
    folder.mkdir(parents=True)
    return folder


def write_json(path: Path, content: dict[str, Any]) -> None:
    """Writes a JSON file, readable.

    Args:
        path: The file.
        content: The content.
    """
    with path.open("w", encoding="utf-8") as file:
        json.dump(content, file, indent=2)


class Report:
    """Prints the lines of a run and writes them to its log."""

    def __init__(self, folder: Path) -> None:
        """Creates the report of a run.

        Args:
            folder: The folder of the run.
        """
        self.path = folder / "log.txt"

    def line(self, text: str) -> None:
        """Prints a line and appends it to the log.

        Args:
            text: The line.
        """
        print(text, flush=True)
        with self.path.open("a", encoding="utf-8") as file:
            file.write(f"{text}\n")
