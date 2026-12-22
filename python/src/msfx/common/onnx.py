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
"""The export of a model to ONNX, the format Java runs, and its check.

A model leaves Python as an ONNX file: Java runs it with ONNX Runtime, and
other training schemes can use it as an input. The export is checked by
running the file with ONNX Runtime in Python and comparing its outputs with
those of PyTorch.

Author: Miquel Sas
"""

from pathlib import Path

import numpy as np
import onnxruntime
import torch
from torch import nn

TOLERANCE = 1e-5
"""The largest relative difference allowed between ONNX Runtime and PyTorch."""


def export_and_check(
    model: nn.Module,
    example: dict[str, torch.Tensor],
    check: dict[str, torch.Tensor],
    output: str,
    path: Path,
) -> float:
    """Exports a model to ONNX and checks it against PyTorch.

    The first dimension of every input is the batch, of any size in the
    exported model. The model is moved to the CPU and set to evaluation.

    Args:
        model: The model, its forward taking the inputs by name in their order.
        example: The inputs of the export, by name, a small batch.
        check: The inputs of the check, by name, on the CPU.
        output: The name of the output.
        path: The ONNX file.

    Returns:
        The largest relative difference between ONNX Runtime and PyTorch on
        the inputs of the check.
    """
    model = model.to(torch.device("cpu")).eval()
    batch = torch.export.Dim("batch")
    shapes = {name: {0: batch} for name in example}
    arguments = tuple(example.values())
    torch.onnx.export(
        model,
        arguments,
        path,
        input_names=list(example),
        output_names=[output],
        dynamic_shapes=shapes,
        dynamo=True,
    )
    check_arguments = tuple(check.values())
    with torch.no_grad():
        expected = model(*check_arguments).numpy()
    session = onnxruntime.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    feeds = {name: tensor.numpy() for name, tensor in check.items()}
    outputs = session.run([output], feeds)
    difference = float(np.max(np.abs(outputs[0] - expected) / np.abs(expected)))
    return difference


def run(path: Path, inputs: dict[str, np.ndarray], output: str) -> np.ndarray:
    """Runs an exported model with ONNX Runtime on the CPU, as Java runs it.

    Args:
        path: The ONNX file.
        inputs: The inputs by name, float32 arrays whose first dimension is the
            batch.
        output: The name of the output.

    Returns:
        The output.
    """
    session = onnxruntime.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    outputs = session.run([output], inputs)
    result = outputs[0]
    return result
