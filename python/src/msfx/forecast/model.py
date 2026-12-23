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
"""The model of the forecast of a curve from its own points.

The model receives the curve of the context as known at t, as Java will give
it, and returns the final curve of the target bars, its provisional bars and
the horizon, as prices. Everything between is inside the model, so the
exported model needs nothing around it.

- Normalization: the log of the curve relative to its value at t, divided by
  the scale of the set, the mean absolute change of the log of the curve per
  bar over the context. A move of 1 is one typical bar of the curve.
- Network: 1D convolutions that halve the context five times, then two dense
  layers to the corrections of every target bar.
- Forecast: B0 in normalized units plus the corrections, the last layer
  starting at zero, so the untrained model is B0. Converted back to prices.

Author: Miquel Sas
"""

import torch
from torch import nn

CHANNELS = (32, 64, 64, 64, 64)
"""The channels of the convolution layers, each halving the length."""
KERNEL = 7
"""The width of the convolution kernels."""
HIDDEN = 128
"""The width of the hidden dense layer."""


def _convolved_length(length: int) -> int:
    """Returns the length after the convolution layers.

    Args:
        length: The length of the context.

    Returns:
        The length after the layers, each with stride 2.
    """
    padding = KERNEL // 2
    for _ in CHANNELS:
        length = (length + 2 * padding - KERNEL) // 2 + 1
    return length


def curve_scale(curve_known: torch.Tensor) -> torch.Tensor:
    """Returns the scale of each set, as ``baselines.curve_scale`` on tensors.

    Args:
        curve_known: The curve of the context as known at t, (b, context).

    Returns:
        The mean absolute change of the log of the curve from one bar to the
        next, (b).
    """
    log_curve = torch.log(curve_known)
    changes = log_curve[:, 1:] - log_curve[:, :-1]
    scale = torch.mean(torch.abs(changes), dim=1)
    return scale


class CurveForecaster(nn.Module):
    """Forecasts the final curve of the target bars of a set from the curve known at t.

    Attributes:
        context: The bars of the context.
        tail: The provisional bars of the curve at t.
        horizon: The bars of the horizon.
    """

    def __init__(self, context: int, tail: int, horizon: int) -> None:
        """Creates the model, equal to B0 until it is trained.

        Args:
            context: The bars of the context.
            tail: The provisional bars of the curve at t.
            horizon: The bars of the horizon.
        """
        super().__init__()
        self.context = context
        self.tail = tail
        self.horizon = horizon
        layers: list[nn.Module] = []
        channels_in = 1
        for channels_out in CHANNELS:
            layers.append(nn.Conv1d(channels_in, channels_out, KERNEL, stride=2, padding=KERNEL // 2))
            layers.append(nn.GELU())
            channels_in = channels_out
        self.encoder = nn.Sequential(*layers)
        length = _convolved_length(context)
        self.hidden = nn.Linear(CHANNELS[-1] * length, HIDDEN)
        self.output = nn.Linear(HIDDEN, tail + horizon)
        nn.init.zeros_(self.output.weight)
        nn.init.zeros_(self.output.bias)

    def forward(self, curve_known: torch.Tensor) -> torch.Tensor:
        """Forecasts the curve of the target bars.

        Args:
            curve_known: The curve of the context as known at t, (b, context).

        Returns:
            The curve of the bars t - tail + 1 to t + horizon, as prices,
            (b, tail + horizon); from t + 1 without provisional bars.
        """
        log_curve = torch.log(curve_known)
        log_last = log_curve[:, -1:]
        scale = curve_scale(curve_known)[:, None]
        curve = (log_curve - log_last) / scale
        features = self.encoder(curve[:, None, :])
        hidden = torch.nn.functional.gelu(self.hidden(features.flatten(1)))
        corrections = self.output(hidden)

        held = curve[:, -1:].expand(-1, self.horizon)
        baseline = held
        # Decided when the model is created: a curve without provisional bars,
        # like the moving average, has only the held part.
        if self.tail > 0:
            known = curve[:, self.context - self.tail :]
            baseline = torch.cat([known, held], dim=1)
        forecast = torch.exp((baseline + corrections) * scale + log_last)
        return forecast


def normalized_errors(forecast: torch.Tensor, target: torch.Tensor, curve_known: torch.Tensor) -> torch.Tensor:
    """Measures the errors of a forecast, as ``baselines.normalized_errors`` on tensors.

    Args:
        forecast: The curve forecast, (b, steps).
        target: The final curve, (b, steps).
        curve_known: The curve of the context as known at t, for the scale,
            (b, context).

    Returns:
        The log of the forecast against the log of the target, in units of the
        scale of the set, (b, steps).
    """
    scale = curve_scale(curve_known)[:, None]
    errors = (torch.log(forecast) - torch.log(target)) / scale
    return errors
