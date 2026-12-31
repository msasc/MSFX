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
"""The simple rules, the rivals the agent has to beat after costs.

Author: Miquel Sas
"""

import numpy as np

from msfx.trading.policy import Policy, Situation
from msfx.trading.position import OUT, SHORT, Action

RANDOM_TRADERS = 100
"""The random traders: together they tell how much of a result can be luck."""
RANDOM_WAIT = 24
"""The bars a random trader stays out, on average."""


class StayOut(Policy):
    """Never trades."""

    name = "stay_out"

    def decide(self, situation: Situation) -> np.ndarray:
        """Waits.

        Args:
            situation: The situation of its episodes.

        Returns:
            To wait, always.
        """
        actions = np.full(len(situation.side), Action.WAIT)
        return actions


class AlwaysLong(Policy):
    """Is always long: opens again as soon as its orders end a trade."""

    name = "always_long"

    def decide(self, situation: Situation) -> np.ndarray:
        """Opens a long when out.

        Args:
            situation: The situation of its episodes.

        Returns:
            The actions.
        """
        actions = np.where(situation.side == OUT, Action.OPEN_LONG, Action.WAIT)
        return actions


class AlwaysShort(Policy):
    """Is always short: opens again as soon as its orders end a trade."""

    name = "always_short"

    def decide(self, situation: Situation) -> np.ndarray:
        """Opens a short when out.

        Args:
            situation: The situation of its episodes.

        Returns:
            The actions.
        """
        actions = np.where(situation.side == OUT, Action.OPEN_SHORT, Action.WAIT)
        return actions


class RandomEntries(Policy):
    """Opens at random, long or short, and leaves the end to the orders."""

    name = "random"
    episodes = RANDOM_TRADERS

    def __init__(self, seed: int) -> None:
        """Creates the random traders.

        Args:
            seed: The seed of the random numbers.
        """
        self._generator = np.random.default_rng(seed)

    def decide(self, situation: Situation) -> np.ndarray:
        """Opens now and then when out, a side as likely as the other.

        Args:
            situation: The situation of its episodes.

        Returns:
            The actions.
        """
        size = len(situation.side)
        chance = self._generator.random(size)
        long = self._generator.random(size) < 0.5
        opens = (situation.side == OUT) & (chance < 1 / RANDOM_WAIT)
        opening = np.where(long, Action.OPEN_LONG, Action.OPEN_SHORT)
        actions = np.where(opens, opening, Action.WAIT)
        return actions


class AveragesCross(Policy):
    """Is on the side of the fast average: long above the slow one, short below.

    When they cross, it closes, and opens the other side at the next bar: a
    position is not inverted in one step. When its orders end a trade and the
    averages have not crossed, it opens the same side again.
    """

    name = "averages_cross"

    def __init__(self, fast: np.ndarray, slow: np.ndarray) -> None:
        """Creates the rule.

        Args:
            fast: The fast average at each bar of the series, NaN where it is
                not known: there the rule waits.
            slow: The slow one.
        """
        self._sides = np.nan_to_num(np.sign(fast - slow), nan=OUT)

    def decide(self, situation: Situation) -> np.ndarray:
        """Opens the side of the fast average, and closes when it changes.

        Args:
            situation: The situation of its episodes.

        Returns:
            The actions.
        """
        wanted = self._sides[situation.index]
        out = situation.side == OUT
        opening = np.where(wanted == SHORT, Action.OPEN_SHORT, Action.OPEN_LONG)
        opening = np.where(wanted == OUT, Action.WAIT, opening)
        crossed = wanted == -situation.side
        holding = np.where(crossed, Action.CLOSE, Action.WAIT)
        actions = np.where(out, opening, holding)
        return actions
