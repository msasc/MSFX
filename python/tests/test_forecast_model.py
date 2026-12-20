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
"""Tests the baselines, the model and its export to ONNX on the small dataset.

Author: Miquel Sas
"""

from collections.abc import Callable
from pathlib import Path

import numpy as np
import torch
from small_dataset import CONTEXT, HALF, HORIZON, TEST_START

from msfx.common import onnx
from msfx.data import curves
from msfx.forecast import baselines, train
from msfx.forecast import sets as fs
from msfx.forecast.config import Config
from msfx.forecast.model import CurveForecaster, curve_scale, normalized_errors


def test_baselines(write: Callable[..., curves.Dataset]) -> None:
    """B0 holds the last provisional value, B1 extends the last slope."""
    small = write()
    sets = fs.cut(small, np.array([TEST_START, TEST_START + 50]), CONTEXT, HORIZON)
    held = baselines.provisional(sets, HALF, HORIZON)
    extended = baselines.slope(sets, HALF, HORIZON)
    assert held.shape == (2, HALF + HORIZON)
    np.testing.assert_array_equal(held[:, :HALF], sets.curve_known[:, -HALF:])
    np.testing.assert_array_equal(held[:, HALF:], np.repeat(sets.curve_known[:, -1:], HORIZON, axis=1))
    rate = (sets.curve_known[:, -1] - sets.curve_known[:, -1 - baselines.SLOPE_BARS]) / baselines.SLOPE_BARS
    np.testing.assert_allclose(extended[:, -1], sets.curve_known[:, -1] + HORIZON * rate)
    np.testing.assert_array_equal(extended[:, :HALF], held[:, :HALF])
    exact = baselines.normalized_errors(sets.target, sets.target, sets)
    assert np.all(exact == 0)


def test_scale_of_a_set(write: Callable[..., curves.Dataset]) -> None:
    """The scale is the mean absolute change of the log of the curve per bar."""
    small = write()
    sets = fs.cut(small, np.array([TEST_START]), CONTEXT, HORIZON)
    curve = sets.curve_known[0]
    expected = np.mean(np.abs(np.log(curve[1:]) - np.log(curve[:-1])))
    scale = baselines.curve_scale(sets.curve_known)
    tensor_scale = curve_scale(torch.from_numpy(sets.curve_known)).numpy()
    np.testing.assert_allclose(scale, [expected])
    np.testing.assert_allclose(tensor_scale, [expected])


def test_untrained_model_is_the_baseline(write: Callable[..., curves.Dataset]) -> None:
    """Before training, the corrections are zero and the model forecasts B0."""
    small = write()
    sets = fs.cut(small, np.arange(TEST_START, TEST_START + 20), CONTEXT, HORIZON)
    model = CurveForecaster(CONTEXT, HALF, HORIZON)
    curve_known, _ = train._tensors(sets, torch.device("cpu"))
    with torch.no_grad():
        forecast = model(curve_known).numpy()
    assert forecast.shape == (20, HALF + HORIZON)
    held = baselines.provisional(sets, HALF, HORIZON)
    np.testing.assert_allclose(forecast, held, rtol=1e-5)


def test_errors_of_model_and_baselines_agree(write: Callable[..., curves.Dataset]) -> None:
    """The errors measured on tensors are those measured on arrays."""
    small = write()
    sets = fs.cut(small, np.arange(TEST_START, TEST_START + 20), CONTEXT, HORIZON)
    extended = baselines.slope(sets, HALF, HORIZON)
    expected = baselines.normalized_errors(extended, sets.target, sets)
    curve_known = torch.from_numpy(sets.curve_known)
    target = torch.from_numpy(sets.target)
    forecast = torch.from_numpy(extended)
    errors = normalized_errors(forecast, target, curve_known).numpy()
    np.testing.assert_allclose(errors, expected, rtol=1e-9, atol=1e-9)


def test_onnx_gives_the_outputs_of_pytorch(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """The model exported to ONNX, run by ONNX Runtime, gives PyTorch's outputs."""
    small = write()
    torch.manual_seed(0)
    model = CurveForecaster(CONTEXT, HALF, HORIZON)
    torch.nn.init.normal_(model.output.weight, std=0.01)
    positions = fs.positions(small, "test", CONTEXT, HORIZON)
    config = Config(dataset=small.name, context=CONTEXT, horizon=HORIZON)
    difference = train.export_onnx(model, small, positions, config, tmp_path)
    assert (tmp_path / "model.onnx").exists()
    assert difference <= onnx.TOLERANCE
