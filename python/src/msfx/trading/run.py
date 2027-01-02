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
"""A run of the simple rules over the history of a dataset, launched from TRX.

It leaves a folder in ``runs/trading`` with the settings, the summary, and the
trades of each rule and period in the files that TRX draws on the chart. The
closed period, the last share of the dataset, is never touched.

Author: Miquel Sas
"""

from collections import defaultdict
from dataclasses import dataclass
from pathlib import Path
from typing import Any

import numpy as np

from msfx.averages import average as averages
from msfx.common import paths
from msfx.common.progress import STOPPED, SUCCEEDED, Progress
from msfx.common.runs import Report, create_run, write_json
from msfx.data import prices
from msfx.trading import costs as trading_costs
from msfx.trading import market as markets
from msfx.trading import results, rules
from msfx.trading.costs import Costs
from msfx.trading.market import Market
from msfx.trading.policy import Policy, Situation
from msfx.trading.position import Trade
from msfx.trading.simulator import Orders, Simulator

NAME = "trading"
"""The folder of the runs."""
PERIODS = ("training", "validation")
"""The periods simulated: the test stays closed."""
SEED = 0
"""The seed of the random traders."""
TOLD = 1000
"""The bars between two notices of the progress."""


@dataclass(frozen=True)
class Outcome:
    """What the traders of a rule did in a period.

    Attributes:
        rule: The name of the rule.
        summary: The summary, the average if there are several traders.
        totals: The result of each trader, in percentage.
        trades: The trades of the first trader.
    """

    rule: str
    summary: results.Summary
    totals: list[float]
    trades: list[Trade]


def simulate(
    market: Market,
    costs: Costs,
    orders: Orders,
    policies: list[Policy],
    first: int,
    end: int,
    progress: Progress,
    done: int = 0,
) -> list[Outcome] | None:
    """Simulates several rules at once over the same bars.

    Args:
        market: The market.
        costs: The costs.
        orders: The distances of the orders.
        policies: The rules.
        first: The bar of the first decision.
        end: The index after the last bar.
        progress: Where the progress is told and the stop asked.
        done: The bars done before, for the progress.

    Returns:
        The outcome of each rule, or None if asked to stop.
    """
    steps = end - first - 1
    slices = []
    episodes = 0
    for policy in policies:
        slices.append(slice(episodes, episodes + policy.episodes))
        episodes += policy.episodes
    simulator = Simulator(market, costs, orders, np.full(episodes, first), steps)
    total = np.zeros(episodes)
    highest = np.zeros(episodes)
    fall = np.zeros(episodes)
    actions = np.zeros(episodes, dtype=np.int64)
    for step in range(steps):
        if step % TOLD == 0:
            if progress.stop_requested():
                return None
            progress.done(done + step)
        situation = simulator.situation()
        for policy, part in zip(policies, slices, strict=True):
            own = Situation(situation.index[part], situation.side[part])
            actions[part] = policy.decide(own)
        rewards = simulator.step(actions)
        total += rewards
        highest = np.maximum(highest, total)
        fall = np.maximum(fall, highest - total)
    total += simulator.finish()
    fall = np.maximum(fall, highest - total)

    by_episode: dict[int, list[Trade]] = defaultdict(list)
    for episode, trade in simulator.trades:
        by_episode[episode].append(trade)
    outcomes = []
    for policy, part in zip(policies, slices, strict=True):
        numbers = range(part.start, part.stop)
        summaries = [
            results.summarize(by_episode[number], float(fall[number]), steps, costs.point) for number in numbers
        ]
        summary = results.average(summaries)
        totals = [one.result for one in summaries]
        outcomes.append(Outcome(policy.name, summary, totals, by_episode[part.start]))
    return outcomes


def table(outcomes: list[Outcome]) -> list[str]:
    """Writes the outcomes as a table of plain text.

    Args:
        outcomes: The outcomes of a period.

    Returns:
        The lines.
    """
    lines = [
        f"{'rule':<16}{'trades':>8}{'won %':>8}{'result %':>10}{'costs %':>9}{'fall %':>9}"
        f"{'bars':>7}{'busy %':>8}{'loss':>7}{'profit':>8}{'closed':>8}{'open':>6}"
    ]
    for outcome in outcomes:
        one = outcome.summary
        lines.append(
            f"{outcome.rule:<16}{one.trades:>8.0f}{one.won:>8.1f}{one.result:>10.1f}{one.costs:>9.1f}{one.fall:>9.1f}"
            f"{one.bars:>7.0f}{one.busy:>8.1f}{one.stop_loss:>7.0f}{one.stop_profit:>8.0f}{one.closed:>8.0f}"
            f"{one.open:>6.0f}"
        )
    return lines


def run(root: Path, request: dict[str, Any], progress: Progress) -> Path:
    """Runs the rules over the training and the validation periods.

    Args:
        root: The root of the training data.
        request: The dataset, the ``costs`` of its instrument in points with
            the ``point``, the ``fast`` and ``slow`` averages with their
            weights, and the ``settings``: ``stopLoss`` and ``stopProfit`` in
            units, and the ``multiplier`` of the costs.
        progress: Where the progress is told and the stop asked.

    Returns:
        The folder of the run.

    Raises:
        ValueError: If the prices of the dataset have problems, or a value of
            the request is not valid.
    """
    settings = request["settings"]
    costs = trading_costs.read(request["costs"], float(settings["multiplier"]))
    orders = Orders(float(settings["stopLoss"]), float(settings["stopProfit"]))
    fast = averages.read(request["fast"])
    slow = averages.read(request["slow"])
    dataset = prices.load(request["dataset"], paths.datasets(root, prices.KIND))
    problems = prices.check(dataset)
    if problems:
        raise ValueError(f"{dataset.name}: {'; '.join(problems)}")

    folder = create_run(paths.runs(root, NAME), f"rules-{dataset.name}")
    progress.run(folder)
    report = Report(folder)
    series = dataset.manifest["series"]
    write_json(folder / "settings.json", dict(request, series=series, seed=SEED))
    report.line(f"run {folder}")
    report.line(f"dataset {dataset.name}, {dataset.size:,} bars")
    given = request["costs"]
    report.line(
        f"costs in points: spread {given['spread']}, slippage {given['slippage']}, commission of an "
        f"execution {given['commission']}, swap of a night {given['swapLong']} long and {given['swapShort']} short, "
        f"all multiplied by {settings['multiplier']}"
    )
    report.line(f"orders: stop loss at {orders.stop_loss:g} units, stop profit at {orders.stop_profit:g}")

    market = markets.create(dataset.time, dataset.bars)
    closes = market.bars[:, 3]
    fast_curve = fast.curve(closes)
    slow_curve = slow.curve(closes)
    known = np.isfinite(market.unit) & np.isfinite(fast_curve) & np.isfinite(slow_curve)
    warm = int(np.argmax(known))
    if not known[warm]:
        raise ValueError(f"{dataset.name}: too few bars for the averages and the unit")

    spans = []
    for name in PERIODS:
        period = dataset.period(name)
        first = max(period.start, warm)
        if period.end - first < 2:
            raise ValueError(f"{dataset.name}: too few bars in the {name} period")
        spans.append((name, first, period.end))
    progress.total(sum(end - first for _, first, end in spans))

    summary: dict[str, Any] = {}
    done = 0
    for name, first, end in spans:
        progress.message(f"Simulating the {name} period")
        policies: list[Policy] = [
            rules.StayOut(),
            rules.AlwaysLong(),
            rules.AlwaysShort(),
            rules.AveragesCross(fast_curve, slow_curve),
            rules.RandomEntries(SEED),
        ]
        outcomes = simulate(market, costs, orders, policies, first, end, progress, done)
        if outcomes is None:
            report.line(f"stopped when asked, in the {name} period")
            progress.end(STOPPED)
            return folder
        done += end - first
        progress.done(done)
        _write_period(folder, report, name, dataset, first, end, outcomes)
        summary[name] = {outcome.rule: outcome.summary.describe() for outcome in outcomes}
    write_json(folder / "summary.json", summary)
    progress.end(SUCCEEDED)
    return folder


def _write_period(
    folder: Path, report: Report, name: str, dataset: prices.Dataset, first: int, end: int, outcomes: list[Outcome]
) -> None:
    """Reports a period and writes the trades of each rule.

    Args:
        folder: The folder of the run.
        report: The report.
        name: The name of the period.
        dataset: The dataset.
        first: The bar of the first decision.
        end: The index after the last bar.
        outcomes: The outcomes.
    """
    from_day = markets.trading_day(int(dataset.time[first]))
    to_day = markets.trading_day(int(dataset.time[end - 1]))
    report.line("")
    report.line(f"{name}, {from_day} to {to_day}, {end - first:,} bars")
    for line in table(outcomes):
        report.line(line)
    for outcome in outcomes:
        if len(outcome.totals) > 1:
            totals = np.array(outcome.totals)
            low, high = np.percentile(totals, [5, 95])
            won = int(np.sum(totals > 0))
            report.line(
                f"{outcome.rule}: the average of {len(totals)} traders; 9 of 10 end between {low:.1f} % and "
                f"{high:.1f} %, and {won} of them win"
            )
        content = {
            "rule": outcome.rule,
            "period": name,
            "series": dataset.manifest["series"],
            "trades": [trade.describe() for trade in outcome.trades],
        }
        write_json(folder / f"trades-{name}-{outcome.rule}.json", content)
