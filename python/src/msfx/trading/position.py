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
"""The actions, the ends of a trade, and the record of a trade.

A position is a sign, +1 long and -1 short, zero when out, so each formula of
the simulator is written once for both sides.

Author: Miquel Sas
"""

from dataclasses import dataclass
from enum import IntEnum, StrEnum
from typing import Any

LONG = 1
"""The sign of a long position."""
SHORT = -1
"""The sign of a short position."""
OUT = 0
"""The sign without a position."""


class Action(IntEnum):
    """What can be decided at the close of a bar.

    Out, to wait or to open; in a position, to wait, which is to hold it, or to
    close it.
    """

    WAIT = 0
    OPEN_LONG = 1
    OPEN_SHORT = 2
    CLOSE = 3


class Reason(StrEnum):
    """How a trade ended."""

    STOP_LOSS = "stop_loss"
    STOP_PROFIT = "stop_profit"
    CLOSED = "closed"
    OPEN = "open"


REASONS = (Reason.STOP_LOSS, Reason.STOP_PROFIT, Reason.CLOSED, Reason.OPEN)
"""The ends by their code in the simulator. ``OPEN`` is a trade not ended when
the period does, valued at its last close."""


@dataclass(frozen=True)
class Trade:
    """The record of a trade.

    The indices and times are those of the bars: the entry is at the open of its
    bar, the exit somewhere within its own. The prices of the entry and the exit
    have the spread and the slippage in them; the swap and the commission are
    charged apart.

    Attributes:
        side: +1 long, -1 short.
        entry_index: The bar of the entry.
        entry_time: Its start, UTC milliseconds.
        entry_price: The price filled.
        stop_loss: The price of the stop loss.
        stop_profit: The price of the stop profit.
        exit_index: The bar of the exit.
        exit_time: Its start, UTC milliseconds.
        exit_price: The price filled.
        reason: How it ended.
        spread: The spread paid, in points.
        slippage: The slippage paid, in points.
        swap: The swap paid, in points.
        commission: The commission paid, in points, that of the entry and that
            of the exit.
        points: The result in points, less every cost.
        percent: The result as a percentage of the price of the entry.
    """

    side: int
    entry_index: int
    entry_time: int
    entry_price: float
    stop_loss: float
    stop_profit: float
    exit_index: int
    exit_time: int
    exit_price: float
    reason: Reason
    spread: float
    slippage: float
    swap: float
    commission: float
    points: float
    percent: float

    @property
    def bars(self) -> int:
        """The bars it lasted, that of the entry and that of the exit included."""
        return self.exit_index - self.entry_index + 1

    def describe(self) -> dict[str, Any]:
        """Describes the trade for the file that TRX reads.

        Returns:
            The trade, without the indices, that only this dataset has.
        """
        content = {
            "side": "long" if self.side == LONG else "short",
            "entryTime": self.entry_time,
            "entryPrice": round(self.entry_price, 8),
            "stopLoss": round(self.stop_loss, 8),
            "stopProfit": round(self.stop_profit, 8),
            "exitTime": self.exit_time,
            "exitPrice": round(self.exit_price, 8),
            "reason": str(self.reason),
            "bars": self.bars,
            "spread": round(self.spread, 4),
            "slippage": round(self.slippage, 4),
            "swap": round(self.swap, 4),
            "commission": round(self.commission, 4),
            "points": round(self.points, 4),
            "percent": round(self.percent, 6),
        }
        return content
