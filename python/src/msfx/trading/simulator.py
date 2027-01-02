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
"""The simulator of positions, orders and costs, for many episodes at once.

Each step replays one bar. The decision is taken with the bar closed and is
filled in the next one, with these rules (docs/trading-agent.md, section 4):

- An entry, only from out, and a close are filled at the open of the next bar,
  with the slippage against; the entry pays the spread too.
- The two orders are measured from the price of the entry, in units, and work
  from it: the bar of the entry can already end the trade.
- The stop loss is executed when the price reaches it, at its price with the
  slippage; if the bar opens beyond it, at that open with the slippage.
- The stop profit needs the price to go through it, and is filled at its price
  without slippage; if the bar opens beyond it, at that open, which is better.
- If a bar reaches both orders, the stop loss is taken as the first.
- A position held through a night pays the swap.
- The entry and the exit, whatever ends the trade, pay a commission each, apart
  from the price filled, so it does not move the orders.

The reward of a bar is the change of the position in it, less its costs, as a
fraction of the price of the entry, so the rewards of a trade add up to its
result.

Author: Miquel Sas
"""

from dataclasses import dataclass

import numpy as np

from msfx.trading.costs import Costs
from msfx.trading.market import Market
from msfx.trading.position import LONG, OUT, REASONS, SHORT, Action, Reason, Trade

NONE = -1
"""The code of the reason of a trade that goes on."""


@dataclass(frozen=True)
class Situation:
    """What whoever decides knows of the episodes at the close of a bar.

    Attributes:
        index: The last bar closed of each episode, int64 (episodes).
        side: The position of each, +1 long, -1 short, zero out.
    """

    index: np.ndarray
    side: np.ndarray


@dataclass(frozen=True)
class Orders:
    """The distances of the two orders from the price of the entry, in units.

    Attributes:
        stop_loss: The distance of the stop loss.
        stop_profit: The distance of the stop profit.
    """

    stop_loss: float
    stop_profit: float


class Simulator:
    """Replays a stretch of the history for some episodes, each on its own.

    Attributes:
        trades: The trades ended, each with the number of its episode.
    """

    def __init__(self, market: Market, costs: Costs, orders: Orders, starts: np.ndarray, steps: int) -> None:
        """Creates the simulator, every episode out.

        Args:
            market: The market.
            costs: The costs.
            orders: The distances of the orders.
            starts: The first bar closed of each episode, that of its first
                decision.
            steps: The bars that follow it, the same for all.

        Raises:
            ValueError: If a distance is not positive, or an episode goes past
                the end or starts where the unit is not known yet.
        """
        if not (orders.stop_loss > 0 and orders.stop_profit > 0):
            raise ValueError("the distances of the orders must be positive")
        index = np.array(starts, dtype=np.int64)
        if np.min(index) < 0 or np.max(index) + steps >= len(market.bars):
            raise ValueError("an episode goes out of the series")
        if np.any(np.isnan(market.unit[index])):
            raise ValueError("an episode starts before the first unit is known")
        episodes = len(index)
        self.trades: list[tuple[int, Trade]] = []
        self._market = market
        self._costs = costs
        self._orders = orders
        self._index = index
        self._left = steps
        self._side = np.zeros(episodes, dtype=np.int64)
        self._entry_index = np.zeros(episodes, dtype=np.int64)
        self._entry = np.ones(episodes)
        self._stop_loss = np.zeros(episodes)
        self._stop_profit = np.zeros(episodes)
        self._swap = np.zeros(episodes)

    @property
    def left(self) -> int:
        """The steps left."""
        return self._left

    def situation(self) -> Situation:
        """Returns what is known at the close of the bar.

        Returns:
            The situation of the episodes, a copy.
        """
        situation = Situation(self._index.copy(), self._side.copy())
        return situation

    def step(self, actions: np.ndarray) -> np.ndarray:
        """Fills the actions and replays the next bar.

        Args:
            actions: The action of each episode, decided at the last close.

        Returns:
            The reward of each episode in the bar.

        Raises:
            ValueError: If there are no steps left, or an action is not one that
                the situation of its episode offers.
        """
        if self._left == 0:
            raise ValueError("the episodes have ended")
        self._check(actions)
        costs = self._costs
        bar = self._index + 1
        opens, highs, lows, closes = self._market.bars[bar].T

        # The night is charged to the positions that come from the bar before.
        carried = self._side != OUT
        rate = np.where(self._side == LONG, costs.swap_long, costs.swap_short)
        swap = np.where(carried, self._market.nights[bar] * rate, 0.0)
        self._swap += swap
        before = np.where(carried, self._market.bars[self._index, 3], 0.0)

        opening = np.isin(actions, (Action.OPEN_LONG, Action.OPEN_SHORT))
        if np.any(opening):
            self._open(opening, actions, bar, opens)
        before = np.where(opening, self._entry, before)

        side = self._side
        closing = actions == Action.CLOSE
        exits, reasons = self._execute(closing, opens, highs, lows)
        after = np.where(reasons == NONE, closes, exits)
        executions = opening.astype(np.int64) + (reasons != NONE)
        change = side * (after - before) - swap - executions * costs.commission
        rewards = np.where(side == OUT, 0.0, change / self._entry)

        self._index = bar
        self._left -= 1
        for episode in np.flatnonzero(reasons != NONE):
            self._end(int(episode), float(exits[episode]), REASONS[reasons[episode]])
        return rewards

    def finish(self) -> np.ndarray:
        """Values the positions still open at the last close, as if closed there.

        They are recorded as trades that go on, with the slippage and the
        commission of closing them.

        Returns:
            The reward of each episode, those costs.
        """
        closes = self._market.bars[self._index, 3]
        open_now = self._side != OUT
        paid = self._costs.slippage + self._costs.commission
        rewards = np.where(open_now, -paid / self._entry, 0.0)
        for episode in np.flatnonzero(open_now):
            price = float(closes[episode] - self._side[episode] * self._costs.slippage)
            self._end(int(episode), price, Reason.OPEN)
        return rewards

    def _check(self, actions: np.ndarray) -> None:
        """Checks that each action is one its situation offers.

        Args:
            actions: The actions.

        Raises:
            ValueError: If one is not.
        """
        out = self._side == OUT
        if len(actions) != len(out):
            raise ValueError(f"{len(actions)} actions for {len(out)} episodes")
        closes = actions == Action.CLOSE
        opens = np.isin(actions, (Action.OPEN_LONG, Action.OPEN_SHORT))
        if np.any(closes & out) or np.any(opens & ~out):
            raise ValueError("only a position can be closed, and only out can one be opened")

    def _open(self, opening: np.ndarray, actions: np.ndarray, bar: np.ndarray, opens: np.ndarray) -> None:
        """Opens positions and sets their two orders.

        Args:
            opening: The episodes that open.
            actions: The actions.
            bar: The bar that starts.
            opens: Its open.
        """
        side = np.where(actions == Action.OPEN_LONG, LONG, SHORT)
        unit = self._market.unit[self._index]
        entry = opens + side * (self._costs.spread + self._costs.slippage)
        stop_loss = entry * (1 - side * self._orders.stop_loss * unit)
        stop_profit = entry * (1 + side * self._orders.stop_profit * unit)
        self._side = np.where(opening, side, self._side)
        self._entry_index = np.where(opening, bar, self._entry_index)
        self._entry = np.where(opening, entry, self._entry)
        self._stop_loss = np.where(opening, stop_loss, self._stop_loss)
        self._stop_profit = np.where(opening, stop_profit, self._stop_profit)
        self._swap = np.where(opening, 0.0, self._swap)

    def _execute(
        self, closing: np.ndarray, opens: np.ndarray, highs: np.ndarray, lows: np.ndarray
    ) -> tuple[np.ndarray, np.ndarray]:
        """Ends the positions that close or whose orders the bar reaches.

        Args:
            closing: The episodes that close.
            opens: The open of the bar.
            highs: The high.
            lows: The low.

        Returns:
            The price of the exit of each episode, and the code of its reason,
            ``NONE`` if its position goes on or there is none.
        """
        side = self._side
        slippage = side * self._costs.slippage
        held = (side != OUT) & ~closing
        worst = np.where(side == LONG, lows, highs)
        best = np.where(side == LONG, highs, lows)
        opens_at_loss = side * (opens - self._stop_loss) <= 0
        opens_at_profit = side * (opens - self._stop_profit) > 0
        reaches_loss = side * (worst - self._stop_loss) <= 0
        reaches_profit = side * (best - self._stop_profit) > 0
        # In order: the first that holds is what happens.
        cases = [
            closing,
            held & opens_at_loss,
            held & opens_at_profit,
            held & reaches_loss,
            held & reaches_profit,
        ]
        prices = [
            opens - slippage,
            opens - slippage,
            opens,
            self._stop_loss - slippage,
            self._stop_profit,
        ]
        closed = REASONS.index(Reason.CLOSED)
        loss = REASONS.index(Reason.STOP_LOSS)
        profit = REASONS.index(Reason.STOP_PROFIT)
        exits = np.select(cases, prices, 0.0)
        reasons = np.select(cases, [closed, loss, profit, loss, profit], NONE)
        return exits, reasons

    def _end(self, episode: int, price: float, reason: Reason) -> None:
        """Records the trade of an episode, which is out from then on.

        Args:
            episode: The episode.
            price: The price of the exit.
            reason: How the trade ended.
        """
        time = self._market.time
        costs = self._costs
        side = int(self._side[episode])
        first = int(self._entry_index[episode])
        last = int(self._index[episode])
        entry = float(self._entry[episode])
        swap = float(self._swap[episode])
        slips = 1 if reason == Reason.STOP_PROFIT else 2
        commission = 2 * costs.commission
        result = side * (price - entry) - swap - commission
        trade = Trade(
            side=side,
            entry_index=first,
            entry_time=int(time[first]),
            entry_price=entry,
            stop_loss=float(self._stop_loss[episode]),
            stop_profit=float(self._stop_profit[episode]),
            exit_index=last,
            exit_time=int(time[last]),
            exit_price=price,
            reason=reason,
            spread=costs.spread / costs.point,
            slippage=slips * costs.slippage / costs.point,
            swap=swap / costs.point,
            commission=commission / costs.point,
            points=result / costs.point,
            percent=100 * result / entry,
        )
        self.trades.append((episode, trade))
        self._side[episode] = OUT
