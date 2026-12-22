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
"""What a training scheme gives to be launched from TRX.

A scheme trains on the datasets of some kinds. For a dataset it proposes
its settings, each with a type, a label and a description that TRX shows in
its dialog; it validates the settings edited, telling the problems in plain
words and the total work of the run; and it runs. The closed list of the
schemes is ``msfx.schemes``.

Author: Miquel Sas
"""

from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from msfx.common.progress import Progress

INTEGER = "integer"
"""The type of a setting that is a whole number."""
NUMBER = "number"
"""The type of a setting that is a number with decimals."""


@dataclass(frozen=True)
class Setting:
    """A setting of a run, as TRX shows it.

    Attributes:
        name: The name, the key of its value.
        type: The type, ``INTEGER`` or ``NUMBER``.
        label: The label of its field.
        description: What it means, the tip of its field.
    """

    name: str
    type: str
    label: str
    description: str

    def describe(self, value: Any) -> dict[str, Any]:
        """Describes the setting with a value, for TRX.

        Args:
            value: The value proposed.

        Returns:
            The name, type, label, description and value.
        """
        content = {
            "name": self.name,
            "type": self.type,
            "label": self.label,
            "description": self.description,
            "value": value,
        }
        return content


@dataclass(frozen=True)
class Validation:
    """The validation of the settings of a run.

    Attributes:
        problems: The problems, in plain words, empty if the run can start.
        work: The total work of the run when it starts, the latest it can end,
            zero with problems.
        positions: The valid positions of each period, empty when the dataset
            could not be read.
    """

    problems: list[str]
    work: int
    positions: dict[str, int]

    def describe(self) -> dict[str, Any]:
        """Describes the validation, for TRX.

        Returns:
            The problems, the work and the positions.
        """
        content = {"problems": self.problems, "work": self.work, "positions": self.positions}
        return content


@dataclass(frozen=True)
class Scheme:
    """A training scheme launched from TRX.

    Attributes:
        name: The name, the folder of its runs.
        kinds: The kinds of the datasets it trains on.
        propose: Gives the settings proposed for a dataset, from its manifest.
        validate: Validates the settings of a run: the root, the dataset and the
            values by name.
        run: Runs: the root, the dataset, the values by name and the progress;
            returns the folder of the run.
    """

    name: str
    kinds: tuple[str, ...]
    propose: Callable[[dict[str, Any]], list[dict[str, Any]]]
    validate: Callable[[Path, str, dict[str, Any]], Validation]
    run: Callable[[Path, str, dict[str, Any], Progress], Path]
