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
"""Tests the reading, the checks and the cutting of the training datasets.

On the small dataset of the tests, and on the real one when it is there,
whose values are checked against the spine computed from its definition
(``small_dataset``).

Author: Miquel Sas
"""

from collections.abc import Callable
from typing import Any

import numpy as np
import pytest
from small_dataset import (
    CONTEXT,
    HALF,
    HORIZON,
    SIZE,
    TAIL,
    TEST_START,
    VALIDATION_START,
    Change,
    known_at,
    spine_and_sigma,
)

from msfx import dataset as ds
from msfx import scenario

real_dataset = pytest.mark.skipif(
    not (scenario.DATASETS / scenario.DATASET / "manifest.json").exists(),
    reason="the dataset of the scenario is not exported",
)
"""Skips a test when the real dataset is not there."""


def test_load_maps_the_arrays(write: Callable[..., ds.Dataset]) -> None:
    """The arrays are mapped with the sizes and the cut of the manifest."""
    small = write()
    assert small.size == SIZE
    assert small.half_width == HALF
    assert small.sigma_tail == TAIL
    assert small.sigma_from == TAIL
    assert small.period("validation") == ds.Period("validation", VALIDATION_START, TEST_START)
    assert isinstance(small.prov_sigma, np.memmap)


def test_load_refuses_another_format(write: Callable[..., ds.Dataset]) -> None:
    """A format this module does not read is refused."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        manifest["format"] = ds.FORMAT + 1

    with pytest.raises(ValueError, match="format"):
        write(change)


def test_load_refuses_a_wrong_shape(write: Callable[..., ds.Dataset]) -> None:
    """An array whose shape is not the one of the manifest is refused."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        arrays["prov_spine"] = arrays["prov_spine"][:, 1:]

    with pytest.raises(ValueError, match="prov_spine"):
        write(change)


def test_check_passes(write: Callable[..., ds.Dataset]) -> None:
    """A coherent dataset has no problems."""
    small = write()
    assert ds.check(small) == []


def _swap_times(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
    """Swaps two times, so they no longer increase."""
    arrays["time"][[10, 11]] = arrays["time"][[11, 10]]


def _low_above_open(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
    """Puts a low above the open of its bar."""
    arrays["bars"][20, 2] = arrays["bars"][20, 0] + 0.01


def _nan_in_provisional(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
    """Puts a NaN in the provisional sigma of a bar that exists."""
    arrays["prov_sigma"][500, 3] = np.nan


def _reversed_provisional(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
    """Reverses the order of the provisional spine, newest first."""
    arrays["prov_spine"][HALF:] = arrays["prov_spine"][HALF:, ::-1]


def _shifted_cut(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
    """Starts the validation one bar late."""
    manifest["cut"]["training"]["toIndex"] += 1
    manifest["cut"]["validation"]["fromIndex"] += 1


@pytest.mark.parametrize(
    ("change", "problem"),
    [
        (_swap_times, "times"),
        (_low_above_open, "low"),
        (_nan_in_provisional, "provisional sigma"),
        (_reversed_provisional, "oldest provisional spine"),
        (_shifted_cut, "validation"),
    ],
)
def test_check_reports_problems(write: Callable[..., ds.Dataset], change: Change, problem: str) -> None:
    """A problem put in on purpose is reported."""
    small = write(change)
    problems = ds.check(small)
    assert any(problem in text for text in problems), problems


def test_positions_bounds(write: Callable[..., ds.Dataset]) -> None:
    """The positions run from a complete context to a final target in the period."""
    small = write()
    expected = {
        "training": (CONTEXT - 1 + HALF, VALIDATION_START - 1 - HORIZON - HALF),
        "validation": (VALIDATION_START, TEST_START - 1 - HORIZON - HALF),
        "test": (TEST_START, SIZE - 1 - HORIZON - HALF),
    }
    for name, (first, last) in expected.items():
        valid = ds.positions(small, name, CONTEXT, HORIZON)
        assert valid[0] == first, name
        assert valid[-1] == last, name
        assert len(valid) == last - first + 1, name


def test_cut_uses_only_what_is_known_at_t(write: Callable[..., ds.Dataset], arrays: dict[str, np.ndarray]) -> None:
    """The context is what the bars up to t give, and the target is the final curve.

    The curve of the context equals the spine computed with the bars up to t
    alone, so no input depends on a later bar.
    """
    small = write()
    ts = np.array([CONTEXT - 1 + HALF, 1000, SIZE - 1 - HORIZON - HALF])
    sets = ds.cut(small, ts, CONTEXT, HORIZON)
    assert sets.curve_known.shape == (3, CONTEXT)
    assert sets.target.shape == (3, HALF + HORIZON)
    bars = arrays["bars"]
    for row, t in enumerate(ts):
        spine, _ = spine_and_sigma(bars[: t + 1], HALF)
        np.testing.assert_allclose(sets.curve_known[row], spine[t - CONTEXT + 1 : t + 1], rtol=1e-6)
        np.testing.assert_array_equal(sets.target[row], arrays["spine"][t - HALF + 1 : t + HORIZON + 1, 0])
        assert sets.time[row] == arrays["time"][t]


def test_cut_refuses_positions_without_bars(write: Callable[..., ds.Dataset]) -> None:
    """A position without the bars of its context or its target is refused."""
    small = write()
    with pytest.raises(ValueError, match="lack bars"):
        ds.cut(small, CONTEXT - 2, CONTEXT, HORIZON)
    with pytest.raises(ValueError, match="lack bars"):
        ds.cut(small, SIZE - HORIZON, CONTEXT, HORIZON)


@real_dataset
def test_real_dataset_checks() -> None:
    """The dataset of the scenario has no problems."""
    real = ds.load()
    assert ds.check(real) == []


@real_dataset
def test_real_dataset_cuts() -> None:
    """The ends of each period cut with the shapes of the scenario, with no NaN."""
    real = ds.load()
    for name in ds.PERIODS:
        valid = ds.positions(real, name)
        ts = np.array([valid[0], valid[-1]])
        sets = ds.cut(real, ts)
        target = real.curve_tail + scenario.HORIZON
        assert sets.curve_known.shape == (2, scenario.CONTEXT)
        assert sets.target.shape == (2, target)
        for array in (sets.curve_known, sets.target):
            assert not np.any(np.isnan(array)), name


@real_dataset
def test_real_dataset_matches_the_definition() -> None:
    """The values exported by Java match the spine computed here from its definition."""
    real = ds.load()
    half = real.half_width
    bars = np.asarray(real.bars)
    spine, sigma = spine_and_sigma(bars, half)
    np.testing.assert_allclose(real.spine[:, 0], spine, rtol=0, atol=1e-9)
    np.testing.assert_allclose(real.spine[:, 1], sigma, rtol=0, atol=1e-9)
    ts = np.linspace(0, real.size - 1, 25).astype(int)
    for t in ts:
        known_spine, known_sigma = known_at(bars, t, half)
        np.testing.assert_allclose(real.prov_spine[t], known_spine, rtol=1e-6, err_msg=f"spine at {t}")
        np.testing.assert_allclose(real.prov_sigma[t], known_sigma, rtol=1e-5, err_msg=f"sigma at {t}")
