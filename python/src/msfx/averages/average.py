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
"""The average of a run: which one, and the weights of the closes in it.

An average that looks only back is a sum of the closes of its window by fixed
weights. The library in Java computes the weights with the same indicator
that draws the chart, and TRX gives them with the request of a run: there are
no formulas of the averages here (ADR 0039).

Without PyTorch, so that a validation of the settings starts quickly.

Author: Miquel Sas
"""

from dataclasses import dataclass
from typing import Any

import numpy as np

TOLERANCE = 1e-9
"""The largest difference allowed between the sum of the weights and one."""


@dataclass(frozen=True)
class Average:
    """An average that looks only back.

    Attributes:
        kind: The kind of its indicator, as Java names it.
        code: Its code in the name of a run, like WMA55S5.
        period: The period, its width.
        smoothing: The smoothing, one for none.
        weights: The weight of each close in the average at a bar, the bar
            itself first, float64 (window).
    """

    kind: str
    code: str
    period: int
    smoothing: int
    weights: np.ndarray

    def curve(self, closes: np.ndarray) -> np.ndarray:
        """Computes the average at every bar.

        Args:
            closes: The closes.

        Returns:
            The average, float64 (n), NaN at the bars without a whole window.
        """
        values = np.full(len(closes), np.nan)
        window = len(self.weights)
        if len(closes) >= window:
            values[window - 1 :] = np.convolve(closes, self.weights, mode="valid")
        return values

    def describe(self) -> dict[str, Any]:
        """Describes the average, as the request gave it.

        Returns:
            The kind, code, period, smoothing and weights.
        """
        content = {
            "kind": self.kind,
            "code": self.code,
            "period": self.period,
            "smoothing": self.smoothing,
            "weights": self.weights.tolist(),
        }
        return content


def read(content: dict[str, Any] | None) -> Average:
    """Reads the average of a request.

    Args:
        content: The average as TRX gives it, or None if the request has none.

    Returns:
        The average.

    Raises:
        ValueError: If there is none, or its weights are not finite or do not
            add up to one.
    """
    if content is None:
        raise ValueError("no average given for a dataset of prices")
    weights = np.asarray(content["weights"], dtype=np.float64)
    total = float(np.sum(weights))
    if not abs(total - 1) <= TOLERANCE:
        raise ValueError(f"the weights of the average add up to {total:.6f}, not to one")
    average = Average(
        kind=content["kind"],
        code=content["code"],
        period=content["period"],
        smoothing=content["smoothing"],
        weights=weights,
    )
    return average
