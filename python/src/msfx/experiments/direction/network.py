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
"""The small network, trained on the five currencies together.

It sees the moves of the currency it forecasts, those of the others, each in
its place, and which currency it is. Without the other currencies, their
places are zero, so both versions are the same network. It starts forecasting
nothing, and its best version on the years it is validated on is kept, the
untrained one included.

The forecast is the mean of three networks, each with its own seed and its own
years of validation: of the years before the test, one out of three, so the
three together learn from all of them. A single year of validation is too
little to tell a weak direction from luck.

The networks of one window, one per seed and per version of the other
currencies, are trained at the same time, as one tensor: they share nothing
but the work of the GPU.

Author: Miquel Sas
"""

import math

import numpy as np
import torch
from torch.nn import functional

from msfx.experiments.direction.quotes import CURRENCIES
from msfx.experiments.direction.samples import Samples, Window

SEEDS = 3
"""The networks whose mean is the forecast, and the parts in which the years
before a test are split."""
HIDDEN = 64
"""The width of the hidden layer."""
DROPOUT = 0.3
"""The share of the hidden layer dropped while training."""
BATCH = 4096
"""The positions of a batch, of any currency."""
LEARNING_RATE = 0.001
"""The learning rate."""
WEIGHT_DECAY = 0.05
"""The weight decay."""
EPOCHS = 10
"""The most epochs."""
VALIDATIONS = 4
"""The validations along each epoch."""
PATIENCE = 12
"""The validations without improvement of any network that stop the training."""


class Networks:
    """Several networks of the same shape, trained at the same time."""

    def __init__(self, count: int, inputs: int, generator: torch.Generator) -> None:
        """Creates the networks, which forecast zero until they are trained.

        Args:
            count: The networks.
            inputs: The inputs.
            generator: The random numbers, on the device of the networks.
        """
        self.generator = generator
        device = generator.device
        bound = 1 / math.sqrt(inputs)
        first = torch.empty(count, inputs, HIDDEN, device=device).uniform_(-bound, bound, generator=generator)
        bias = torch.empty(count, 1, HIDDEN, device=device).uniform_(-bound, bound, generator=generator)
        last = torch.zeros(count, HIDDEN, 1, device=device)
        self.parameters = [first.requires_grad_(), bias.requires_grad_(), last.requires_grad_()]

    def forward(self, inputs: torch.Tensor, training: bool) -> torch.Tensor:
        """Forecasts.

        Args:
            inputs: The inputs of each network, (count, b, inputs).
            training: Whether part of the hidden layer is dropped.

        Returns:
            The forecasts, (count, b).
        """
        first, bias, last = self.parameters
        hidden = functional.gelu(torch.baddbmm(bias, inputs, first))
        if training:
            kept = torch.rand(hidden.shape, device=hidden.device, generator=self.generator) >= DROPOUT
            hidden = hidden * kept / (1 - DROPOUT)
        return torch.bmm(hidden, last)[:, :, 0]


class Inputs:
    """What each network sees, cut from the samples kept on the device."""

    def __init__(self, samples: Samples, shifts: list[int | None], device: torch.device) -> None:
        """Copies the samples to the device.

        Args:
            samples: The samples.
            shifts: What each network sees of the other currencies
                (``samples.sources``).
            device: The device.
        """
        self.moves = torch.tensor(samples.moves, dtype=torch.float32, device=device)
        self.target = torch.tensor(samples.target, dtype=torch.float32, device=device)
        self.shifts = torch.tensor([shift or 0 for shift in shifts], device=device)[:, None]
        seen = [0.0 if shift is None else 1.0 for shift in shifts]
        self.seen = torch.tensor(seen, device=device)[:, None, None, None]
        self.which = torch.eye(len(CURRENCIES), device=device)

    @property
    def size(self) -> int:
        """The inputs of a network."""
        currencies = len(CURRENCIES)
        moves = self.moves.shape[2]
        return moves + currencies * moves + currencies

    def cut(self, chosen: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
        """Cuts the inputs and the target of some cases.

        Args:
            chosen: The cases of each network, (count, b): the position by the
                currencies, plus the index of the currency.

        Returns:
            The inputs, (count, b, inputs), and the target, (count, b).
        """
        currencies = len(CURRENCIES)
        t = torch.div(chosen, currencies, rounding_mode="floor")
        currency = chosen % currencies
        own = self.moves[t, currency]
        which = self.which[currency]
        moved = (t - self.shifts) % len(self.moves)
        others = self.moves[moved] * (1 - which)[:, :, :, None] * self.seen
        inputs = torch.cat([own, others.flatten(2), which], dim=2)
        return inputs, self.target[t, currency]


def cases(ranges: list[slice], device: torch.device) -> torch.Tensor:
    """Returns the cases of some positions, every currency of each one.

    Args:
        ranges: The ranges of the positions.
        device: The device.

    Returns:
        The cases, by position and then by currency.
    """
    count = len(CURRENCIES)
    parts = [torch.arange(one.start * count, one.stop * count, device=device) for one in ranges]
    return torch.cat(parts)


def folds(window: Window, device: torch.device) -> tuple[list[torch.Tensor], list[torch.Tensor]]:
    """Splits the years before a test, one way per seed.

    Args:
        window: The window.
        device: The device.

    Returns:
        The cases each seed learns from, and those it is validated on.
    """
    learned, validated = [], []
    for seed in range(SEEDS):
        kept = [year for index, year in enumerate(window.years) if index % SEEDS != seed]
        left = [year for index, year in enumerate(window.years) if index % SEEDS == seed]
        learned.append(cases(kept, device))
        validated.append(cases(left, device))
    return learned, validated


def predict(networks: Networks, inputs: Inputs, chosen: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
    """Forecasts some cases with every network.

    Args:
        networks: The networks.
        inputs: What they see.
        chosen: The cases of each network, (count, b).

    Returns:
        The forecasts, (count, b), and the squared error of each network.
    """
    forecasts = []
    errors = torch.zeros(len(chosen), device=chosen.device, dtype=torch.float64)
    with torch.no_grad():
        for part in torch.split(chosen, 8 * BATCH, dim=1):
            seen, target = inputs.cut(part)
            values = networks.forward(seen, training=False)
            forecasts.append(values)
            errors += torch.sum((values - target) ** 2, dim=1).double()
    return torch.cat(forecasts, dim=1), errors


def train(inputs: Inputs, window: Window, generator: torch.Generator) -> torch.Tensor:
    """Trains the networks before a test and forecasts it.

    Args:
        inputs: What each network sees, the seeds of a version together.
        window: The window.
        generator: The random numbers, on the device.

    Returns:
        The forecasts of the test, (count, positions, currencies).
    """
    device = generator.device
    count = len(inputs.shifts)
    networks = Networks(count, inputs.size, generator)
    optimizer = torch.optim.AdamW(networks.parameters, lr=LEARNING_RATE, weight_decay=WEIGHT_DECAY)
    learned, validated = folds(window, device)
    # The networks go at the same pace: the longest lists lose some cases.
    length = min(len(one) for one in learned)
    shortest = min(len(one) for one in validated)
    validate = torch.stack([validated[index % SEEDS][:shortest] for index in range(count)])
    batches = length // BATCH
    every = max(1, batches // VALIDATIONS)
    best = [parameter.detach().clone() for parameter in networks.parameters]
    _, best_errors = predict(networks, inputs, validate)
    since = 0
    for step in range(EPOCHS * batches):
        if step % batches == 0:
            orders = []
            for index in range(count):
                own = learned[index % SEEDS]
                orders.append(own[torch.randperm(len(own), device=device, generator=generator)[:length]])
            order = torch.stack(orders)
        place = step % batches
        seen, target = inputs.cut(order[:, place * BATCH : (place + 1) * BATCH])
        errors = torch.mean((networks.forward(seen, training=True) - target) ** 2, dim=1)
        optimizer.zero_grad()
        torch.sum(errors).backward()
        optimizer.step()
        if (step + 1) % every == 0:
            _, errors = predict(networks, inputs, validate)
            better = errors < best_errors
            best_errors = torch.where(better, errors, best_errors)
            for kept, parameter in zip(best, networks.parameters, strict=True):
                kept[better] = parameter.detach()[better]
            since = 0 if bool(torch.any(better)) else since + 1
            if since >= PATIENCE:
                break
    networks.parameters = best
    forecasts, _ = predict(networks, inputs, cases([window.test], device).expand(count, -1))
    return forecasts.reshape(count, -1, len(CURRENCIES))


def forecast(samples: Samples, windows: list[Window], shifts: list[int | None], device: torch.device) -> np.ndarray:
    """Learns before each test and forecasts it, for several versions at a time.

    Args:
        samples: The samples.
        windows: The windows.
        shifts: What each version sees of the other currencies
            (``samples.sources``).
        device: The device.

    Returns:
        The forecasts of each version, the mean of its seeds, (versions, n,
        currencies), not a number outside the tests.
    """
    result = np.full((len(shifts), *samples.target.shape), np.nan)
    each = [shift for shift in shifts for _ in range(SEEDS)]
    inputs = Inputs(samples, each, device)
    for index, window in enumerate(windows):
        generator = torch.Generator(device).manual_seed(index)
        values = train(inputs, window, generator)
        means = values.reshape(len(shifts), SEEDS, -1, len(CURRENCIES)).mean(dim=1)
        result[:, window.test] = means.cpu().numpy()
    return result
