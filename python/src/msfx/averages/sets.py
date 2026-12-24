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
"""The positions of the scheme of the averages.

A position t takes the closes of the context up to t and the time of the bar
t, all known at t, and its target is the average of the bars t + 1 to t +
horizon. Without PyTorch, so that a validation of the settings starts
quickly; the batches are cut in ``msfx.averages.batches``.

Author: Miquel Sas
"""

import numpy as np

from msfx.data import prices

LEAST_CONTEXT = 25
"""The least bars of a context, for the volatility to mean something."""
BLOCK = 500
"""The least positions of a block of the measures."""
LEAST_BLOCKS = 20
"""The least blocks of the validation period to judge a correction of the line:
with a few, the interval of its skill says nothing."""


def least_context(window: int) -> int:
    """Returns the least bars back of a model.

    Args:
        window: The weights of the average.

    Returns:
        The bars that the average and the volatility need.
    """
    bars = max(window, LEAST_CONTEXT)
    return bars


def block_count(positions: int, horizon: int) -> int:
    """Returns the blocks in which some positions are measured.

    Args:
        positions: The positions.
        horizon: The bars of the horizon.

    Returns:
        The blocks, each long enough to be almost independent of the others: at
        least four horizons.
    """
    length = max(BLOCK, 4 * horizon)
    count = max(1, positions // length)
    return count


def positions(dataset: prices.Dataset, period: str, context: int, horizon: int) -> np.ndarray:
    """Returns the valid positions of a period.

    A position t is valid when it has the bars of its context, those before
    the period included, and its target is within the period.

    Args:
        dataset: The dataset.
        period: The name of the period.
        context: The bars of the context.
        horizon: The bars of the horizon.

    Returns:
        The positions, ascending, int64.
    """
    cut_period = dataset.period(period)
    first = max(cut_period.start, context - 1)
    last = cut_period.end - 1 - horizon
    if last < first:
        return np.empty(0, dtype=np.int64)
    valid = np.arange(first, last + 1, dtype=np.int64)
    return valid
