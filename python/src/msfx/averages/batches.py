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
"""The batches of the scheme of the averages.

The whole series is kept on the device, since it is small, and the sets of
the positions of a batch are cut there.

Author: Miquel Sas
"""

from dataclasses import dataclass

import numpy as np
import torch

from msfx.averages.average import Average
from msfx.data import prices


@dataclass(frozen=True)
class Batch:
    """The sets of some positions.

    Attributes:
        closes: The closes of the context, float64 (b, context).
        time: The start of the bar t, UTC milliseconds, int64 (b).
        curve: The average at t, float64 (b).
        target: The average of the bars after t, float64 (b, horizon).
    """

    closes: torch.Tensor
    time: torch.Tensor
    curve: torch.Tensor
    target: torch.Tensor


class Cutter:
    """Cuts batches from the series of a dataset kept on a device."""

    def __init__(
        self, dataset: prices.Dataset, average: Average, context: int, horizon: int, device: torch.device
    ) -> None:
        """Computes the average and copies the series to the device.

        Args:
            dataset: The dataset.
            average: The average.
            context: The bars of the context.
            horizon: The bars of the horizon.
            device: The device.
        """
        self.device = device
        closes = np.asarray(dataset.bars[:, 3])
        self.closes = torch.tensor(closes, dtype=torch.float64, device=device)
        self.time = torch.tensor(np.asarray(dataset.time), dtype=torch.int64, device=device)
        self.curve = torch.tensor(average.curve(closes), dtype=torch.float64, device=device)
        self.back = torch.arange(-(context - 1), 1, device=device)
        self.ahead = torch.arange(1, horizon + 1, device=device)

    def cut(self, chosen: np.ndarray) -> Batch:
        """Cuts the sets of some positions.

        Args:
            chosen: The positions, valid.

        Returns:
            The batch.
        """
        t = torch.from_numpy(np.asarray(chosen, dtype=np.int64)).to(self.device)
        batch = Batch(
            closes=self.closes[t[:, None] + self.back],
            time=self.time[t],
            curve=self.curve[t],
            target=self.curve[t[:, None] + self.ahead],
        )
        return batch
