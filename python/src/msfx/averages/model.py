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
"""The forecast of an average that looks only back, with its range.

The average at t + h is the sum of the closes of its window by their weights,
and at t the closes up to t are known. The model gives, as prices:

- **The line**: the closes known by their weights, and the closes to come held
  at the last one. It is arithmetic, nothing is learned.
- **A correction of the line**, only if trained and kept: a small network
  forecasts the path of the price after t, and the weights of the average turn
  it into a correction of the line.
- **The range**: the low and the high ends where the average is expected eight
  times out of ten. Its width at each bar ahead is a quantile of the errors of
  the line on the training period, in units of the volatility at t, times a
  factor a small network gives from the recent volatility, the hour and the
  day of the week.

Everything is inside the model, so the exported one takes the closes and the
time of the bar and returns prices. The prices are computed in float64: the
changes of a bar are small against the price. The networks work in units of
the volatility, in float32.

Author: Miquel Sas
"""

import math

import numpy as np
import torch
from torch import nn

SPAN = 200
"""The bars back at which a change counts a third as much as the last one in
the volatility."""
RECENT = (6, 24, 120, 480, 1920)
"""The bars over which the recent size of the changes is measured, against the
volatility, those that fit in the context: what the range learns from."""
LEVELS = (0.1, 0.9)
"""The quantiles of the low and the high ends of the range."""
KNOTS = 8
"""The most bars ahead at which the network gives the factor of the range, the
bars between them interpolated."""
HIDDEN = 64
"""The width of the hidden layer of each network."""
WIDEST = 2.0
"""The largest logarithm of the factor of the range, up or down."""
SMALLEST = 1e-9
"""The least volatility, so a series without changes divides by no zero."""
HOUR = 3_600_000
"""One hour, in milliseconds."""
DAY = 24 * HOUR
"""One day, in milliseconds."""
EPOCH_WEEKDAY = 3
"""The day of the week of 1970-01-01, a Thursday, Monday being zero."""


def volatility_weights(history: int) -> np.ndarray:
    """Returns the weights of the changes of the close in the volatility.

    Args:
        history: The changes.

    Returns:
        The weights, oldest first, their sum one.
    """
    ages = np.arange(history - 1, -1, -1)
    decays = np.exp(-ages / SPAN)
    weights = decays / np.sum(decays)
    return weights


def buckets(limit: int) -> list[int]:
    """Splits some bars in buckets that double, the nearest to t the shortest.

    Args:
        limit: The bars.

    Returns:
        The edges, from zero to the bars: 0, 1, 2, 4, 8...
    """
    edges = [0]
    edge = 1
    while edge < limit:
        edges.append(edge)
        edge *= 2
    edges.append(limit)
    return edges


def known_weights(weights: np.ndarray, context: int, horizon: int) -> np.ndarray:
    """Returns the weights of the closes of the context in the line.

    Args:
        weights: The weights of the average, the bar itself first.
        context: The bars of the context.
        horizon: The bars of the horizon.

    Returns:
        The weight of each close of the context, oldest first, in each bar
        ahead, (context, horizon): those of the average for the closes its
        window still holds, and for the last close also those of the bars to
        come, where it is held.
    """
    window = len(weights)
    known = np.zeros((context, horizon))
    for step in range(1, horizon + 1):
        ahead = min(step, window)
        kept = weights[ahead:]
        if len(kept) > 0:
            known[context - len(kept) :, step - 1] = kept[::-1]
        known[context - 1, step - 1] += np.sum(weights[:ahead])
    return known


def coming_weights(weights: np.ndarray, horizon: int) -> np.ndarray:
    """Returns the weights of the closes to come in the line.

    Args:
        weights: The weights of the average, the bar itself first.
        horizon: The bars of the horizon.

    Returns:
        The weight of the close of each bar ahead in the average of each bar
        ahead, (horizon, horizon).
    """
    coming = np.zeros((horizon, horizon))
    for step in range(horizon):
        for bar in range(step + 1):
            age = step - bar
            if age < len(weights):
                coming[bar, step] = weights[age]
    return coming


def interpolation(horizon: int) -> np.ndarray:
    """Returns the weights that interpolate the knots of the range.

    Args:
        horizon: The bars of the horizon.

    Returns:
        The weight of each knot at each bar ahead, (knots, horizon).
    """
    count = min(KNOTS, horizon)
    steps = np.arange(1, horizon + 1)
    knots = np.linspace(1, horizon, count)
    matrix = np.stack([np.interp(steps, knots, row) for row in np.eye(count)])
    return matrix


class Correction(nn.Module):
    """Forecasts the path of the price after t and turns it into a correction of the line."""

    def __init__(self, weights: np.ndarray, history: int, horizon: int, features: int) -> None:
        """Creates the network, without any correction until it is trained.

        Args:
            weights: The weights of the average, the bar itself first.
            history: The changes of the close it looks back at.
            horizon: The bars of the horizon.
            features: The features of the volatility and the time.
        """
        super().__init__()
        self.history = history
        self.back = buckets(history)
        ahead = buckets(horizon)
        path = np.zeros((len(ahead) - 1, horizon))
        for index, (start, end) in enumerate(zip(ahead, ahead[1:], strict=False)):
            path[index, start:end] = np.arange(1, end - start + 1) / (end - start)
            path[index, end:] = 1
        operator = path @ coming_weights(weights, horizon)
        self.register_buffer("operator", torch.tensor(operator, dtype=torch.float32))
        self.network = nn.Sequential(
            nn.Linear(features + len(self.back) - 1, HIDDEN), nn.GELU(), nn.Dropout(0.3), nn.Linear(HIDDEN, len(path))
        )
        nn.init.zeros_(self.network[-1].weight)
        nn.init.zeros_(self.network[-1].bias)

    def forward(self, changes: torch.Tensor, features: torch.Tensor) -> torch.Tensor:
        """Forecasts the correction.

        Args:
            changes: The changes of the log of the close, oldest first, in units
                of the volatility, (b, history).
            features: The features of the volatility and the time.

        Returns:
            The correction of each bar ahead, in units of the volatility.
        """
        moves = []
        for start, end in zip(self.back, self.back[1:], strict=False):
            part = changes[:, self.history - end : self.history - start]
            moves.append(torch.sum(part, dim=1) / math.sqrt(end - start))
        inputs = torch.cat([torch.stack(moves, dim=1), features], dim=1)
        correction = self.network(inputs) @ self.operator
        return correction


class AverageForecaster(nn.Module):
    """Forecasts an average after t, with its range, from the closes known at t.

    Attributes:
        context: The bars of the context.
        history: The changes of the close in the context, one less.
        horizon: The bars of the horizon.
        recent: The bars over which the recent size of the changes is measured.
        correction: The correction of the line, or None.
    """

    def __init__(self, weights: np.ndarray, context: int, horizon: int, correct: bool) -> None:
        """Creates the model: the line is ready, the range needs its quantiles.

        Args:
            weights: The weights of the average, the bar itself first.
            context: The bars of the context, at least those
                ``msfx.averages.sets.least_context`` gives.
            horizon: The bars of the horizon.
            correct: Whether it has a correction of the line, to be trained.
        """
        super().__init__()
        self.context = context
        self.history = context - 1
        self.horizon = horizon
        self.recent = tuple(bars for bars in RECENT if bars <= self.history)
        known = known_weights(weights, self.context, horizon)
        self.register_buffer("known", torch.tensor(known, dtype=torch.float64))
        self.register_buffer("decays", torch.tensor(volatility_weights(self.history), dtype=torch.float64))
        self.register_buffer("quantiles", torch.zeros(len(LEVELS), horizon, dtype=torch.float32))
        self.register_buffer("knots", torch.tensor(interpolation(horizon), dtype=torch.float32))
        features = len(self.recent) + 6
        self.correction = Correction(weights, self.history, horizon, features) if correct else None
        self.widths = nn.Sequential(
            nn.Linear(features, HIDDEN), nn.GELU(), nn.Dropout(0.2), nn.Linear(HIDDEN, self.knots.shape[0])
        )
        nn.init.zeros_(self.widths[-1].weight)
        nn.init.zeros_(self.widths[-1].bias)

    def _look(self, closes: torch.Tensor, time: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        """Measures the volatility at t and what the networks learn from.

        Args:
            closes: The closes of the context, (b, context).
            time: The start of the bar t, UTC milliseconds, (b).

        Returns:
            The volatility, the deviation of the change of a bar, float64 (b, 1);
            the changes in units of it, (b, history); and the features: the
            recent size of the changes, the hour and the day of the week.
        """
        logs = torch.log(closes)
        changes = logs[:, 1:] - logs[:, :-1]
        variance = torch.sum(changes * changes * self.decays, dim=1, keepdim=True)
        volatility = torch.sqrt(variance) + SMALLEST
        units = (changes / volatility).float()
        sizes = torch.abs(units)
        features = []
        for bars in self.recent:
            size = torch.mean(sizes[:, self.history - bars :], dim=1)
            features.append(torch.log(size + 0.01))
        moment = time.double()
        days = moment / DAY
        hour = ((days - torch.floor(days)) * 2 * math.pi).float()
        weeks = (torch.floor(days) + EPOCH_WEEKDAY) / 7
        weekday = ((weeks - torch.floor(weeks)) * 2 * math.pi).float()
        features.extend([torch.sin(hour), torch.cos(hour), torch.sin(2 * hour), torch.cos(2 * hour)])
        features.extend([torch.sin(weekday), torch.cos(weekday)])
        return volatility, units, torch.stack(features, dim=1)

    def line(self, closes: torch.Tensor, time: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        """Forecasts the line.

        Args:
            closes: The closes of the context, (b, context).
            time: The start of the bar t, UTC milliseconds, (b).

        Returns:
            The line as prices, float64 (b, horizon); the unit of the errors,
            the volatility as a price, (b, 1); and the features of the range.
        """
        volatility, changes, features = self._look(closes, time)
        unit = volatility * closes[:, -1:]
        line = closes @ self.known
        if self.correction is not None:
            corrections = self.correction(changes, features)
            line = line + corrections.double() * unit
        return line, unit, features

    def factors(self, features: torch.Tensor) -> torch.Tensor:
        """Returns the factor of the width of the range at each bar ahead.

        Args:
            features: The features of the volatility and the time.

        Returns:
            The factors, one until the network is trained, (b, horizon).
        """
        logarithms = self.widths(features) @ self.knots
        factors = torch.exp(torch.clamp(logarithms, -WIDEST, WIDEST))
        return factors

    def forward(self, closes: torch.Tensor, time: torch.Tensor) -> torch.Tensor:
        """Forecasts the average with its range.

        Args:
            closes: The closes of the context, float64 (b, context).
            time: The start of the bar t, UTC milliseconds, int64 (b).

        Returns:
            The line, the low and the high ends of the range of the bars t + 1 to
            t + horizon, as prices, float64 (b, 3, horizon).
        """
        line, unit, features = self.line(closes, time)
        factors = self.factors(features)
        low = line + (self.quantiles[0] * factors).double() * unit
        high = line + (self.quantiles[1] * factors).double() * unit
        forecast = torch.stack([line, low, high], dim=1)
        return forecast
