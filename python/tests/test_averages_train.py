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
"""Tests whole training runs of the averages, short, on small datasets.

Author: Miquel Sas
"""

import csv
import json
import math
from dataclasses import asdict
from pathlib import Path
from typing import Any

import pytest
import small_averages
import small_dataset
from recording import RecordingProgress

from msfx import launcher, schemes
from msfx.averages import train
from msfx.averages.config import Config
from msfx.common import onnx, paths
from msfx.common.progress import STOPPED, SUCCEEDED
from msfx.common.scheme import Request, Validation
from msfx.data import prices

CONTEXT = 200
"""The bars back of the runs."""
HORIZON = 11
"""The horizon of the runs."""
AVERAGE = small_averages.average_of(small_averages.WMA)
"""The average of the runs."""


def _read(folder: Path, name: str) -> dict[str, Any]:
    """Reads a JSON file of a run.

    Args:
        folder: The folder of the run.
        name: The name of the file.

    Returns:
        Its content.
    """
    with (folder / name).open(encoding="utf-8") as file:
        content = json.load(file)
    return content


@pytest.mark.parametrize("kind", [small_averages.WMA, small_averages.EMA])
def test_run_writes_its_folder(tmp_path: Path, kind: str) -> None:
    """A short run writes every file, finite measures, a checked model and its contract."""
    small_averages.write(tmp_path)
    average = small_averages.average_of(kind)
    config = Config(dataset=small_averages.NAME, context=CONTEXT, horizon=HORIZON, batch=256, max_epochs=2)
    told = RecordingProgress()
    folder = train.train(config, average, tmp_path, tmp_path / "runs", told)
    assert told.folders == [folder]
    assert told.totals[-1] == told.work
    assert told.ends == [SUCCEEDED]
    assert folder.name.endswith(f"{small_averages.NAME}-{average.code}-s0")
    assert _read(folder, "average.json") == small_averages.request_of(kind)
    names = ("config.json", "log.txt", "history.csv", "metrics.json", "model.pt", "model.onnx", "model.json")
    for name in (*names, "skill.png"):
        assert (folder / name).exists(), name
    with (folder / "history.csv").open(encoding="utf-8") as file:
        rows = list(csv.reader(file))
    assert len(rows) == 1 + 2 * config.validations_per_epoch

    contract = _read(folder, "model.json")
    smoothing = 1 if kind == small_averages.EMA else small_averages.SMOOTHING
    assert contract["format"] == train.CONTRACT_FORMAT
    assert contract["curve"] == {"kind": kind, "period": small_averages.PERIOD, "smoothing": smoothing}
    assert contract["tail"] == 0
    assert contract["context"] == CONTEXT
    assert contract["correction"] is False
    assert contract["onnxCheck"]["largestRelativeDifference"] <= onnx.TOLERANCE
    assert [period["name"] for period in contract["periods"]] == list(prices.PERIODS)
    test = contract["skill"]["test"]
    assert test["priceHeld"] == 0
    assert test["future"] > 0.5
    assert 0.6 < test["coverage"] < 0.95
    assert math.isfinite(test["rangeGain"])
    assert len(contract["checks"]) == train.CHECK_SAMPLES
    for sample in contract["checks"]:
        assert len(sample["forecast"]) == HORIZON
        for low, line, high in zip(sample["low"], sample["forecast"], sample["high"], strict=True):
            assert low < line < high


def test_a_random_walk_gains_nothing(tmp_path: Path) -> None:
    """On a random walk a correction is kept only by the rule, and gains nothing.

    The rule keeps one in about twenty by chance, so not keeping it can not be
    asked of a single run.
    """
    small_averages.write(tmp_path, bars=small_dataset.random_bars(small_averages.LONG))
    config = Config(dataset=small_averages.NAME, context=CONTEXT, horizon=HORIZON, max_epochs=3, correction=1)
    told = RecordingProgress()
    folder = train.train(config, AVERAGE, tmp_path, tmp_path / "runs", told)
    assert "do not judge it" not in (folder / "log.txt").read_text(encoding="utf-8")
    metrics = _read(folder, "metrics.json")
    correction = metrics["correction"]
    assert correction["kept"] == (correction["validationSkill"] > 0 and correction["validationInterval"][0] > 0)
    assert _read(folder, "model.json")["correction"] == correction["kept"]
    assert abs(metrics["test"]["summary"]["priceHeld"]) < 0.01
    assert told.totals[-1] == told.work


def test_a_short_validation_judges_no_correction(tmp_path: Path) -> None:
    """With a few blocks of validation no correction is kept, whatever its skill."""
    small_averages.write(tmp_path)
    config = Config(
        dataset=small_averages.NAME, context=CONTEXT, horizon=HORIZON, batch=256, max_epochs=2, correction=1
    )
    folder = train.train(config, AVERAGE, tmp_path, tmp_path / "runs", RecordingProgress())
    assert _read(folder, "metrics.json")["correction"]["kept"] is False
    assert "do not judge it" in (folder / "log.txt").read_text(encoding="utf-8")


def test_a_planted_trend_keeps_its_correction(tmp_path: Path) -> None:
    """A trend that lasts is learned: the correction is kept, beats the price held and is exported."""
    bars = small_averages.trending_bars(small_averages.LONG)
    small_averages.write(tmp_path, bars=bars)
    config = Config(dataset=small_averages.NAME, context=CONTEXT, horizon=HORIZON, max_epochs=4, correction=1)
    folder = train.train(config, AVERAGE, tmp_path, tmp_path / "runs", RecordingProgress())
    metrics = _read(folder, "metrics.json")
    assert metrics["correction"]["kept"] is True
    test = metrics["test"]["summary"]
    assert test["priceHeld"] > 0.05
    assert test["priceHeldInterval"][0] > 0
    contract = _read(folder, "model.json")
    assert contract["correction"] is True
    assert contract["onnxCheck"]["largestRelativeDifference"] <= onnx.TOLERANCE


def test_stop(tmp_path: Path) -> None:
    """Asked to stop, a run exports its best version, or nothing before the first validation."""
    small_averages.write(tmp_path)
    config = Config(
        dataset=small_averages.NAME, context=CONTEXT, horizon=HORIZON, batch=256, max_epochs=50, correction=1
    )
    told = RecordingProgress(9)
    folder = train.train(config, AVERAGE, tmp_path, tmp_path / "runs", told)
    assert told.work == 9
    assert told.ends == [STOPPED]
    assert (folder / "model.onnx").exists()
    early = RecordingProgress(1)
    folder = train.train(
        Config(dataset=small_averages.NAME, seed=1, batch=256), AVERAGE, tmp_path, tmp_path / "runs", early
    )
    assert early.ends == [STOPPED]
    assert (folder / "log.txt").exists()
    assert not (folder / "model.onnx").exists()


def _validate(root: Path, values: dict[str, Any]) -> Validation:
    """Validates a run of the small dataset and the average of the tests.

    Args:
        root: The root of the training data.
        values: The values of the settings.

    Returns:
        The validation.
    """
    average = small_averages.request_of(small_averages.WMA)
    request = Request(small_averages.NAME, values, average)
    validation = schemes.AVERAGES.validate(root, request)
    return validation


def test_the_launcher_offers_the_scheme(tmp_path: Path) -> None:
    """A dataset of prices is listed with its scheme and settings, and tells it needs an average."""
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    entry = launcher.datasets(tmp_path)[0]
    assert entry["scheme"] == "averages"
    assert entry["average"] is True
    assert entry["problem"] is None
    assert entry["description"] == "SMALL H01 of TEST, 6,000 bars"
    periods = {setting["name"]: setting["periods"] for setting in entry["settings"]}
    assert periods.pop("context") == 4
    assert set(periods.values()) == {None}


def test_the_settings_are_validated(tmp_path: Path) -> None:
    """Each wrong setting is told in plain words."""
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    values = dict(asdict(Config()), context=4 * small_averages.PERIOD)
    valid = _validate(tmp_path, values)
    assert valid.problems == []
    short = _validate(tmp_path, dict(values, correction=1))
    assert len(short.problems) == 1
    assert "blocks of bars to judge it" in short.problems[0]
    wrong = _validate(tmp_path, dict(values, correction=2, horizon_fraction=0))
    assert wrong.problems == ["Horizon fraction: a number greater than 0.0", "Correction: 0 or 1"]
    none = _validate(tmp_path, dict(values, horizon_fraction=0.001))
    assert none.problems == ["Horizon fraction: no bars, at least one"]
    few = _validate(tmp_path, dict(values, context=24))
    assert few.problems == ["Bars back: 24 bars, at least 25 for this average"]
    long = _validate(tmp_path, dict(values, horizon_fraction=20))
    assert any("no valid positions in the validation period" in problem for problem in long.problems)
    missing = schemes.AVERAGES.validate(tmp_path, Request(small_averages.NAME, values))
    assert missing.problems == ["the average can not be read: no average given for a dataset of prices"]


def test_a_correction_doubles_the_work(tmp_path: Path) -> None:
    """With enough bars to judge it, the correction is one more network to train."""
    bars = small_dataset.random_bars(small_averages.LONG)
    small_averages.write(paths.datasets(tmp_path, prices.KIND), bars=bars)
    values = asdict(Config())
    plain = _validate(tmp_path, values)
    corrected = _validate(tmp_path, dict(values, correction=1))
    assert plain.problems == corrected.problems == []
    assert corrected.work == 2 * plain.work


def test_one_dataset_serves_several_averages(tmp_path: Path) -> None:
    """Two averages are trained on the same dataset through the scheme, each with its run."""
    small_averages.write(paths.datasets(tmp_path, prices.KIND))
    values = dict(asdict(Config()), context=CONTEXT, batch=256, max_epochs=1)
    folders = []
    for kind in (small_averages.WMA, small_averages.EMA):
        request = Request(small_averages.NAME, values, small_averages.request_of(kind))
        folders.append(schemes.AVERAGES.run(tmp_path, request, RecordingProgress()))
    kinds = [_read(folder, "model.json")["curve"]["kind"] for folder in folders]
    assert kinds == [small_averages.WMA, small_averages.EMA]
