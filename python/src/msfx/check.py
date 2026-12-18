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
"""Checks the training environment: Python, PyTorch, CUDA and the GPU.

Run with ``uv run python -m msfx.check`` from the ``python`` folder. It
prints the versions and the device, then times some training steps of a
small model on the GPU and on the CPU, to show that the GPU trains and how
much faster it is.

Author: Miquel Sas
"""

import platform
import sys
import time

import torch
from torch import nn

STEPS = 200
"""The training steps timed on each device."""
SAMPLES = 4096
"""The samples of the synthetic data, trained as one batch."""
FEATURES = 256
"""The inputs of each sample."""
HIDDEN = 1024
"""The width of the hidden layers of the model."""


def describe() -> list[str]:
    """Describes the environment.

    Returns:
        The lines of the description: Python, PyTorch, CUDA and the GPU.
    """
    lines = []
    python = platform.python_version()
    lines.append(f"Python {python} ({sys.executable})")
    lines.append(f"PyTorch {torch.__version__}, built for CUDA {torch.version.cuda}")
    available = torch.cuda.is_available()
    if not available:
        lines.append("CUDA not available: training runs on the CPU")
        return lines
    name = torch.cuda.get_device_name(0)
    major, minor = torch.cuda.get_device_capability(0)
    properties = torch.cuda.get_device_properties(0)
    memory = properties.total_memory / 1024**3
    bfloat16 = torch.cuda.is_bf16_supported()
    lines.append(f"GPU {name}, compute capability {major}.{minor}, {memory:.1f} GB")
    lines.append(f"bfloat16 supported: {bfloat16}")
    return lines


def train_steps(device: torch.device, steps: int = STEPS, seed: int = 0) -> tuple[float, float, float]:
    """Trains a small model on synthetic data and times the steps.

    The targets are a linear function of the inputs, so a model that trains
    lowers the loss quickly. A first step, not timed, warms up the device.

    Args:
        device: The device that trains.
        steps: The training steps timed.
        seed: The seed of the data and of the initial weights.

    Returns:
        The seconds of the timed steps, the loss of the first step and the
        loss of the last one.
    """
    generator = torch.Generator().manual_seed(seed)
    inputs = torch.randn(SAMPLES, FEATURES, generator=generator)
    weights = torch.randn(FEATURES, 1, generator=generator)
    targets = inputs @ weights
    inputs = inputs.to(device)
    targets = targets.to(device)

    torch.manual_seed(seed)
    model = nn.Sequential(
        nn.Linear(FEATURES, HIDDEN),
        nn.ReLU(),
        nn.Linear(HIDDEN, HIDDEN),
        nn.ReLU(),
        nn.Linear(HIDDEN, 1),
    )
    model = model.to(device)
    optimizer = torch.optim.Adam(model.parameters(), lr=1e-3)
    loss_function = nn.MSELoss()

    first_loss = _step(model, optimizer, loss_function, inputs, targets)
    _synchronize(device)
    start = time.perf_counter()
    last_loss = first_loss
    for _ in range(steps):
        last_loss = _step(model, optimizer, loss_function, inputs, targets)
    _synchronize(device)
    seconds = time.perf_counter() - start
    first = first_loss.item()
    last = last_loss.item()
    return seconds, first, last


def _step(
    model: nn.Module,
    optimizer: torch.optim.Optimizer,
    loss_function: nn.Module,
    inputs: torch.Tensor,
    targets: torch.Tensor,
) -> torch.Tensor:
    """Runs one training step on the whole batch.

    Args:
        model: The model.
        optimizer: The optimizer of its parameters.
        loss_function: The loss.
        inputs: The inputs of the batch.
        targets: The targets of the batch.

    Returns:
        The loss before the step, still on the device, so reading it does not
        wait for the device at every step.
    """
    optimizer.zero_grad()
    outputs = model(inputs)
    loss = loss_function(outputs, targets)
    loss.backward()
    optimizer.step()
    return loss.detach()


def _synchronize(device: torch.device) -> None:
    """Waits for the work queued on a GPU, so the time measured includes it.

    Args:
        device: The device; nothing to wait for on the CPU.
    """
    if device.type == "cuda":
        torch.cuda.synchronize(device)


def main() -> None:
    """Prints the environment and times the training on each device."""
    for line in describe():
        print(line)
    devices = [torch.device("cpu")]
    available = torch.cuda.is_available()
    if available:
        devices.insert(0, torch.device("cuda"))
    for device in devices:
        seconds, first, last = train_steps(device)
        print(f"{device.type.upper()}: {STEPS} training steps in {seconds:.2f} s, loss {first:.1f} -> {last:.3f}")


if __name__ == "__main__":
    main()
