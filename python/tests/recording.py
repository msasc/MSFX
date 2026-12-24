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
"""A progress that records what a run tells, for the tests of the trainings.

Author: Miquel Sas
"""

from pathlib import Path

from msfx.common.progress import Progress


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
