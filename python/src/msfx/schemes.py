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
"""The closed list of the training schemes that TRX launches.

Each scheme trains on the datasets of some kinds; a dataset of a kind no
scheme trains on is listed, but nothing can be launched on it. A new scheme
is a package beside ``forecast`` (ADR 0033) and its entry here.

Author: Miquel Sas
"""

from msfx.averages.scheme import AVERAGES
from msfx.common.scheme import Scheme
from msfx.forecast.scheme import FORECAST

SCHEMES = (AVERAGES, FORECAST)
"""The schemes, in the order they are offered."""


def for_kind(kind: str | None) -> Scheme | None:
    """Returns the scheme that trains on a kind of dataset.

    Args:
        kind: The kind, or None if the manifest has none.

    Returns:
        The first scheme of the list that trains on it, or None if there is
        none.
    """
    for scheme in SCHEMES:
        if kind in scheme.kinds:
            return scheme
    return None


def position(name: str | None) -> int:
    """Returns where a scheme goes among those offered.

    Args:
        name: The name of the scheme, or None.

    Returns:
        Its position in the list, or the one after the last without a scheme.
    """
    names = [scheme.name for scheme in SCHEMES]
    if name not in names:
        return len(names)
    return names.index(name)
