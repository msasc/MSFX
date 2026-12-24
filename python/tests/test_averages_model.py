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
"""Tests the model of the averages: its line, its range and its measures.

Author: Miquel Sas
"""

from pathlib import Path

import numpy as np
import pytest
import small_averages
import torch

from msfx.averages import measures, sets
from msfx.averages.batches import Cutter
from msfx.averages.model import AverageForecaster, buckets, coming_weights, known_weights
from msfx.data import prices

CONTEXT = 200
"""The bars back of the models tested."""
HORIZON = 11
"""The horizon of the models tested."""
CPU = torch.device("cpu")
"""The device of the tests."""


AVERAGE = small_averages.average_of(small_averages.WMA)
"""The average of the models tested."""


def _load(root: Path) -> prices.Dataset:
    """Writes a small dataset and loads it.

    Args:
        root: The folder of the datasets.

    Returns:
        The dataset.
    """
    small_averages.write(root)
    data = prices.load(small_averages.NAME, root)
    return data


@pytest.mark.parametrize("horizon", [HORIZON, 60])
def test_the_line_is_the_price_held(tmp_path: Path, horizon: int) -> None:
    """The line is the average of the closes known followed by the last one repeated.

    The horizon of 60 goes past the window of the average, 23 bars, where the
    line is the last close.
    """
    data = _load(tmp_path)
    weights = AVERAGE.weights
    model = AverageForecaster(weights, CONTEXT, horizon, False).eval()
    t = 2500
    batch = Cutter(data, AVERAGE, CONTEXT, horizon, CPU).cut(np.array([t]))
    forecast = model(batch.closes, batch.time)[0].detach().numpy()
    closes = np.asarray(data.bars[: t + 1, 3])
    held = np.concatenate([closes, np.full(horizon, closes[-1])])
    expected = small_averages.curve_of(small_averages.WMA, held)[-horizon:]
    np.testing.assert_allclose(forecast[0], expected, rtol=1e-12)
    if horizon > len(weights):
        assert forecast[0][-1] == pytest.approx(closes[-1], rel=1e-12)


def test_the_closes_known_and_to_come_give_the_target(tmp_path: Path) -> None:
    """The target is the line plus the moves of the price to come by their weights."""
    data = _load(tmp_path)
    weights = AVERAGE.weights
    t = 3000
    closes = np.asarray(data.bars[:, 3])
    line = closes[t - CONTEXT + 1 : t + 1] @ known_weights(weights, CONTEXT, HORIZON)
    moves = closes[t + 1 : t + 1 + HORIZON] - closes[t]
    target = line + moves @ coming_weights(weights, HORIZON)
    np.testing.assert_allclose(target, AVERAGE.curve(np.asarray(data.bars[:, 3]))[t + 1 : t + 1 + HORIZON], rtol=1e-12)


def test_nothing_after_t_changes_the_forecast(tmp_path: Path) -> None:
    """The positions of a period keep their targets in it, and the inputs end at t."""
    data = _load(tmp_path)
    for name in ("training", "validation", "test"):
        period = data.period(name)
        valid = sets.positions(data, name, CONTEXT, HORIZON)
        assert valid[-1] + HORIZON == period.end - 1
        assert valid[0] == max(period.start, CONTEXT - 1)
    batch = Cutter(data, AVERAGE, CONTEXT, HORIZON, CPU).cut(np.array([2000]))
    assert batch.closes[0, -1] == data.bars[2000, 3]
    assert batch.time[0] == data.time[2000]
    assert batch.target[0, 0] == AVERAGE.curve(np.asarray(data.bars[:, 3]))[2001]


def test_an_untrained_correction_changes_nothing(tmp_path: Path) -> None:
    """The model with a correction not trained gives the line of the one without."""
    data = _load(tmp_path)
    weights = AVERAGE.weights
    batch = Cutter(data, AVERAGE, CONTEXT, HORIZON, CPU).cut(np.arange(2000, 2010))
    plain, _, _ = AverageForecaster(weights, CONTEXT, HORIZON, False).eval().line(batch.closes, batch.time)
    corrected, _, _ = AverageForecaster(weights, CONTEXT, HORIZON, True).eval().line(batch.closes, batch.time)
    assert torch.equal(plain, corrected)


def test_the_range_ignores_the_scale_of_the_price(tmp_path: Path) -> None:
    """The closes times a hundred give the forecast times a hundred."""
    data = _load(tmp_path)
    weights = AVERAGE.weights
    model = AverageForecaster(weights, CONTEXT, HORIZON, True).eval()
    model.quantiles.copy_(torch.stack([torch.full((HORIZON,), -1.0), torch.full((HORIZON,), 1.0)]))
    batch = Cutter(data, AVERAGE, CONTEXT, HORIZON, CPU).cut(np.array([2000, 3000]))
    forecast = model(batch.closes, batch.time)
    scaled = model(batch.closes * 100, batch.time)
    torch.testing.assert_close(scaled, forecast * 100, rtol=1e-6, atol=0)
    line, low, high = forecast.unbind(dim=1)
    assert torch.all(low < line)
    assert torch.all(line < high)


def test_a_flat_series_gives_no_nan() -> None:
    """Closes that never change give a finite forecast at that price."""
    model = AverageForecaster(small_averages.falling(21), CONTEXT, HORIZON, True).eval()
    closes = torch.full((1, model.context), 5.0, dtype=torch.float64)
    forecast = model(closes, torch.tensor([0]))
    torch.testing.assert_close(forecast, torch.full_like(forecast, 5.0))


def test_buckets_cover_the_bars() -> None:
    """The buckets double and end at the limit, without an empty one."""
    assert buckets(1) == [0, 1]
    assert buckets(8) == [0, 1, 2, 4, 8]
    assert buckets(11) == [0, 1, 2, 4, 8, 11]


def test_pinball_is_least_at_the_quantiles() -> None:
    """The range of the quantiles has less loss than a narrower or a wider one."""
    errors = torch.from_numpy(np.random.default_rng(0).normal(size=20_000))
    low, high = torch.quantile(errors, torch.tensor([0.1, 0.9], dtype=torch.float64))
    best = measures.pinball(errors, low, high).mean()
    for factor in (0.7, 1.3):
        assert measures.pinball(errors, low * factor, high * factor).mean() > best


def test_the_measures_of_the_price_held(tmp_path: Path) -> None:
    """Without a correction the line gains nothing on the price held, and beats the average held."""
    data = _load(tmp_path)
    weights = AVERAGE.weights
    model = AverageForecaster(weights, CONTEXT, HORIZON, False)
    valid = sets.positions(data, "training", CONTEXT, HORIZON)
    fixed = torch.stack([torch.full((HORIZON,), -0.01), torch.full((HORIZON,), 0.01)])
    measured = measures.measure(model, Cutter(data, AVERAGE, CONTEXT, HORIZON, CPU), valid, fixed)
    assert np.sum(measured.sizes) == len(valid)
    np.testing.assert_allclose(measured.gain("line", "price"), 0, atol=1e-12)
    skill = float(np.mean(measured.gain("line", "held")))
    low, high = measured.interval("line", "held")
    assert 0.5 < low < skill < high < 1


@pytest.mark.parametrize("context", [25, 500, 2500])
def test_the_line_ignores_the_bars_back(tmp_path: Path, context: int) -> None:
    """More bars back than the window of the average change the range, not the line."""
    data = _load(tmp_path)
    weights = AVERAGE.weights
    assert context >= sets.least_context(len(weights))
    chosen = np.arange(3000, 3010)
    lines = []
    for bars in (CONTEXT, context):
        model = AverageForecaster(weights, bars, HORIZON, True).eval()
        batch = Cutter(data, AVERAGE, bars, HORIZON, CPU).cut(chosen)
        line, _, _ = model.line(batch.closes, batch.time)
        assert model.recent[-1] < bars
        lines.append(line.detach())
    torch.testing.assert_close(lines[0], lines[1], rtol=1e-12, atol=0)
