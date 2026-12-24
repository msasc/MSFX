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
"""The settings of the scheme of the averages, the first scenario as defaults.

EURUSD H01 of the test server and a weighted average of 55 bars smoothed by
5. The bars back, the context, are given as a number, proposed as four times
the period, 220; the horizon as a fraction of them, proposed as one sixteenth,
a quarter of the period, turned into bars rounding half up, 14
(``msfx.common.factors``).

Author: Miquel Sas
"""

from dataclasses import dataclass

from msfx.common.factors import bars

SCHEME = "averages"
"""The name of the scheme, the folder of its runs."""
DATASET = "TD-EURUSD-H01"
"""The dataset of the scenario, in the datasets of prices."""
AVERAGE = "WMA55S5"
"""The code of the average of the scenario."""
WIDTH = 55
"""The width of the curve of the scenario, the period of the average."""
CONTEXT_WIDTHS = 4
"""The bars back proposed, in widths of the curve."""
CONTEXT = CONTEXT_WIDTHS * WIDTH
"""The bars back: 220."""
HORIZON_FRACTION = 1 / 16
"""The horizon as a fraction of the bars back."""
HORIZON = bars(CONTEXT, HORIZON_FRACTION)
"""The bars after t that the model forecasts: 14."""


@dataclass(frozen=True)
class Config:
    """The settings of a run.

    Attributes:
        dataset: The name of the dataset, the prices of a series.
        average: The code of the average; its weights come with the request.
        context: The bars back, up to the bar t included.
        horizon: The bars of the horizon.
        horizon_fraction: The horizon as a fraction of the bars back, as it was
            given; the bars are those of ``horizon``.
        correction: One to train a correction of the line too, kept only if it
            beats the price held, zero for none.
        batch: The positions of a training batch.
        learning_rate: The initial learning rate, lowered along a cosine.
        weight_decay: The weight decay of AdamW.
        max_epochs: The most epochs, of each network.
        validations_per_epoch: The validations along each epoch.
        patience: The validations without improvement that stop the training.
        seed: The seed of the weights and of the order of the batches.
    """

    dataset: str = DATASET
    average: str = AVERAGE
    context: int = CONTEXT
    horizon: int = HORIZON
    horizon_fraction: float = HORIZON_FRACTION
    correction: int = 0
    batch: int = 1024
    learning_rate: float = 1e-3
    weight_decay: float = 0.05
    max_epochs: int = 30
    validations_per_epoch: int = 4
    patience: int = 12
    seed: int = 0
