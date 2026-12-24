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
"""Tests the commands of the launcher on a small dataset, the run as TRX runs it.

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

from msfx import launcher, schemes
from msfx.common import paths, progress
from msfx.common.scheme import Request
from msfx.data import prices


def _write_root(root: Path) -> None:
    """Writes a small dataset of prices in a root, and two that can not be trained.

    One without the kind in its manifest, one of a kind no scheme trains on.

    Args:
        root: The root.
    """
    small_averages.write(paths.datasets(root, prices.KIND))

    def no_kind(changed: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        del manifest["kind"]

    small_averages.write(paths.datasets(root, "old"), change=no_kind)

    def images(changed: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        manifest["kind"] = "images"

    small_averages.write(paths.datasets(root, "images"), change=images)


def _values(root: Path) -> dict[str, Any]:
    """Returns the values of the settings proposed for the small dataset.

    Args:
        root: The root.

    Returns:
        The values by name.
    """
    listed = launcher.datasets(root)
    entry = next(item for item in listed if item["kind"] == prices.KIND)
    values = {setting["name"]: setting["value"] for setting in entry["settings"]}
    return values


def test_datasets_lists_every_kind(tmp_path: Path) -> None:
    """Every dataset is listed, those with a scheme first; only they get settings."""
    _write_root(tmp_path)
    listed = launcher.datasets(tmp_path)
    by_kind = {entry["kind"]: entry for entry in listed}
    assert list(by_kind) == ["prices", "images", "old"]
    small = by_kind["prices"]
    assert small["name"] == small_averages.NAME
    assert small["scheme"] == "averages"
    assert small["average"] is True
    assert small["problem"] is None
    assert len(small["settings"]) > 0
    assert by_kind["images"]["scheme"] is None
    assert by_kind["images"]["settings"] == []
    assert "no training scheme" in by_kind["images"]["problem"]
    assert "export it again" in by_kind["old"]["problem"]


def test_validate_gives_the_work(tmp_path: Path) -> None:
    """The settings proposed are valid, and the work is the latest end before the first validation."""
    _write_root(tmp_path)
    values = _values(tmp_path)
    scheme = schemes.for_kind(prices.KIND)
    assert scheme is not None
    average = small_averages.request_of(small_averages.WMA)
    validation = scheme.validate(tmp_path, Request(small_averages.NAME, values, average))
    assert validation.problems == []
    assert validation.work > 0
    assert validation.positions["training"] > 0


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
        if until is not None and until in content and ", validation " in str(content[until]):
            break
    return lines


@pytest.mark.parametrize("by_end", [False, True])
def test_run_stops_when_asked(tmp_path: Path, by_end: bool) -> None:
    """A run launched as TRX does it stops by a stop line or by the end of its input.

    It tells its folder and its total first, its progress after, and ends
    stopped, with its best version exported.
    """
    _write_root(tmp_path)
    values = dict(_values(tmp_path), max_epochs=1000, patience=1000)
    average = small_averages.request_of(small_averages.WMA)
    request = {"dataset": small_averages.NAME, "kind": prices.KIND, "settings": values, "average": average}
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
