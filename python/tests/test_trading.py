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
"""Tests the simulator of positions with prices written by hand.

The series is flat at 100 but for the bars each test writes, and the unit is
set to 1 %, so with the orders at 2 and 4 units a long opened at 100 without
costs has its stop loss at 98 and its stop profit at 104.

Author: Miquel Sas
"""

import json
import os
import subprocess
import sys
from datetime import UTC, datetime
from pathlib import Path
from typing import Any

import numpy as np
import pytest
import small_averages
from recording import RecordingProgress

from msfx.common import paths, progress
from msfx.common.progress import STOPPED, SUCCEEDED, Progress
from msfx.data import prices
from msfx.trading import costs as trading_costs
from msfx.trading import market as markets
from msfx.trading import rules, run
from msfx.trading.costs import Costs
from msfx.trading.market import Market
from msfx.trading.policy import Situation
from msfx.trading.position import Action, Reason, Trade
from msfx.trading.simulator import Orders, Simulator

FREE = Costs(point=1.0, spread=0.0, slippage=0.0, swap_long=0.0, swap_short=0.0, commission=0.0)
"""No costs."""
CHARGED = Costs(point=0.1, spread=0.2, slippage=0.1, swap_long=0.05, swap_short=0.03, commission=0.0)
"""Costs easy to follow by hand, without a commission."""
ORDERS = Orders(stop_loss=2, stop_profit=4)
"""The distances of the orders."""
SIZE = 8
"""The bars of a series written by hand."""
SHAPE = {"spread": 0.5, "slippage": 0.5, "swapLong": 0.5, "swapShort": 0.5, "commission": 0.35, "point": 0.0001}
"""The costs of EURUSD, as TRX gives them."""


def _market(changes: dict[int, tuple[float, float, float, float]], nights: dict[int, int] | None = None) -> Market:
    """Makes a series of bars flat at 100, with some written.

    Args:
        changes: The open, high, low and close of the bars written.
        nights: The nights of some bars, none in the rest.

    Returns:
        The market, with a unit of 1 %.
    """
    bars = np.full((SIZE, 4), 100.0)
    for index, bar in changes.items():
        bars[index] = bar
    counts = np.zeros(SIZE, dtype=np.int64)
    for index, count in (nights or {}).items():
        counts[index] = count
    time = 3_600_000 * np.arange(SIZE, dtype=np.int64)
    return Market(time, bars, np.full(SIZE, 0.01), counts)


def _play(market: Market, costs: Costs, actions: list[Action], finish: bool = False) -> tuple[list[Trade], float]:
    """Plays one episode from the first bar, waiting after the actions.

    Args:
        market: The market.
        costs: The costs.
        actions: The first actions.
        finish: Whether to value at the end the position still open.

    Returns:
        The trades, and the sum of the rewards.
    """
    simulator = Simulator(market, costs, ORDERS, np.array([0]), SIZE - 1)
    total = 0.0
    for step in range(SIZE - 1):
        action = actions[step] if step < len(actions) else Action.WAIT
        total += float(simulator.step(np.array([action]))[0])
    if finish:
        total += float(simulator.finish()[0])
    trades = [trade for _, trade in simulator.trades]
    return trades, total


def _one(market: Market, costs: Costs, actions: list[Action], finish: bool = False) -> Trade:
    """Plays an episode with one trade, whose rewards add up to its result.

    Args:
        market: The market.
        costs: The costs.
        actions: The first actions.
        finish: Whether to value at the end the position still open.

    Returns:
        The trade.
    """
    trades, total = _play(market, costs, actions, finish)
    assert len(trades) == 1
    trade = trades[0]
    assert total * 100 == pytest.approx(trade.percent)
    return trade


def test_entry_is_at_the_next_open_with_the_costs_against() -> None:
    """The entry pays the spread and the slippage, and the orders are measured from it."""
    market = _market({1: (100.5, 101, 100, 100.5)})
    long = _one(market, CHARGED, [Action.OPEN_LONG, Action.CLOSE])
    assert long.entry_index == 1
    assert long.entry_price == pytest.approx(100.8)
    assert long.stop_loss == pytest.approx(100.8 * 0.98)
    assert long.stop_profit == pytest.approx(100.8 * 1.04)
    assert long.exit_index == 2
    assert long.exit_price == pytest.approx(99.9)
    assert long.reason == Reason.CLOSED
    assert long.points == pytest.approx(-9)
    assert (long.spread, long.slippage) == (pytest.approx(2), pytest.approx(2))
    short = _one(market, CHARGED, [Action.OPEN_SHORT, Action.CLOSE])
    assert short.entry_price == pytest.approx(100.2)
    assert short.stop_loss == pytest.approx(100.2 * 1.02)
    assert short.stop_profit == pytest.approx(100.2 * 0.96)
    assert short.exit_price == pytest.approx(100.1)
    assert short.points == pytest.approx(1)


@pytest.mark.parametrize(
    ("bar", "costs", "price", "reason"),
    [
        ((100, 100, 98, 99), FREE, 98, Reason.STOP_LOSS),
        ((97, 99, 96, 98), FREE, 97, Reason.STOP_LOSS),
        ((100, 104.5, 100, 104), FREE, 104, Reason.STOP_PROFIT),
        ((106, 107, 105, 106), FREE, 106, Reason.STOP_PROFIT),
        ((100, 105, 97, 104), FREE, 98, Reason.STOP_LOSS),
    ],
    ids=["reached", "opens beyond the loss", "through the profit", "opens beyond the profit", "both"],
)
def test_orders_of_a_long(bar: tuple[float, ...], costs: Costs, price: float, reason: Reason) -> None:
    """A stop at its price or at the open beyond it, and the loss first when a bar reaches both."""
    trade = _one(_market({3: bar}), costs, [Action.OPEN_LONG])
    assert trade.exit_index == 3
    assert trade.exit_price == pytest.approx(price)
    assert trade.reason == reason


@pytest.mark.parametrize(
    ("bar", "price", "reason"),
    [
        ((100, 102, 100, 101), 102, Reason.STOP_LOSS),
        ((103, 104, 101, 102), 103, Reason.STOP_LOSS),
        ((100, 100, 95.5, 96), 96, Reason.STOP_PROFIT),
        ((94, 95, 93, 94), 94, Reason.STOP_PROFIT),
        ((100, 103, 95, 96), 102, Reason.STOP_LOSS),
    ],
    ids=["reached", "opens beyond the loss", "through the profit", "opens beyond the profit", "both"],
)
def test_orders_of_a_short(bar: tuple[float, ...], price: float, reason: Reason) -> None:
    """The same rules with the sides exchanged."""
    trade = _one(_market({3: bar}), FREE, [Action.OPEN_SHORT])
    assert trade.exit_index == 3
    assert trade.exit_price == pytest.approx(price)
    assert trade.reason == reason


def test_slippage_only_against_a_stop_loss() -> None:
    """A stop loss slips, within the bar and at an open beyond it; a stop profit never does."""
    slips = Costs(point=1.0, spread=0.0, slippage=0.5, swap_long=0.0, swap_short=0.0, commission=0.0)
    entry = 100.5
    within = _one(_market({3: (100, 100, 98, 99)}), slips, [Action.OPEN_LONG])
    assert within.exit_price == pytest.approx(entry * 0.98 - 0.5)
    beyond = _one(_market({3: (97, 99, 96, 98)}), slips, [Action.OPEN_LONG])
    assert beyond.exit_price == pytest.approx(96.5)
    assert beyond.slippage == pytest.approx(1)
    profit = _one(_market({3: (100, 105, 100, 104)}), slips, [Action.OPEN_LONG])
    assert profit.exit_price == pytest.approx(entry * 1.04)
    assert profit.slippage == pytest.approx(0.5)


def test_the_profit_has_to_be_gone_through() -> None:
    """A price that only touches the stop profit does not execute it."""
    trades, _ = _play(_market({3: (100, 104, 100, 103)}), FREE, [Action.OPEN_LONG])
    assert trades == []


def test_the_bar_of_the_entry_can_end_the_trade() -> None:
    """The orders work from the entry, and the agent can open again from the close of that bar."""
    market = _market({1: (100, 100, 97, 99)})
    trades, _ = _play(market, FREE, [Action.OPEN_LONG, Action.OPEN_SHORT], finish=True)
    assert [trade.reason for trade in trades] == [Reason.STOP_LOSS, Reason.OPEN]
    assert trades[0].bars == 1
    assert trades[1].entry_index == 2


def test_a_close_leaves_the_rest_of_its_bar_out() -> None:
    """A position closed at an open is not reached by its orders later in the bar."""
    trade = _one(_market({3: (100, 101, 90, 95)}), FREE, [Action.OPEN_LONG, Action.WAIT, Action.CLOSE])
    assert trade.reason == Reason.CLOSED
    assert trade.exit_price == pytest.approx(100)


def test_the_swap_of_each_night_held() -> None:
    """The nights are charged to the positions that come from the bar before, those of a weekend together."""
    market = _market({}, nights={1: 1, 2: 1, 4: 3})
    long = _one(market, CHARGED, [Action.OPEN_LONG], finish=True)
    assert long.swap == pytest.approx(4 * 0.5)
    assert long.points == pytest.approx(-(3 + 1 + 2))
    short = _one(market, CHARGED, [Action.OPEN_SHORT], finish=True)
    assert short.swap == pytest.approx(4 * 0.3)


def test_the_commission_of_each_execution() -> None:
    """It is paid at the entry and at any exit, the stop profit too, and moves neither the prices nor the orders."""
    costs = Costs(point=0.1, spread=0.0, slippage=0.0, swap_long=0.0, swap_short=0.0, commission=0.04)
    market = _market({3: (100, 105, 100, 104)})
    profit = _one(market, costs, [Action.OPEN_LONG])
    assert (profit.entry_price, profit.stop_loss, profit.stop_profit) == pytest.approx((100, 98, 104))
    assert profit.exit_price == pytest.approx(104)
    assert profit.commission == pytest.approx(0.8)
    assert profit.points == pytest.approx(40 - 0.8)
    loss = _one(market, costs, [Action.OPEN_SHORT])
    assert loss.reason == Reason.STOP_LOSS
    assert loss.points == pytest.approx(-20 - 0.8)
    closed = _one(market, costs, [Action.OPEN_LONG, Action.CLOSE])
    assert closed.points == pytest.approx(-0.8)
    left_open = _one(_market({}), costs, [Action.OPEN_LONG], finish=True)
    assert left_open.points == pytest.approx(-0.8)
    simulator = Simulator(market, costs, ORDERS, np.array([0]), SIZE - 1)
    rewards = [float(simulator.step(np.array([action]))[0]) for action in (Action.OPEN_LONG, Action.CLOSE)]
    assert rewards == pytest.approx([-0.0004, -0.0004])
    same_bar = _one(_market({1: (100, 100, 97, 99)}), costs, [Action.OPEN_LONG])
    assert same_bar.points == pytest.approx(-20 - 0.8)


def test_a_position_open_at_the_end() -> None:
    """It is valued at the last close with the slippage of closing it, and marked as open."""
    trade = _one(_market({7: (100, 103, 100, 102)}), CHARGED, [Action.OPEN_LONG], finish=True)
    assert trade.reason == Reason.OPEN
    assert trade.exit_price == pytest.approx(101.9)


def test_only_the_actions_offered() -> None:
    """Nothing to close when out, and a position is neither added to nor inverted."""
    simulator = Simulator(_market({}), FREE, ORDERS, np.array([0, 0]), SIZE - 1)
    with pytest.raises(ValueError, match="only a position"):
        simulator.step(np.array([Action.CLOSE, Action.WAIT]))
    simulator.step(np.array([Action.OPEN_LONG, Action.WAIT]))
    for action in (Action.OPEN_LONG, Action.OPEN_SHORT):
        with pytest.raises(ValueError, match="only a position"):
            simulator.step(np.array([action, Action.WAIT]))


def test_episodes_do_not_mix() -> None:
    """Each episode has its own bar, position and trades."""
    market = _market({3: (100, 100, 97, 98)})
    simulator = Simulator(market, FREE, ORDERS, np.array([0, 2]), 3)
    rewards = simulator.step(np.array([Action.OPEN_LONG, Action.OPEN_SHORT]))
    assert rewards == pytest.approx([0, 0.02])
    simulator.step(np.array([Action.WAIT, Action.CLOSE]))
    simulator.step(np.array([Action.WAIT, Action.WAIT]))
    assert simulator.left == 0
    ended = [(episode, trade.reason, trade.exit_index) for episode, trade in simulator.trades]
    assert ended == [(1, Reason.CLOSED, 4), (0, Reason.STOP_LOSS, 3)]


def test_the_unit() -> None:
    """The unit is the average range of 20 groups of 24 bars, and looks only back."""
    bars = small_averages.random_bars(700)
    unit = markets.average_ranges(bars)
    assert np.all(np.isnan(unit[: markets.UNIT_WINDOW - 1]))
    for index in (479, 555, 699):
        ranges = []
        for number in range(20):
            group = bars[index - 24 * number - 23 : index - 24 * number + 1]
            ranges.append(group[:, 1].max() / group[:, 2].min() - 1)
        assert unit[index] == pytest.approx(np.mean(ranges))
    changed = bars.copy()
    changed[556:] *= 2
    assert markets.average_ranges(changed)[555] == unit[555]


def test_the_unit_of_java() -> None:
    """The unit is that of the images, drawn in Java: the same bars and numbers as its test (TestTradingImages)."""
    rows = []
    for i in range(700):
        close = 100 + (i * 37 % 101) / 10
        rows.append((close, close + (i * 13 % 7) / 10 + 0.1, close - (i * 29 % 11) / 10 - 0.1, close))
    unit = markets.average_ranges(np.array(rows))
    expected = [0.10628212725348292, 0.10662035813664494, 0.10802824262038753]
    assert unit[[479, 555, 699]] == pytest.approx(expected, abs=1e-12)


def test_the_nights() -> None:
    """A night at 17:00 of New York, in winter and in summer, and three for a weekend."""
    moments = [
        datetime(2026, 1, 14, 21, tzinfo=UTC),
        datetime(2026, 1, 14, 22, tzinfo=UTC),
        datetime(2026, 1, 16, 21, tzinfo=UTC),
        datetime(2026, 1, 18, 22, tzinfo=UTC),
        datetime(2026, 7, 14, 20, tzinfo=UTC),
        datetime(2026, 7, 14, 21, tzinfo=UTC),
    ]
    time = np.array([int(moment.timestamp() * 1000) for moment in moments])
    nights = markets.count_nights(time)
    assert nights[:4].tolist() == [0, 1, 1, 3]
    assert nights[5] == 1


def test_the_costs_of_a_request() -> None:
    """The points become prices, multiplied, and a swap is never a payment."""
    costs = trading_costs.read(SHAPE, 2)
    assert costs.spread == pytest.approx(0.0001)
    assert costs.slippage == pytest.approx(0.0001)
    assert costs.commission == pytest.approx(0.00007)
    with pytest.raises(ValueError, match="swapLong"):
        trading_costs.read(dict(SHAPE, swapLong=-0.5), 1)
    with pytest.raises(ValueError, match="multiplier"):
        trading_costs.read(SHAPE, -1)


def test_the_rule_of_the_averages() -> None:
    """It opens the side of the fast average, closes when they cross, and waits while they are equal or unknown."""
    fast = np.array([np.nan, 2, 2, 1, 1])
    slow = np.array([1.0, 1, 1, 2, 1])
    rule = rules.AveragesCross(fast, slow)
    decided = rule.decide(Situation(np.array([0, 1, 2, 3, 3, 3, 4]), np.array([0, 0, 1, 1, 0, -1, 0])))
    expected = [
        Action.WAIT,
        Action.OPEN_LONG,
        Action.WAIT,
        Action.CLOSE,
        Action.OPEN_SHORT,
        Action.WAIT,
        Action.WAIT,
    ]
    assert decided.tolist() == expected


def _walk(size: int, seed: int) -> Market:
    """Makes the market of a random walk without drift in the price, the bars continuous.

    Args:
        size: The bars.
        seed: The seed.

    Returns:
        The market. Each bar joins 20 moves, so its high and low are those of
        the walk.
    """
    generator = np.random.default_rng(seed)
    moves = generator.normal(0, 0.0003, (size, 20))
    path = np.exp(np.cumsum(moves.ravel()) - 0.0003**2 / 2 * np.arange(1, size * 20 + 1)).reshape(size, 20)
    closes = path[:, -1]
    opens = np.concatenate([[1.0], closes[:-1]])
    highs = np.maximum(opens, path.max(axis=1))
    lows = np.minimum(opens, path.min(axis=1))
    time = small_averages.START + small_averages.HOUR * np.arange(size, dtype=np.int64)
    return markets.create(time, np.stack([opens, highs, lows, closes], axis=1))


def test_random_prices_only_lose_the_costs() -> None:
    """On prices at random the random traders win nothing without costs, and lose the costs with them.

    The trades with costs are not those without them, since the orders move with
    the entry, so the averages of many walks are compared, not each one.
    """
    size = 6_000
    gross = []
    net = []
    charged = []
    costs = trading_costs.read(dict(SHAPE, spread=10), 1)
    for seed in range(12):
        market = _walk(size, seed)
        for one, found in ((trading_costs.read(SHAPE, 0), gross), (costs, net)):
            policy = rules.RandomEntries(seed)
            outcomes = run.simulate(market, one, ORDERS, [policy], 479, size, Progress())
            assert outcomes is not None
            found.append(outcomes[0].summary.result)
            if one is costs:
                charged.append(outcomes[0].summary.costs)
    before_costs = np.array(net) + np.array(charged)
    for results in (np.array(gross), before_costs):
        error = np.std(results, ddof=1) / np.sqrt(len(results))
        assert error < 0.5 * np.mean(charged)
        assert abs(np.mean(results)) < 3 * error
    assert np.mean(net) < 0


def _request() -> dict[str, Any]:
    """Returns the request of a simulation on the small dataset.

    Returns:
        The request.
    """
    average = small_averages.request_of(small_averages.WMA)
    slow = small_averages.request_of(small_averages.EMA)
    settings = {"stopLoss": 2, "stopProfit": 4, "multiplier": 1}
    return {"dataset": small_averages.NAME, "costs": SHAPE, "fast": average, "slow": slow, "settings": settings}


def test_a_run_leaves_its_files(tmp_path: Path) -> None:
    """The run writes its settings, its summary and the trades, none of them in the closed period."""
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    progress = RecordingProgress()
    folder = run.run(tmp_path, _request(), progress)
    assert folder.parent == tmp_path / "runs" / "trading"
    assert progress.ends == [SUCCEEDED]
    assert progress.work == progress.totals[-1]
    summary = json.loads((folder / "summary.json").read_text(encoding="utf-8"))
    assert list(summary) == ["training", "validation"]
    assert list(summary["training"]) == ["stay_out", "always_long", "always_short", "averages_cross", "random"]
    assert summary["training"]["stay_out"]["trades"] == 0
    dataset = prices.load(small_averages.NAME, paths.datasets(tmp_path, prices.KIND))
    closed = dataset.period("test").start
    for period in ("training", "validation"):
        for rule, found in summary[period].items():
            content = json.loads((folder / f"trades-{period}-{rule}.json").read_text(encoding="utf-8"))
            trades = content["trades"]
            if rule not in ("random", "stay_out"):
                assert len(trades) == found["trades"] > 0
                assert sum(trade["percent"] for trade in trades) == pytest.approx(found["result"], abs=1e-3)
            assert all(trade["exitTime"] < dataset.time[closed] for trade in trades)


def test_a_run_stops_when_asked(tmp_path: Path) -> None:
    """A run asked to stop ends stopped, without a summary."""
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    progress = RecordingProgress(stop_after=1)
    folder = run.run(tmp_path, _request(), progress)
    assert progress.ends == [STOPPED]
    assert not (folder / "summary.json").exists()


def test_a_run_launched_as_trx_does(tmp_path: Path) -> None:
    """The command of the launcher tells its folder, its bars, its progress and its end.

    The table of the results goes among the ordinary lines, those of the
    console of TRX.
    """
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    environment = dict(os.environ, PYTHONIOENCODING="utf-8", PYTHONUNBUFFERED="1")
    command = [sys.executable, "-m", "msfx.launcher", "--root", str(tmp_path), "simulate"]
    with subprocess.Popen(
        command,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        env=environment,
    ) as process:
        assert process.stdin is not None
        assert process.stdout is not None
        process.stdin.write(json.dumps(_request()) + "\n")
        process.stdin.flush()
        lines = process.stdout.read().splitlines()
        code = process.wait(timeout=120)
    assert code == 0
    told = [json.loads(line[len(progress.PREFIX) :]) for line in lines if line.startswith(progress.PREFIX)]
    assert Path(told[0]["run"]).is_dir()
    total = next(content["total"] for content in told if "total" in content)
    done = [content["done"] for content in told if "done" in content]
    assert done == sorted(done)
    assert done[-1] == total
    assert told[-1] == {"end": SUCCEEDED}
    assert any(line.startswith("averages_cross") for line in lines)
