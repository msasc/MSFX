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
"""Tests the commands of the launcher on the small dataset, the run as TRX runs it.

Author: Miquel Sas
"""

import json
import os
import subprocess
import sys
from pathlib import Path
from typing import Any

import numpy as np
import pytest
import small_averages
import small_dataset

from msfx import launcher, schemes
from msfx.common import paths, progress
from msfx.common.scheme import Request
from msfx.data import curves, prices
from msfx.forecast import config
from msfx.forecast import scheme as scheme_module


def _write_root(root: Path, arrays: dict[str, np.ndarray]) -> None:
    """Writes the small datasets of a curve and of prices, and two that can not be trained.

    One without the kind in its manifest, one of a kind no scheme trains on.

    Args:
        root: The root.
        arrays: The arrays of the small dataset.
    """
    small_dataset.write(paths.datasets(root, curves.KIND), arrays)
    small_averages.write(paths.datasets(root, prices.KIND))

    def no_kind(changed: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        del manifest["kind"]

    small_dataset.write(paths.datasets(root, "old"), arrays, no_kind)

    def images(changed: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        manifest["kind"] = "images"

    small_dataset.write(paths.datasets(root, "images"), arrays, images)


def _values(root: Path) -> dict[str, Any]:
    """Returns the values of the settings proposed for the small dataset.

    Args:
        root: The root.

    Returns:
        The values by name.
    """
    listed = launcher.datasets(root)
    entry = next(item for item in listed if item["kind"] == curves.KIND)
    values = {setting["name"]: setting["value"] for setting in entry["settings"]}
    return values


def test_datasets_lists_every_kind(tmp_path: Path, arrays: dict[str, np.ndarray]) -> None:
    """Every dataset is listed, in the order of the schemes; only those with a scheme get settings."""
    _write_root(tmp_path, arrays)
    listed = launcher.datasets(tmp_path)
    by_kind = {entry["kind"]: entry for entry in listed}
    assert list(by_kind) == ["prices", "curves", "images", "old"]
    assert by_kind["prices"]["scheme"] == "averages"
    assert by_kind["prices"]["average"] is True
    small = by_kind["curves"]
    assert small["name"] == small_dataset.NAME
    assert small["scheme"] == "forecast"
    assert small["average"] is False
    assert small["problem"] is None
    values = {setting["name"]: setting["value"] for setting in small["settings"]}
    assert values["context_factor"] == config.CONTEXT_FACTOR
    assert values["horizon_factor"] == config.HORIZON_FACTOR
    assert "context" not in values
    assert by_kind["images"]["scheme"] is None
    assert "no training scheme" in by_kind["images"]["problem"]
    assert "export it again" in by_kind["old"]["problem"]


def test_validate_gives_the_work(tmp_path: Path, arrays: dict[str, np.ndarray]) -> None:
    """The settings proposed are valid, and the work is the latest end before the first validation."""
    _write_root(tmp_path, arrays)
    values = _values(tmp_path)
    scheme = schemes.for_kind(curves.KIND)
    assert scheme is not None
    validation = scheme.validate(tmp_path, Request(small_dataset.NAME, values))
    assert validation.problems == []
    assert validation.work > 0
    assert validation.positions["training"] > 0


def test_validate_turns_the_factors_into_bars(tmp_path: Path, arrays: dict[str, np.ndarray]) -> None:
    """The factors are turned into bars with the width of the curve of the dataset, half up."""
    _write_root(tmp_path, arrays)
    values = dict(_values(tmp_path), context_factor=2.5, horizon_factor=0.25)
    folder = paths.datasets(tmp_path, curves.KIND)
    data = curves.load(small_dataset.NAME, folder)
    built = scheme_module.to_config(small_dataset.NAME, data.width, values)
    assert built.context == 153
    assert built.horizon == 15
    assert built.context_factor == 2.5


def test_validate_reports_problems(tmp_path: Path, arrays: dict[str, np.ndarray]) -> None:
    """Wrong values and a context shorter than the tail are told in plain words."""
    _write_root(tmp_path, arrays)
    values = _values(tmp_path)
    scheme = schemes.for_kind(curves.KIND)
    assert scheme is not None
    wrong = dict(values, batch=0, learning_rate=0.0, patience=2.5, horizon_factor=0.0)
    validation = scheme.validate(tmp_path, Request(small_dataset.NAME, wrong))
    assert len(validation.problems) == 4
    assert validation.work == 0
    short = dict(values, context_factor=0.4)
    validation = scheme.validate(tmp_path, Request(small_dataset.NAME, short))
    assert any("Context factor: 24 bars, at least 30" in problem for problem in validation.problems)
    none = dict(values, horizon_factor=0.005)
    validation = scheme.validate(tmp_path, Request(small_dataset.NAME, none))
    assert any("Horizon factor" in problem for problem in validation.problems)


def _read_protocol(process: subprocess.Popen[str], until: str | None) -> list[dict[str, Any]]:
    """Reads the lines of the protocol of a process, up to a key or the end.

    Args:
        process: The process.
        until: The key of the line to stop at, or None to read to the end.

    Returns:
        The lines of the protocol read.
    """
    assert process.stdout is not None
    lines = []
    for line in process.stdout:
        if not line.startswith(progress.PREFIX):
            continue
        content = json.loads(line[len(progress.PREFIX) :])
        lines.append(content)
        if until is not None and until in content and "validation skill" in str(content[until]):
            break
    return lines


@pytest.mark.parametrize("by_end", [False, True])
def test_run_stops_when_asked(tmp_path: Path, arrays: dict[str, np.ndarray], by_end: bool) -> None:
    """A run launched as TRX does it stops by a stop line or by the end of its input.

    It tells its folder and its total first, its progress after, and ends
    stopped, with its best version exported.
    """
    _write_root(tmp_path, arrays)
    values = dict(_values(tmp_path), max_epochs=1000, patience=1000)
    request = {"dataset": small_dataset.NAME, "kind": curves.KIND, "settings": values, "average": None}
    environment = dict(os.environ, PYTHONIOENCODING="utf-8", PYTHONUNBUFFERED="1")
    command = [sys.executable, "-m", "msfx.launcher", "--root", str(tmp_path), "run"]
    with subprocess.Popen(
        command,
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        encoding="utf-8",
        env=environment,
    ) as process:
        assert process.stdin is not None
        process.stdin.write(json.dumps(request) + "\n")
        process.stdin.flush()
        first = _read_protocol(process, "message")
        if by_end:
            process.stdin.close()
        else:
            process.stdin.write(f"{progress.STOP}\n")
            process.stdin.flush()
        rest = _read_protocol(process, None)
        code = process.wait(timeout=120)
    assert code == 0
    assert "run" in first[0]
    assert "total" in first[1]
    assert rest[-1] == {"end": progress.STOPPED}
    folder = Path(first[0]["run"])
    assert (folder / "model.onnx").exists()
