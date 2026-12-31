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
"""The commands through which TRX launches the training: Python as the engine.

TRX is the only interface: it runs ``python -m msfx.launcher --root <root>
<command>`` from the ``python`` folder, the root of the training data being
the one TRX finds in its class path. The answers and the progress are lines
of the protocol (``msfx.common.progress``) among ordinary lines.

- ``datasets``: lists the datasets of every kind, each with its name, its
  kind, a description, the server and the instrument of its series, the
  scheme that trains on it, if any, whether its runs need an average, and
  the settings proposed. Answers ``{"datasets": [...]}``.
- ``validate``: reads a request line from the standard input, ``{"dataset":
  ..., "kind": ..., "settings": {...}, "average": {...}}``, the average with its
  weights if the scheme needs one, null otherwise, and answers ``{"validation":
  {"problems": [...], "work": n, "positions": {...}}}``.
- ``run``: reads the same request and runs the training, telling its
  progress; then a ``stop`` line on the standard input, or its end, stops
  it.
- ``simulate``: reads its own request and runs the simple trading rules over
  a dataset of prices (``msfx.trading.run``), telling its progress and
  stopping as a run does.

A failure is a traceback on the standard error and the exit code 1.

Author: Miquel Sas
"""

import argparse
import json
import sys
from pathlib import Path
from typing import Any

from msfx import schemes
from msfx.common import paths, progress
from msfx.common.scheme import Request
from msfx.data import manifests
from msfx.trading import run as trading


def describe(manifest: dict[str, Any]) -> str:
    """Describes a dataset in a few words, from its manifest.

    Args:
        manifest: The manifest.

    Returns:
        The instrument, the time frame and the server, the bars, and the
        indicator with its period, what the manifest tells of them.
    """
    series = manifest.get("series", {})
    indicator = manifest.get("indicator", {})
    parts = []
    instrument = series.get("instrument")
    if instrument is not None:
        parts.append(f"{instrument} {series.get('timeFrame', '')} of {series.get('server', '')}")
    bars = series.get("bars")
    if bars is not None:
        parts.append(f"{bars:,} bars")
    name = indicator.get("name")
    if name is not None:
        parts.append(f"{name} {indicator.get('period', '')}")
    text = ", ".join(parts)
    return text


def datasets(root: Path) -> list[dict[str, Any]]:
    """Lists the datasets of every kind.

    Args:
        root: The root of the training data.

    Returns:
        For each dataset, in the order of the schemes, those nothing trains on
        last, then by kind and name: its name, its kind, a description, the
        server and the instrument of its series, None if not told, the scheme
        that trains on it and its settings proposed, or the reason why nothing
        can be launched on it.
    """
    entries = []
    base = root / paths.DATASETS
    if not base.is_dir():
        return entries
    for kind_folder in sorted(base.iterdir()):
        if not kind_folder.is_dir():
            continue
        for folder in sorted(kind_folder.iterdir()):
            if not (folder / manifests.NAME).is_file():
                continue
            manifest = manifests.read(folder)
            kind = manifest.get("kind")
            series = manifest.get("series", {})
            entry: dict[str, Any] = {
                "name": folder.name,
                "kind": kind_folder.name,
                "description": describe(manifest),
                "server": series.get("server"),
                "instrument": series.get("instrument"),
                "scheme": None,
                "average": False,
                "settings": [],
                "problem": None,
            }
            scheme = schemes.for_kind(kind)
            if kind != kind_folder.name:
                entry["problem"] = "the manifest does not tell the kind of the folder: export it again"
            elif scheme is None:
                entry["problem"] = f"no training scheme trains on datasets of kind {kind}"
            else:
                entry["scheme"] = scheme.name
                entry["average"] = scheme.average
                entry["settings"] = scheme.propose(manifest)
            entries.append(entry)
    entries.sort(key=lambda listed: schemes.position(listed["scheme"]))
    return entries


def _read_request() -> tuple[str, Request]:
    """Reads the request of a validation or a run, the first line of the input.

    Returns:
        The kind of the dataset, and the request.
    """
    line = sys.stdin.readline()
    content = json.loads(line)
    kind = content["kind"]
    request = Request(content["dataset"], content["settings"], content["average"])
    return kind, request


def main(arguments: list[str] | None = None) -> None:
    """Runs a command of the launcher.

    Args:
        arguments: The arguments, those of the command line if None.

    Raises:
        ValueError: If no scheme trains on the kind of the dataset requested.
    """
    parser = argparse.ArgumentParser(prog="msfx.launcher", description="The training commands launched by TRX.")
    paths.add_root_argument(parser)
    parser.add_argument("command", choices=("datasets", "validate", "run", "simulate"))
    parsed = parser.parse_args(arguments)
    root = parsed.root
    if parsed.command == "datasets":
        listed = datasets(root)
        progress.write({"datasets": listed})
        return

    if parsed.command == "simulate":
        asked = json.loads(sys.stdin.readline())
        trading.run(root, asked, progress.LauncherProgress())
        return

    kind, request = _read_request()
    scheme = schemes.for_kind(kind)
    if scheme is None:
        raise ValueError(f"no training scheme trains on datasets of kind {kind}")
    if parsed.command == "validate":
        validation = scheme.validate(root, request)
        progress.write({"validation": validation.describe()})
        return
    told = progress.LauncherProgress()
    scheme.run(root, request, told)


if __name__ == "__main__":
    main()
