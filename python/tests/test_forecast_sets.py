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
"""Tests the positions and the sets of the forecast scheme.

Author: Miquel Sas
"""

from collections.abc import Callable

import numpy as np
import pytest
from small_dataset import CONTEXT, HALF, HORIZON, SIZE, TEST_START, VALIDATION_START, spine_and_sigma

from msfx.common import paths
from msfx.data import curves
from msfx.forecast import config
from msfx.forecast import sets as fs

real_dataset = pytest.mark.skipif(
    not (paths.CURVES / config.DATASET / "manifest.json").exists(),
    reason="the dataset of the scenario is not exported",
)
"""Skips a test when the real dataset is not there."""


def test_positions_bounds(write: Callable[..., curves.Dataset]) -> None:
    """The positions run from a complete context to a final target in the period."""
    small = write()
    expected = {
        "training": (CONTEXT - 1 + HALF, VALIDATION_START - 1 - HORIZON - HALF),
        "validation": (VALIDATION_START, TEST_START - 1 - HORIZON - HALF),
        "test": (TEST_START, SIZE - 1 - HORIZON - HALF),
    }
    for name, (first, last) in expected.items():
        valid = fs.positions(small, name, CONTEXT, HORIZON)
        assert valid[0] == first, name
        assert valid[-1] == last, name
        assert len(valid) == last - first + 1, name


def test_cut_uses_only_what_is_known_at_t(write: Callable[..., curves.Dataset], arrays: dict[str, np.ndarray]) -> None:
    """The context is what the bars up to t give, and the target is the final curve.

    The curve of the context equals the spine computed with the bars up to t
    alone, so no input depends on a later bar.
    """
    small = write()
    ts = np.array([CONTEXT - 1 + HALF, 1000, SIZE - 1 - HORIZON - HALF])
    sets = fs.cut(small, ts, CONTEXT, HORIZON)
    assert sets.curve_known.shape == (3, CONTEXT)
    assert sets.target.shape == (3, HALF + HORIZON)
    bars = arrays["bars"]
    for row, t in enumerate(ts):
        spine, _ = spine_and_sigma(bars[: t + 1], HALF)
        np.testing.assert_allclose(sets.curve_known[row], spine[t - CONTEXT + 1 : t + 1], rtol=1e-6)
        np.testing.assert_array_equal(sets.target[row], arrays["spine"][t - HALF + 1 : t + HORIZON + 1, 0])
        assert sets.time[row] == arrays["time"][t]


def test_cut_refuses_positions_without_bars(write: Callable[..., curves.Dataset]) -> None:
    """A position without the bars of its context or its target is refused."""
    small = write()
    with pytest.raises(ValueError, match="lack bars"):
        fs.cut(small, CONTEXT - 2, CONTEXT, HORIZON)
    with pytest.raises(ValueError, match="lack bars"):
        fs.cut(small, SIZE - HORIZON, CONTEXT, HORIZON)


@real_dataset
def test_real_dataset_cuts() -> None:
    """The ends of each period cut with the shapes of the scenario, with no NaN."""
    real = curves.load(config.DATASET)
    for name in curves.PERIODS:
        valid = fs.positions(real, name)
        ts = np.array([valid[0], valid[-1]])
        sets = fs.cut(real, ts)
        target = real.curve_tail + config.HORIZON
        assert sets.curve_known.shape == (2, config.CONTEXT)
        assert sets.target.shape == (2, target)
        for array in (sets.curve_known, sets.target):
            assert not np.any(np.isnan(array)), name
