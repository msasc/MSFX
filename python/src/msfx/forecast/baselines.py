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
"""The baselines of the forecast of a curve, and the errors that compare them.

The target of a set is the final curve from its first provisional bar,
t - tail + 1, to t + horizon, from t + 1 for a curve without provisional
bars. The baselines forecast it with the curve as known at t, without
learning:

- B0, provisional: the provisional values as they are, and after t the last
  one held flat.
- B1, slope: the provisional values as they are, and after t the slope of
  the last ones extended.

The errors are measured in the units the model learns in, taken from the
curve itself: the log of the forecast against the log of the target, divided
by the scale of the set, the mean absolute change of the log of the curve
from one bar to the next over the context. A forecast and its baseline are
compared bar by bar of the target, with the mean squared error over the sets.

Author: Miquel Sas
"""

import numpy as np

from msfx.forecast.sets import Sets

SLOPE_BARS = 10
"""The bars over which B1 measures the last slope of the curve."""


def curve_scale(curve_known: np.ndarray) -> np.ndarray:
    """Returns the scale of each set: how much its curve moves per bar.

    Args:
        curve_known: The curve of the context as known at t, (b, context).

    Returns:
        The mean absolute change of the log of the curve from one bar to the
        next, (b).
    """
    changes = np.diff(np.log(curve_known), axis=1)
    scale = np.mean(np.abs(changes), axis=1)
    return scale


def provisional(sets: Sets, tail: int, horizon: int) -> np.ndarray:
    """Forecasts with B0: the provisional values, then the last one held.

    Args:
        sets: The sets.
        tail: The provisional bars of the curve at t.
        horizon: The bars of the horizon.

    Returns:
        The curve of the target bars, (b, tail + horizon).
    """
    context = sets.curve_known.shape[1]
    known = sets.curve_known[:, context - tail :]
    held = np.repeat(sets.curve_known[:, -1:], horizon, axis=1)
    forecast = np.concatenate([known, held], axis=1)
    return forecast


def slope(sets: Sets, tail: int, horizon: int) -> np.ndarray:
    """Forecasts with B1: the provisional values, then their last slope extended.

    Args:
        sets: The sets.
        tail: The provisional bars of the curve at t.
        horizon: The bars of the horizon.

    Returns:
        The curve of the target bars, (b, tail + horizon).
    """
    forecast = provisional(sets, tail, horizon)
    curve = sets.curve_known
    last = curve[:, -1]
    earlier = curve[:, -1 - SLOPE_BARS]
    rate = (last - earlier) / SLOPE_BARS
    steps = np.arange(1, horizon + 1)
    extended = last[:, None] + rate[:, None] * steps[None, :]
    forecast[:, tail:] = extended
    return forecast


def normalized_errors(forecast: np.ndarray, target: np.ndarray, sets: Sets) -> np.ndarray:
    """Measures the errors of a forecast in the units the model learns in.

    Args:
        forecast: The curve forecast, (b, steps).
        target: The final curve, (b, steps).
        sets: The sets, for the scale of each one.

    Returns:
        The log of the forecast against the log of the target, in units of
        the scale of the set, (b, steps).
    """
    scale = curve_scale(sets.curve_known)
    log_ratio = np.log(forecast) - np.log(target)
    errors = log_ratio / scale[:, None]
    return errors


def squared_errors(forecast: np.ndarray, sets: Sets) -> np.ndarray:
    """Sums the squared errors of a forecast, bar by bar of the target.

    Args:
        forecast: The curve forecast, (b, steps).
        sets: The sets, with their targets.

    Returns:
        The sums over the sets of the squared errors, (steps).
    """
    errors = normalized_errors(forecast, sets.target, sets)
    sums = np.sum(errors**2, axis=0)
    return sums
