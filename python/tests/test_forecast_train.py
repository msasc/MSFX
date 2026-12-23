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
"""Tests a whole training run, short, on the small dataset.

Author: Miquel Sas
"""

import csv
import json
import math
from collections.abc import Callable
from pathlib import Path

from small_dataset import CONTEXT, HORIZON, NAME, PERIOD, SMA, SMA_NAME, TREND_SPINE

from msfx.common import onnx
from msfx.common.progress import STOPPED, SUCCEEDED, Progress
from msfx.data import curves
from msfx.forecast import schedule, train
from msfx.forecast import sets as fs
from msfx.forecast.config import Config


class RecordingProgress(Progress):
    """A progress that keeps what the run tells, and stops it after some batches."""

    def __init__(self, stop_after: int | None = None) -> None:
        """Creates the progress.

        Args:
            stop_after: The batches after which the run is asked to stop, never
                if None.
        """
        self.stop_after = stop_after
        self.folders: list[Path] = []
        self.totals: list[int] = []
        self.work = 0
        self.messages: list[str] = []
        self.ends: list[str] = []

    def run(self, folder: Path) -> None:
        """Keeps the folder.

        Args:
            folder: The folder.
        """
        self.folders.append(folder)

    def total(self, work: int) -> None:
        """Keeps the total.

        Args:
            work: The total work.
        """
        self.totals.append(work)

    def done(self, work: int) -> None:
        """Keeps the work done.

        Args:
            work: The work done.
        """
        self.work = work

    def message(self, text: str) -> None:
        """Keeps the message.

        Args:
            text: The message.
        """
        self.messages.append(text)

    def end(self, outcome: str) -> None:
        """Keeps the end.

        Args:
            outcome: The end.
        """
        self.ends.append(outcome)

    def stop_requested(self) -> bool:
        """Asks to stop once the batches are done.

        Returns:
            True after the batches given.
        """
        return self.stop_after is not None and self.work >= self.stop_after


def test_run_writes_its_folder(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """A run of two epochs writes every file, finite metrics and a checked ONNX model.

    The history has a row per validation, several per epoch. The progress
    tells the folder, the work done up to the last total, exact at the end,
    and the end.
    """
    write()
    config = Config(dataset=NAME, context=CONTEXT, horizon=HORIZON, batch=64, max_epochs=2, chunk=512)
    told = RecordingProgress()
    folder = train.train(config, tmp_path, tmp_path / "runs", told)
    assert told.folders == [folder]
    assert folder.name.endswith(f"{NAME}-s{config.seed}")
    assert told.totals[-1] == told.work
    assert told.ends == [SUCCEEDED]

    names = (
        "config.json",
        "log.txt",
        "history.csv",
        "metrics.json",
        "model.pt",
        "model.onnx",
        "model.json",
        "skill.png",
    )
    for name in names:
        assert (folder / name).exists(), name
    with (folder / "history.csv").open(encoding="utf-8") as file:
        rows = list(csv.reader(file))
    assert len(rows) == 1 + 2 * config.validations_per_epoch
    with (folder / "metrics.json").open(encoding="utf-8") as file:
        metrics = json.load(file)
    for period in train.MEASURED:
        for value in metrics[period]["summary"]["model"].values():
            assert math.isfinite(value)
    small = curves.load(NAME, tmp_path)
    assert metrics["training"]["positions"] == len(fs.positions(small, "training", CONTEXT, HORIZON))
    with (folder / "model.json").open(encoding="utf-8") as file:
        contract = json.load(file)
    assert contract["onnxCheck"]["largestRelativeDifference"] <= onnx.TOLERANCE
    assert contract["output"]["shape"][1] == contract["tail"] + HORIZON
    assert contract["format"] == train.CONTRACT_FORMAT
    assert contract["series"] == {"server": "TEST", "instrument": NAME, "timeFrame": "H01"}
    assert contract["curve"] == {"kind": TREND_SPINE, "period": PERIOD}
    assert contract["contextFactor"] == config.context_factor
    assert [period["name"] for period in contract["periods"]] == list(curves.PERIODS)
    assert contract["periods"][1]["firstTime"] > contract["periods"][0]["lastTime"]
    assert math.isfinite(contract["skill"]["test"]["future"])
    assert len(contract["checks"]) == train.CHECK_SAMPLES
    for sample in contract["checks"]:
        assert len(sample["forecast"]) == contract["tail"] + HORIZON


def test_run_without_provisional_bars(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """A run on a moving average forecasts from t + 1, with no provisional part in its skill."""
    write(kind=SMA)
    config = Config(dataset=SMA_NAME, context=CONTEXT, horizon=HORIZON, batch=64, max_epochs=1, chunk=512)
    folder = train.train(config, tmp_path, tmp_path / "runs", RecordingProgress())
    with (folder / "model.json").open(encoding="utf-8") as file:
        contract = json.load(file)
    assert contract["curve"] == {"kind": SMA, "period": PERIOD}
    assert contract["tail"] == 0
    assert contract["output"]["shape"][1] == HORIZON
    assert contract["onnxCheck"]["largestRelativeDifference"] <= onnx.TOLERANCE
    summary = contract["skill"]["test"]
    assert "provisional" not in summary
    assert "t+0" not in summary
    assert math.isfinite(summary["future"])
    for sample in contract["checks"]:
        assert len(sample["forecast"]) == HORIZON


def test_stop_keeps_the_best_version(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """Asked to stop after some validations, the run stops at once and exports its best version."""
    small = write()
    config = Config(dataset=NAME, context=CONTEXT, horizon=HORIZON, batch=64, max_epochs=50, chunk=512)
    training = len(fs.positions(small, "training", CONTEXT, HORIZON))
    plan = schedule.schedule(training, config)
    stop_after = plan.validations[1] + 1
    told = RecordingProgress(stop_after)
    folder = train.train(config, tmp_path, tmp_path / "runs", told)
    assert told.work == stop_after
    assert told.ends == [STOPPED]
    assert (folder / "model.onnx").exists()
    with (folder / "history.csv").open(encoding="utf-8") as file:
        rows = list(csv.reader(file))
    assert len(rows) == 1 + 2


def test_stop_before_the_first_validation(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """Asked to stop before the first validation, the run leaves only its settings and its log."""
    write()
    config = Config(dataset=NAME, context=CONTEXT, horizon=HORIZON, batch=64, max_epochs=2, chunk=512)
    told = RecordingProgress(1)
    folder = train.train(config, tmp_path, tmp_path / "runs", told)
    assert told.ends == [STOPPED]
    assert (folder / "config.json").exists()
    assert (folder / "log.txt").exists()
    assert not (folder / "model.onnx").exists()
