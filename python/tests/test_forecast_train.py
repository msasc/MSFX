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

from small_dataset import CONTEXT, HORIZON, NAME

from msfx.common import onnx
from msfx.data import curves
from msfx.forecast import train
from msfx.forecast.config import Config


def test_run_writes_its_folder(write: Callable[..., curves.Dataset], tmp_path: Path) -> None:
    """A run of two epochs writes every file, finite metrics and a checked ONNX model.

    The history has a row per validation, several per epoch.
    """
    write()
    config = Config(dataset=NAME, context=CONTEXT, horizon=HORIZON, batch=64, max_epochs=2, chunk=512)
    folder = train.train(config, datasets=tmp_path, runs=tmp_path / "runs")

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
    for period in ("validation", "test"):
        for value in metrics[period]["summary"]["model"].values():
            assert math.isfinite(value)
    with (folder / "model.json").open(encoding="utf-8") as file:
        contract = json.load(file)
    assert contract["onnxCheck"]["largestRelativeDifference"] <= onnx.TOLERANCE
    assert contract["output"]["shape"][1] == contract["tail"] + HORIZON
