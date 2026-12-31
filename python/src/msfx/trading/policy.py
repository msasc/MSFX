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
"""Who decides in the simulator: the narrow interface of the rules and the agent.

Author: Miquel Sas
"""

from abc import ABC, abstractmethod
from dataclasses import dataclass

import numpy as np


@dataclass(frozen=True)
class Situation:
    """What a policy knows of its episodes when it decides.

    Attributes:
        index: The last bar closed of each episode, int64 (episodes).
        side: The position of each, +1 long, -1 short, zero out.
    """

    index: np.ndarray
    side: np.ndarray


class Policy(ABC):
    """Decides an action for each of its episodes at the close of each bar.

    Attributes:
        name: The name, that of its files.
        episodes: The episodes it plays at a time, each on its own.
    """

    name: str
    episodes: int = 1

    @abstractmethod
    def decide(self, situation: Situation) -> np.ndarray:
        """Decides, with what is known at the close of the bar.

        Args:
            situation: The situation of its episodes.

        Returns:
            The action of each episode, one that its situation offers.
        """
