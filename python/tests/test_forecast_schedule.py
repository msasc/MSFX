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
"""Tests the schedule of a training and its latest end.

Author: Miquel Sas
"""

from msfx.forecast import schedule
from msfx.forecast.config import Config


def test_schedule_counts_the_validations() -> None:
    """The validations fall after the batches of their points, epoch after epoch."""
    config = Config(batch=10, max_epochs=3, validations_per_epoch=4, patience=2)
    plan = schedule.schedule(100, config)
    assert plan.batches == 10
    assert sorted(plan.points) == [1, 4, 7, 9]
    assert plan.validations[:5] == (2, 5, 8, 10, 12)
    assert len(plan.validations) == 12
    assert plan.most == 30


def test_latest_end_follows_the_patience() -> None:
    """The latest end moves with each improvement and is exact when the patience runs out."""
    config = Config(batch=10, max_epochs=3, validations_per_epoch=4, patience=2)
    plan = schedule.schedule(100, config)
    # Before the first validation, which always improves, two more validations.
    assert plan.latest_end(0, 0, 2) == plan.validations[2]
    # Improved at the first: two more from it.
    assert plan.latest_end(1, 0, 2) == plan.validations[2]
    # Not improved at the second: the end stays.
    assert plan.latest_end(2, 1, 2) == plan.validations[2]
    # Not improved at the third: the patience is out, the end is now.
    assert plan.latest_end(3, 2, 2) == plan.validations[2]
    # Improved at the fourth: two more from it.
    assert plan.latest_end(4, 0, 2) == plan.validations[5]


def test_latest_end_stops_at_the_most_epochs() -> None:
    """The latest end is never beyond the most epochs."""
    config = Config(batch=10, max_epochs=1, validations_per_epoch=4, patience=12)
    plan = schedule.schedule(100, config)
    assert plan.latest_end(0, 0, 12) == plan.most
    assert plan.latest_end(3, 0, 12) == plan.most
