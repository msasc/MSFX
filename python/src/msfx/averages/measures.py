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
"""The measures of the forecast of an average.

The line is compared with two references: the average held at its value at t,
and **the price held**, the closes to come at the last one. An average that
looks only back is known in part after t, so beating the average held says
little; beating the price held is real foresight. Their errors are measured
in units of the volatility at t, so a calm year counts as much as a volatile
one. The range is measured by the share of the bars it holds and by its
pinball loss, the error of a quantile, as a share of the price, against two
others: a range of fixed width, in percentage of the price, and the one that
only follows the volatility.

Consecutive positions share almost all their bars, so the uncertainty of a
measure is estimated on blocks of positions, drawn again at random.

Author: Miquel Sas
"""

from dataclasses import dataclass

import numpy as np
import torch

from msfx.averages.batches import Cutter
from msfx.averages.model import LEVELS, AverageForecaster
from msfx.averages.sets import block_count

DRAWS = 400
"""The times the blocks are drawn to estimate an interval."""
INTERVAL = (0.05, 0.95)
"""The quantiles of the ends of an interval, of 90 %."""


def pinball(errors: torch.Tensor, low: torch.Tensor, high: torch.Tensor) -> torch.Tensor:
    """Returns the pinball loss of a range, the sum of those of its ends.

    Args:
        errors: What is to be in the range.
        low: The low end.
        high: The high end.

    Returns:
        The loss of each value: the least on average when each end is its
        quantile.
    """
    below = errors - low
    above = errors - high
    low_loss = torch.maximum(LEVELS[0] * below, (LEVELS[0] - 1) * below)
    high_loss = torch.maximum(LEVELS[1] * above, (LEVELS[1] - 1) * above)
    loss = low_loss + high_loss
    return loss


@dataclass(frozen=True)
class Measured:
    """The means of a period, by block and bar ahead, (blocks, horizon) each.

    Attributes:
        sizes: The positions of each block, (blocks).
        held: The squared error of the average held, in units of the volatility.
        price: The squared error of the price held.
        line: The squared error of the line.
        inside: The share of the bars in the range.
        range: The pinball loss of the range.
        fixed: The pinball loss of the range of fixed width.
        volatility: The pinball loss of the range that only follows the
            volatility.
    """

    sizes: np.ndarray
    held: np.ndarray
    price: np.ndarray
    line: np.ndarray
    inside: np.ndarray
    range: np.ndarray
    fixed: np.ndarray
    volatility: np.ndarray

    def mean(self, name: str) -> np.ndarray:
        """Returns the mean of a measure over the positions, by bar ahead.

        Args:
            name: The name of the measure.

        Returns:
            The means, (horizon).
        """
        values = np.average(getattr(self, name), axis=0, weights=self.sizes)
        return values

    def gain(self, name: str, reference: str) -> np.ndarray:
        """Returns one less a measure divided by a reference, by bar ahead.

        Args:
            name: The name of the measure, an error or a loss.
            reference: The name of the reference.

        Returns:
            Zero as good as the reference, one perfect, (horizon).
        """
        values = 1 - self.mean(name) / self.mean(reference)
        return values

    def interval(self, name: str, reference: str) -> tuple[float, float]:
        """Estimates the interval of a gain, its mean over the bars ahead.

        Args:
            name: The name of the measure, an error or a loss.
            reference: The name of the reference.

        Returns:
            The ends of the interval of 90 %.
        """
        generator = np.random.default_rng(0)
        count = len(self.sizes)
        drawn = generator.integers(count, size=(DRAWS, count))
        sizes = self.sizes[drawn][:, :, None]
        values = np.sum(getattr(self, name)[drawn] * sizes, axis=1)
        references = np.sum(getattr(self, reference)[drawn] * sizes, axis=1)
        gains = np.mean(1 - values / references, axis=1)
        low, high = np.quantile(gains, INTERVAL)
        return float(low), float(high)


def measure(model: AverageForecaster, cutter: Cutter, positions: np.ndarray, fixed: torch.Tensor) -> Measured:
    """Measures a model on some positions.

    Args:
        model: The model.
        cutter: The series.
        positions: The positions, ascending.
        fixed: The ends of the range of fixed width, as shares of the price at
            t, (2, horizon).

    Returns:
        The measures.
    """
    model.eval()
    count = block_count(len(positions), model.horizon)
    blocks = np.array_split(positions, count)
    rows: dict[str, list[torch.Tensor]] = {}
    with torch.no_grad():
        for block in blocks:
            batch = cutter.cut(block)
            price = batch.closes[:, -1:]
            line, unit, features = model.line(batch.closes, batch.time)
            errors = ((batch.target - line) / price).float()
            share = (unit / price).float()
            low = model.quantiles[0] * share
            high = model.quantiles[1] * share
            factors = model.factors(features)
            means = {
                "held": ((batch.target - batch.curve[:, None]) / unit).float() ** 2,
                "price": ((batch.target - batch.closes @ model.known) / unit).float() ** 2,
                "line": ((batch.target - line) / unit).float() ** 2,
                "inside": ((errors >= low * factors) & (errors <= high * factors)).float(),
                "range": pinball(errors, low * factors, high * factors),
                "fixed": pinball(errors, fixed[0], fixed[1]),
                "volatility": pinball(errors, low, high),
            }
            for name, values in means.items():
                rows.setdefault(name, []).append(torch.mean(values.double(), dim=0))
    arrays = {name: torch.stack(values).cpu().numpy() for name, values in rows.items()}
    sizes = np.array([len(block) for block in blocks], dtype=np.float64)
    measured = Measured(sizes=sizes, **arrays)
    return measured
