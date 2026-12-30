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
"""The linear model: each currency, a weighted sum of the moves.

The weights are those of a ridge regression, pulled towards zero by a penalty.
The penalty is chosen by leaving out each past year in turn and forecasting it
from the others, the five currencies together, and may be so large that the
model forecasts nothing. Then the weights are measured on all the years before
the test.

Author: Miquel Sas
"""

import numpy as np

from msfx.experiments.direction.quotes import CURRENCIES
from msfx.experiments.direction.samples import Samples, Window, sources

PENALTIES = (0.0, 0.003, 0.01, 0.03, 0.1, 0.3, 1.0, 3.0, 10.0, 30.0, np.inf)
"""The penalties tried, as shares of the positions; the last forecasts nothing."""


def solve(gram: np.ndarray, cross: np.ndarray, positions: np.ndarray, penalty: float) -> np.ndarray:
    """Returns the weights of some ridge regressions.

    Args:
        gram: The products of the inputs, (regressions, inputs, inputs).
        cross: The products of the inputs by the target, (regressions, inputs).
        positions: The positions, (regressions).
        penalty: The penalty, as a share of the positions.

    Returns:
        The weights, (regressions, inputs).
    """
    if np.isinf(penalty):
        return np.zeros_like(cross)
    pull = np.eye(cross.shape[1]) * (positions * penalty)[:, None, None]
    weights = np.linalg.solve(gram + pull, cross[:, :, None])
    return weights[:, :, 0]


def forecast(samples: Samples, windows: list[Window], shift: int | None) -> np.ndarray:
    """Learns before each test and forecasts it.

    Args:
        samples: The samples.
        windows: The windows.
        shift: What the model sees of the other currencies
            (``samples.sources``).

    Returns:
        The forecasts, (n, currencies), not a number outside the tests.
    """
    result = np.full(samples.target.shape, np.nan)
    inputs = [sources(samples, currency, shift) for currency in range(len(CURRENCIES))]
    years = windows[-1].years
    # The products of each year are measured once and added as the tests advance.
    grams = np.array([[x[year].T @ x[year] for year in years] for x in inputs])
    crosses = np.array([[x[year].T @ samples.target[year, i] for year in years] for i, x in enumerate(inputs)])
    counts = np.array([year.stop - year.start for year in years], dtype=np.float64)
    for window in windows:
        past = len(window.years)
        gram = np.sum(grams[:, :past], axis=1)
        cross = np.sum(crosses[:, :past], axis=1)
        count = np.sum(counts[:past])
        losses = []
        for penalty in PENALTIES:
            loss = 0.0
            for i in range(len(inputs)):
                left_gram, left_cross = grams[i, :past], crosses[i, :past]
                weights = solve(gram[i] - left_gram, cross[i] - left_cross, count - counts[:past], penalty)
                # The squared error of the years left out, but for the squares of their target.
                squares = np.einsum("yi,yij,yj->", weights, left_gram, weights)
                loss += squares - 2 * np.sum(weights * left_cross)
            losses.append(loss)
        penalty = PENALTIES[int(np.argmin(losses))]
        weights = solve(gram, cross, np.full(len(inputs), count), penalty)
        for i, x in enumerate(inputs):
            result[window.test, i] = x[window.test] @ weights[i]
    return result
