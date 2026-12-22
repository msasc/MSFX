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

The first scenario of plan 4.4, as the constants of the export task are on
the Java side (``TaskExportTrainingData``): EURUSD H01 of the test server, a
trend spine of 377 bars, a context of twice the width and a horizon of a
quarter of it. A run takes a ``Config``; an experiment varies it in code,
without touching the defaults. Launched from TRX, the settings are proposed
from the dataset and edited in TRX (``msfx.forecast.scheme``).

Author: Miquel Sas
"""

from dataclasses import dataclass

SCHEME = "forecast"
"""The name of the scheme, the folder of its runs."""
DATASET = "EURUSD-H01-W377"
"""The dataset of the scenario, in the datasets of curves."""
CONTEXT = 754
"""The bars the model sees, up to the bar t included: twice the width."""
HORIZON = 94
"""The bars after t that the model forecasts: a quarter of the width."""


@dataclass(frozen=True)
class Config:
    """The settings of a run.

    Attributes:
        dataset: The name of the dataset.
        context: The bars of the context.
        horizon: The bars of the horizon.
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
    batch: int = 256
    learning_rate: float = 1e-3
    weight_decay: float = 1e-4
    max_epochs: int = 50
    validations_per_epoch: int = 4
    patience: int = 12
    loss_floor: float = 0.1
    seed: int = 0
    chunk: int = 2048
