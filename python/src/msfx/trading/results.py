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
"""The summary of what a trader did in a period.

Author: Miquel Sas
"""

from collections.abc import Sequence
from dataclasses import asdict, dataclass, fields

import numpy as np

from msfx.trading.position import Reason, Trade


@dataclass(frozen=True)
class Summary:
    """The summary of a trader, or the average of several.

    The percentages of the results are of the price of each entry, added up with
    no reinvestment: always one contract.

    Attributes:
        trades: The number of trades.
        won: The share that won, after costs, in percentage.
        result: The result of all, after costs, in percentage.
        fall: The worst fall from the highest result before, in percentage.
        costs: The spread, the slippage, the swap and the commission of all, in
            percentage.
        bars: The bars of a trade, on average.
        busy: The share of the bars with a position, in percentage.
        stop_loss: The trades ended by the stop loss.
        stop_profit: The trades ended by the stop profit.
        closed: The trades closed by who decides.
        open: The trades not ended.
    """

    trades: float
    won: float
    result: float
    fall: float
    costs: float
    bars: float
    busy: float
    stop_loss: float
    stop_profit: float
    closed: float
    open: float

    def describe(self) -> dict[str, float]:
        """Describes the summary for its file.

        Returns:
            Its values by name.
        """
        content = {name: round(value, 4) for name, value in asdict(self).items()}
        return content


def summarize(trades: Sequence[Trade], fall: float, steps: int, point: float) -> Summary:
    """Summarizes the trades of a trader.

    Args:
        trades: The trades.
        fall: The worst fall, as a fraction.
        steps: The bars of the period.
        point: The price of a point.

    Returns:
        The summary, all zeros without trades.
    """
    count = len(trades)
    if count == 0:
        return Summary(*([0.0] * len(fields(Summary))))
    costs = sum(
        (trade.spread + trade.slippage + trade.swap + trade.commission) * point / trade.entry_price for trade in trades
    )
    held = sum(trade.bars for trade in trades)
    ends = {reason: sum(trade.reason == reason for trade in trades) for reason in Reason}
    summary = Summary(
        trades=float(count),
        won=100 * sum(trade.points > 0 for trade in trades) / count,
        result=sum(trade.percent for trade in trades),
        fall=100 * fall,
        costs=100 * costs,
        bars=held / count,
        busy=100 * held / steps,
        stop_loss=float(ends[Reason.STOP_LOSS]),
        stop_profit=float(ends[Reason.STOP_PROFIT]),
        closed=float(ends[Reason.CLOSED]),
        open=float(ends[Reason.OPEN]),
    )
    return summary


def average(summaries: Sequence[Summary]) -> Summary:
    """Averages the summaries of several traders.

    Args:
        summaries: The summaries, at least one.

    Returns:
        The average of each value.
    """
    rows = np.array([list(asdict(summary).values()) for summary in summaries])
    means = rows.mean(axis=0)
    summary = Summary(*[float(mean) for mean in means])
    return summary
