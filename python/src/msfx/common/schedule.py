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
"""The schedule of a training: its batches, its validations, its latest end.

A training runs epochs of batches and validates several times per epoch; it
stops when the validation has not improved in a number of validations, the
patience, or at the most epochs. The work is counted in batches. The latest
end is the batch of the validation where the patience would run out if the
validation did not improve any more: the total work told to TRX, revised at
each validation, exact when the training stops.

Without PyTorch, so that a validation of the settings starts quickly.

Author: Miquel Sas
"""

from dataclasses import dataclass
from typing import Protocol


class Pace(Protocol):
    """The settings of a run that give its schedule, of any scheme."""

    @property
    def batch(self) -> int:
        """The positions of a training batch."""

    @property
    def max_epochs(self) -> int:
        """The most epochs."""

    @property
    def validations_per_epoch(self) -> int:
        """The validations along each epoch."""


def batch_count(positions: int, batch: int) -> int:
    """Returns the batches of an epoch.

    Args:
        positions: The training positions.
        batch: The positions of a batch.

    Returns:
        The batches, the last one maybe smaller.
    """
    count = (positions + batch - 1) // batch
    return count


def validation_points(batches: int, validations: int) -> set[int]:
    """Returns the batches of an epoch after which the model is validated.

    Args:
        batches: The batches of an epoch.
        validations: The validations per epoch.

    Returns:
        The indexes of the batches in the epoch, the last one always included.
    """
    points = {max(0, round(batches * k / validations) - 1) for k in range(1, validations + 1)}
    return points


@dataclass(frozen=True)
class Schedule:
    """The batches of a training and where it validates.

    Attributes:
        batches: The batches of an epoch.
        points: The indexes of the batches of an epoch after which the model is
            validated.
        validations: The work done at each validation of the whole training,
            in order: the batches done since the start when it happens.
    """

    batches: int
    points: frozenset[int]
    validations: tuple[int, ...]

    @property
    def most(self) -> int:
        """The work of the most epochs."""
        return self.validations[-1]

    def latest_end(self, validated: int, since_best: int, patience: int) -> int:
        """Returns the latest end of the training, in batches done.

        Args:
            validated: The validations done.
            since_best: The validations done without improvement since the best.
            patience: The validations without improvement that stop the training.

        Returns:
            The work done at the validation where the patience runs out if the
            validation does not improve any more, or at the most epochs. Before
            the first validation, which always improves, the patience counts from
            it.
        """
        if validated == 0:
            index = patience
        else:
            index = validated - 1 + patience - since_best
        last = len(self.validations) - 1
        latest = self.validations[min(index, last)]
        return latest


def schedule(positions: int, config: Pace) -> Schedule:
    """Builds the schedule of a training.

    Args:
        positions: The training positions.
        config: The settings.

    Returns:
        The schedule.
    """
    batches = batch_count(positions, config.batch)
    points = validation_points(batches, config.validations_per_epoch)
    ordered = sorted(points)
    validations = []
    for epoch in range(config.max_epochs):
        for point in ordered:
            validations.append(epoch * batches + point + 1)
    result = Schedule(batches=batches, points=frozenset(points), validations=tuple(validations))
    return result
