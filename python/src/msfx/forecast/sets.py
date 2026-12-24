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
"""The sets of the forecast scheme, cut from a dataset of a curve.

A set is a position t: its context, the curve of the bars up to t as known
at t, and its target, the final curve from its first provisional bar to the
horizon. At t the curve is final up to t - tail; the later values of the
context are taken from the provisional file, so no input depends on a bar
after t. A curve without provisional bars, like the moving average, is final
up to t, and its target starts at t + 1.

Run with ``uv run python -m msfx.forecast.sets --root <root>`` from the
``python`` folder, the root being the one of the training data:
it loads the dataset of the scenario, checks it and prints a summary with the
valid positions of each period.

Author: Miquel Sas
"""

import argparse
import sys
from dataclasses import dataclass

import numpy as np

from msfx.common import paths
from msfx.data import curves, prices
from msfx.forecast import config


@dataclass(frozen=True)
class Sets:
    """A batch of sets cut from a dataset, one row per position.

    Attributes:
        t: The positions, int64 (b).
        time: The start of the bar of each position, UTC milliseconds (b).
        curve_known: The curve of the context as known at t, float64
            (b, context).
        target: The final curve from t - tail + 1 to t + horizon, float64
            (b, tail + horizon).
    """

    t: np.ndarray
    time: np.ndarray
    curve_known: np.ndarray
    target: np.ndarray


def positions(
    dataset: curves.Dataset, period: str, context: int = config.CONTEXT, horizon: int = config.HORIZON
) -> np.ndarray:
    """Returns the valid positions of a period.

    A position t is valid when its context has complete values, its first bar
    having a curve with its whole window, and its target is final within the
    period: the final curve of the last bar of the target, t + horizon, needs
    the tail of bars after it, which must still be in the period.

    Args:
        dataset: The dataset.
        period: The name of the period.
        context: The bars of the context.
        horizon: The bars of the horizon.

    Returns:
        The positions, ascending, int64.
    """
    cut_period = dataset.period(period)
    first = max(cut_period.start, context - 1 + dataset.curve_from)
    last = cut_period.end - 1 - horizon - dataset.curve_tail
    if last < first:
        return np.empty(0, dtype=np.int64)
    valid = np.arange(first, last + 1, dtype=np.int64)
    return valid


def cut(
    dataset: curves.Dataset, ts: int | np.ndarray, context: int = config.CONTEXT, horizon: int = config.HORIZON
) -> Sets:
    """Cuts the sets of some positions.

    The context is the curve of the bars t - context + 1 to t as known at t:
    the final values up to t - tail, the provisional file after. The target
    is the final curve from t - tail + 1 to t + horizon.

    Args:
        dataset: The dataset.
        ts: A position or an array of positions.
        context: The bars of the context, at least the tail of the curve.
        horizon: The bars of the horizon.

    Returns:
        The sets, one row per position.

    Raises:
        ValueError: If the context is shorter than the tail of the curve, or a
            position lacks bars for its context or its target.
    """
    positions_array = np.atleast_1d(np.asarray(ts, dtype=np.int64))
    tail = dataset.curve_tail
    if context < tail:
        raise ValueError(f"the context, {context} bars, is shorter than the tail of the curve, {tail}")
    lowest = int(positions_array.min())
    highest = int(positions_array.max())
    if lowest < context - 1 or highest + horizon >= dataset.size:
        raise ValueError(
            f"positions {lowest} to {highest} lack bars for a context of {context} and a horizon of {horizon}"
        )

    context_offsets = np.arange(-(context - 1), 1)
    context_index = positions_array[:, None] + context_offsets[None, :]
    curve_known = dataset.curve[context_index]
    if tail > 0:
        curve_known[:, context - tail :] = dataset.prov_curve[positions_array]

    target_offsets = np.arange(-(tail - 1), horizon + 1)
    target_index = positions_array[:, None] + target_offsets[None, :]
    target = dataset.curve[target_index]
    times = dataset.time[positions_array]
    sets = Sets(t=positions_array, time=times, curve_known=curve_known, target=target)
    return sets


def summary(dataset: curves.Dataset, context: int = config.CONTEXT, horizon: int = config.HORIZON) -> list[str]:
    """Describes a dataset: its series, its periods and their positions.

    Args:
        dataset: The dataset.
        context: The bars of the context.
        horizon: The bars of the horizon.

    Returns:
        The lines of the description.
    """
    series = dataset.manifest["series"]
    first = series["firstBar"]
    last = series["lastBar"]
    indicator = dataset.manifest["indicator"]
    lines = [f"{dataset.name}: {dataset.size:,} bars, {first} to {last}"]
    lines.append(f"curve {indicator['kind']} {dataset.width}, {dataset.curve_tail} provisional bars")
    lines.append(f"context {context}, horizon {horizon}, target {dataset.curve_tail + horizon} bars of the curve")
    for name in prices.PERIODS:
        period = dataset.period(name)
        valid = positions(dataset, name, context, horizon)
        lines.append(f"{name:<11} {period.start:>7,} - {period.end:>7,}  positions {len(valid):>7,}")
    if dataset.curve_tail > 0:
        gap = curves.provisional_gap(dataset)
        lines.append(f"oldest provisional curve against the final: at most {gap:.3f} bars of change")
    return lines


def main() -> None:
    """Loads the dataset of the scenario, prints its summary and checks it."""
    parser = argparse.ArgumentParser(prog="msfx.forecast.sets", description="Summarizes the dataset of the scenario.")
    paths.add_root_argument(parser)
    arguments = parser.parse_args()
    folder = paths.datasets(arguments.root, curves.KIND)
    dataset = curves.load(config.DATASET, folder)
    for line in summary(dataset):
        print(line)
    problems = curves.check(dataset)
    if not problems:
        print("checks: OK")
        return
    for problem in problems:
        print(f"problem: {problem}")
    sys.exit(1)


if __name__ == "__main__":
    main()
