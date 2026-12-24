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
        periods: The periods of the average that the value proposed takes, for
            TRX to propose it by the average chosen, or None if the value
            proposed does not depend on it.
    """

    name: str
    type: str
    label: str
    description: str
    periods: int | None = None

    def describe(self, value: Any) -> dict[str, Any]:
        """Describes the setting with a value, for TRX.

        Args:
            value: The value proposed.

        Returns:
            The name, type, label, description, value and periods.
        """
        content = {
            "name": self.name,
            "type": self.type,
            "label": self.label,
            "description": self.description,
            "value": value,
            "periods": self.periods,
        }
        return content


def check_values(
    settings: tuple[Setting, ...], lowest: dict[str, float], excluded: tuple[str, ...], values: dict[str, Any]
) -> list[str]:
    """Checks the type and the range of the value of each setting.

    Args:
        settings: The settings.
        lowest: The lowest value of each setting, by name.
        excluded: The settings whose lowest value is excluded, numbers.
        values: The values, by name.

    Returns:
        The problems, in plain words.
    """
    problems = []
    for setting in settings:
        value = values.get(setting.name)
        least = lowest[setting.name]
        if setting.type == INTEGER:
            right = isinstance(value, int) and not isinstance(value, bool) and value >= least
            if not right:
                problems.append(f"{setting.label}: a whole number of at least {least}")
            continue
        number = isinstance(value, int | float) and not isinstance(value, bool)
        if setting.name in excluded:
            right = number and value > least
            if not right:
                problems.append(f"{setting.label}: a number greater than {least}")
            continue
        right = number and value >= least
        if not right:
            problems.append(f"{setting.label}: a number of at least {least}")
    return problems


@dataclass(frozen=True)
class Request:
    """What TRX asks to validate or to run.

    Attributes:
        dataset: The name of the dataset, of a kind of the scheme.
        values: The values of the settings by name.
        average: The average to forecast with its weights, as TRX gives it, for
            the schemes that need one; None otherwise.
    """

    dataset: str
    values: dict[str, Any]
    average: dict[str, Any] | None = None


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
        validate: Validates a run: the root of the data and the request.
        run: Runs: the root of the data, the request and the progress; returns
            the folder of the run.
        average: Whether its runs need an average, chosen in TRX.
    """

    name: str
    kinds: tuple[str, ...]
    propose: Callable[[dict[str, Any]], list[dict[str, Any]]]
    validate: Callable[[Path, Request], Validation]
    run: Callable[[Path, Request, Progress], Path]
    average: bool = False
