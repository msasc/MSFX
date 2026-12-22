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
"""The progress of a run, told to whoever launched it, and its stop.

A run tells its progress through a ``Progress``: the folder of the run, its
total work, the work done, a message and its end, and asks it whether to
stop. Run by hand, the progress is silent and never stops. Launched by TRX
(``msfx.launcher``), it is a ``LauncherProgress``: each notification is a
line on the standard output, the prefix ``@msfx`` and a JSON object, among
the ordinary lines of the report, which TRX shows in its console; and a
``stop`` line on the standard input, or its end when TRX ends, asks the run
to stop.

The work is counted in the units of the scheme, the training batches for
the forecast. The total is the latest the run can end, revised while it
runs: a run that stops when its validation does not improve knows only at
the end when that is.

Author: Miquel Sas
"""

import json
import sys
import threading
from pathlib import Path
from typing import Any, TextIO

PREFIX = "@msfx "
"""The start of a line of the protocol, followed by a JSON object."""
STOP = "stop"
"""The line of the standard input that asks the run to stop."""
SUCCEEDED = "succeeded"
"""The end of a run that ended by itself."""
STOPPED = "stopped"
"""The end of a run that stopped because it was asked to."""


def write(content: dict[str, Any], stream: TextIO | None = None) -> None:
    """Writes a line of the protocol.

    Args:
        content: The content of the line.
        stream: The stream, the standard output if None.
    """
    target = sys.stdout if stream is None else stream
    text = json.dumps(content)
    print(f"{PREFIX}{text}", file=target, flush=True)


class Progress:
    """The progress of a run launched by hand: silent, and it never stops."""

    def run(self, folder: Path) -> None:
        """Tells the folder of the run, once it is created.

        Args:
            folder: The folder.
        """

    def total(self, work: int) -> None:
        """Tells the total work, the latest the run can end, or its revision.

        Args:
            work: The total work.
        """

    def done(self, work: int) -> None:
        """Tells the work done since the start.

        Args:
            work: The work done.
        """

    def message(self, text: str) -> None:
        """Tells what the run is doing.

        Args:
            text: The message.
        """

    def end(self, outcome: str) -> None:
        """Tells how the run ended, succeeded or stopped.

        Args:
            outcome: The end, ``SUCCEEDED`` or ``STOPPED``.
        """

    def stop_requested(self) -> bool:
        """Tells whether the run has been asked to stop.

        Returns:
            Never for a run launched by hand.
        """
        return False


class LauncherProgress(Progress):
    """The progress of a run launched by TRX, on the standard streams.

    A thread reads the standard input: a ``stop`` line, or the end of the
    input, asks the run to stop. The run checks it at each unit of its work.
    """

    def __init__(self, output: TextIO | None = None, source: TextIO | None = None) -> None:
        """Creates the progress and starts reading the stop.

        Args:
            output: The stream of the lines of the protocol, the standard output
                if None.
            source: The stream of the stop, the standard input if None.
        """
        self._output = sys.stdout if output is None else output
        self._source = sys.stdin if source is None else source
        self._stop = threading.Event()
        reader = threading.Thread(target=self._read_stop, name="stop-reader", daemon=True)
        reader.start()

    def _read_stop(self) -> None:
        """Waits for a stop line or the end of the input, and sets the stop."""
        for line in self._source:
            if line.strip() == STOP:
                break
        self._stop.set()

    def run(self, folder: Path) -> None:
        """Tells the folder of the run.

        Args:
            folder: The folder.
        """
        write({"run": str(folder)}, self._output)

    def total(self, work: int) -> None:
        """Tells the total work.

        Args:
            work: The total work.
        """
        write({"total": work}, self._output)

    def done(self, work: int) -> None:
        """Tells the work done since the start.

        Args:
            work: The work done.
        """
        write({"done": work}, self._output)

    def message(self, text: str) -> None:
        """Tells what the run is doing.

        Args:
            text: The message.
        """
        write({"message": text}, self._output)

    def end(self, outcome: str) -> None:
        """Tells how the run ended.

        Args:
            outcome: The end, ``SUCCEEDED`` or ``STOPPED``.
        """
        write({"end": outcome}, self._output)

    def stop_requested(self) -> bool:
        """Tells whether the run has been asked to stop.

        Returns:
            True once a stop line or the end of the input was read.
        """
        stopped = self._stop.is_set()
        return stopped
