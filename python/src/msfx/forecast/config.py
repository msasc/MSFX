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
"""The settings of the forecast scheme, the first scenario as defaults.

The first scenario of plan 4.4: EURUSD H01 of the test server and a trend
spine of 377 bars, the dataset exported from TRX; a context of four times the
width of the curve and a horizon of one and a half times it. The context and
the horizon are factors of the width, turned into bars rounding half up
(``bars``): 1508 and 566 for the width of 377. A run takes a ``Config``; an
experiment varies it in code, without touching the defaults. Launched from
TRX, the factors are proposed and edited in TRX and turned into bars with the
width of the dataset (``msfx.forecast.scheme``).

Author: Miquel Sas
"""

import math
from dataclasses import dataclass

SCHEME = "forecast"
"""The name of the scheme, the folder of its runs."""
DATASET = "TD-EURUSD-H01-TS377"
"""The dataset of the scenario, in the datasets of curves."""
WIDTH = 377
"""The width of the curve of the scenario, the period of the trend spine."""
CONTEXT_FACTOR = 4.0
"""The context as a factor of the width of the curve."""
HORIZON_FACTOR = 1.5
"""The horizon as a factor of the width of the curve."""


def bars(width: int, factor: float) -> int:
    """Turns a factor of the width of the curve into bars, rounding half up.

    Args:
        width: The width of the curve, the period of its indicator.
        factor: The factor.

    Returns:
        The bars, like 566 for 1.5 times 377.
    """
    count = math.floor(width * factor + 0.5)
    return count


CONTEXT = bars(WIDTH, CONTEXT_FACTOR)
"""The bars the model sees, up to the bar t included: 1508."""
HORIZON = bars(WIDTH, HORIZON_FACTOR)
"""The bars after t that the model forecasts: 566."""


@dataclass(frozen=True)
class Config:
    """The settings of a run.

    Attributes:
        dataset: The name of the dataset.
        context: The bars of the context.
        horizon: The bars of the horizon.
        context_factor: The context as a factor of the width of the curve, as
            it was given; the bars are those of ``context``.
        horizon_factor: The horizon as a factor of the width of the curve, as
            it was given; the bars are those of ``horizon``.
        batch: The positions of a training batch.
        learning_rate: The initial learning rate, lowered along a cosine.
        weight_decay: The weight decay of AdamW.
        max_epochs: The most epochs.
        validations_per_epoch: The validations along each epoch.
        patience: The validations without improvement that stop the training.
        loss_floor: The floor of the errors of B0 that weigh the loss, as a
            share of their mean.
        seed: The seed of the weights and of the order of the batches.
        chunk: The positions measured at a time in the evaluations.
    """

    dataset: str = DATASET
    context: int = CONTEXT
    horizon: int = HORIZON
    context_factor: float = CONTEXT_FACTOR
    horizon_factor: float = HORIZON_FACTOR
    batch: int = 256
    learning_rate: float = 1e-3
    weight_decay: float = 1e-4
    max_epochs: int = 50
    validations_per_epoch: int = 4
    patience: int = 12
    loss_floor: float = 0.1
    seed: int = 0
    chunk: int = 2048
