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
"""Tests the training environment: the GPU is seen and trains.

Author: Miquel Sas
"""

import torch

from msfx import check


def test_cuda_available() -> None:
    """PyTorch sees the GPU, with a compute capability it was built for."""
    available = torch.cuda.is_available()
    assert available, "CUDA not available: check the driver and the build of torch"
    capability = torch.cuda.get_device_capability(0)
    architectures = torch.cuda.get_arch_list()
    architecture = f"sm_{capability[0]}{capability[1]}"
    assert architecture in architectures, f"{architecture} not in the build: {architectures}"


def test_gpu_trains() -> None:
    """A small model trained on the GPU lowers its loss to a tenth."""
    device = torch.device("cuda")
    _, first, last = check.train_steps(device, steps=50)
    assert last < first / 10, f"loss {first} -> {last}"


def test_describe() -> None:
    """The description names Python, PyTorch and the GPU."""
    lines = check.describe()
    text = "\n".join(lines)
    assert "Python" in text
    assert "PyTorch" in text
    assert "GPU" in text
