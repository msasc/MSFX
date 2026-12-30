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
"""The commands of the search for the direction of the price.

``planted`` checks the method on prices made for it, and comes first; ``real``
answers the question, once, with the rules fixed in docs/direction-search.md::

    uv run python -m msfx.experiments.direction.run planted --quotes <folder> --root <root>
    uv run python -m msfx.experiments.direction.run real --quotes <folder> --root <root>

Each one leaves a folder in the runs of ``direction``, with its log and its
results as JSON.

Author: Miquel Sas
"""

import argparse
from dataclasses import asdict
from pathlib import Path
from typing import Any

import numpy as np
import torch

from msfx.common import paths
from msfx.common.runs import Report, create_run, write_json
from msfx.experiments.direction.judge import Measured
from msfx.experiments.direction.planted import plant
from msfx.experiments.direction.quotes import Quotes, read
from msfx.experiments.direction.stage import (
    HORIZON,
    INFORMATION,
    LINEAR_CONTROLS,
    NETWORK_CONTROLS,
    Trial,
    attempt,
)

NAME = "direction"
"""The name of the experiment, that of the folder of its runs."""
CONTROLS = {"linear": LINEAR_CONTROLS, "network": NETWORK_CONTROLS}
"""The models and their controls."""
PLANTED = (0.52, 0.53)
"""The directions planted, as the share of the changes they tell."""
REACHES = (4, 14)
"""The bars over which the moves planted reach the other currencies."""


def describe(measured: Measured) -> str:
    """Describes the measures of a forecast.

    Args:
        measured: The measures.

    Returns:
        The gain, its interval and the direction, as percentages.
    """
    low, high = measured.interval
    return f"gain {measured.gain:+.2%} ({low:+.2%} to {high:+.2%}), direction {measured.direction:.1%}"


def planted(quotes: Quotes, draws: dict[str, int], device: torch.device, report: Report) -> dict[str, Any]:
    """Counts how often the rules accept prices made with and without a direction.

    Args:
        quotes: The real quotes, from which the others are made.
        draws: The prices made of each kind, by model.
        device: The device of the network.
        report: The report.

    Returns:
        The results, by model and kind of prices.
    """
    results: dict[str, Any] = {}
    kinds = [(0.5, REACHES[0]), *[(direction, reach) for direction in PLANTED for reach in REACHES]]
    for model, count in draws.items():
        for direction, reach in kinds:
            name = (
                f"{model}, {direction:.0%} planted over {reach} bars"
                if direction > 0.5
                else f"{model}, nothing planted"
            )
            accepted, gains, failed = 0, [], {}
            for seed in range(count):
                made = plant(quotes, direction, reach, HORIZON, np.random.default_rng(seed))
                trial = attempt(made.quotes, model, HORIZON, CONTROLS[model], device)
                accepted += trial.accepted
                gains.append(trial.real.gain)
                for rule, met in trial.rules.items():
                    failed[rule] = failed.get(rule, 0) + (not met)
            report.line(f"{name}: accepted {accepted} of {count}, mean gain {np.mean(gains):+.2%}")
            for rule, times in failed.items():
                report.line(f"  rule {rule}: not met {times} times")
            results[name] = {"accepted": accepted, "count": count, "gains": gains, "failed": failed}
    return results


def tell(name: str, trial: Trial, report: Report) -> None:
    """Writes a trial to the report.

    Args:
        name: The name of the trial.
        trial: The trial.
        report: The report.
    """
    report.line(name)
    report.line(f"  with the other currencies: {describe(trial.real)}")
    report.line(f"  only the currency itself:  {describe(trial.own)}")
    if trial.rules:
        gains = [control.gain for control in trial.controls]
        report.line(f"  controls: gains from {min(gains):+.2%} to {max(gains):+.2%}")
        report.line("  by test: " + ", ".join(f"{key} {gain:+.2%}" for key, gain in trial.real.windows.items()))
        report.line("  by currency: " + ", ".join(f"{key} {gain:+.2%}" for key, gain in trial.real.currencies.items()))
        low, high = trial.real.day_interval
        report.line(f"  without the end of the day: gain {trial.real.day:+.2%} ({low:+.2%} to {high:+.2%})")
        for rule, met in trial.rules.items():
            report.line(f"  rule {rule}: {'met' if met else 'NOT met'}")
        report.line(f"  {'ACCEPTED' if trial.accepted else 'DISCARDED'}")


def real(quotes: Quotes, device: torch.device, report: Report) -> dict[str, Any]:
    """Answers the question with the real prices.

    Args:
        quotes: The quotes.
        device: The device of the network.
        report: The report.

    Returns:
        The trials, by model and horizon.
    """
    results = {}
    for model, controls in CONTROLS.items():
        trial = attempt(quotes, model, HORIZON, controls, device)
        name = f"{model}, {HORIZON} bars"
        tell(name, trial, report)
        results[name] = asdict(trial)
        for horizon in INFORMATION:
            trial = attempt(quotes, model, horizon, 0, device)
            name = f"{model}, {horizon} bars (information, it does not decide)"
            tell(name, trial, report)
            results[name] = asdict(trial)
    return results


def main() -> None:
    """Runs a command."""
    parser = argparse.ArgumentParser(description="The search for the direction of the price")
    parser.add_argument("command", choices=("planted", "real"))
    parser.add_argument("--quotes", type=Path, required=True, help="the folder of the files of Dukascopy")
    parser.add_argument("--linear-draws", type=int, default=40, help="planted: the prices made for the linear model")
    parser.add_argument("--network-draws", type=int, default=6, help="planted: the prices made for the network")
    paths.add_root_argument(parser)
    arguments = parser.parse_args()
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    quotes = read(arguments.quotes)
    folder = create_run(paths.runs(arguments.root, NAME), arguments.command)
    report = Report(folder)
    report.line(f"{len(quotes.time)} bars, {quotes.time[0]} to {quotes.time[-1]}")
    if arguments.command == "planted":
        draws = {"linear": arguments.linear_draws, "network": arguments.network_draws}
        results = planted(quotes, {name: count for name, count in draws.items() if count > 0}, device, report)
    else:
        results = real(quotes, device, report)
    write_json(folder / "results.json", results)


if __name__ == "__main__":
    main()
