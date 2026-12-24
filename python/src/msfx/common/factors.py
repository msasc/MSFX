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
"""The settings given as factors of a number of bars, turned into bars.

Author: Miquel Sas
"""

import math


def bars(width: int, factor: float) -> int:
    """Turns a factor of a number of bars into bars, rounding half up.

    Args:
        width: The number of bars.
        factor: The factor.

    Returns:
        The bars, like 14 for 0.0625 times 220.
    """
    count = math.floor(width * factor + 0.5)
    return count
