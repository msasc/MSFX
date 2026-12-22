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
"""Tests the reading and the checks of the datasets of a curve.

On the small dataset of the tests, and on the real one when the root of the
training data is given with ``--root`` and the dataset is there,
whose values are checked against the spine computed from its definition
(``small_dataset``).

Author: Miquel Sas
"""

from collections.abc import Callable
from typing import Any

import numpy as np
import pytest
from small_dataset import HALF, SIZE, TAIL, TEST_START, VALIDATION_START, Change, known_at, spine_and_sigma

from msfx.data import curves


def test_load_maps_the_arrays(write: Callable[..., curves.Dataset]) -> None:
    """The arrays are mapped with the sizes and the cut of the manifest."""
    small = write()
    assert small.size == SIZE
    assert small.half_width == HALF
    assert small.sigma_tail == TAIL
    assert small.sigma_from == TAIL
    assert small.curve_tail == HALF
    assert small.curve_from == HALF
    assert small.period("validation") == curves.Period("validation", VALIDATION_START, TEST_START)
    assert isinstance(small.prov_sigma, np.memmap)


def test_load_refuses_another_format(write: Callable[..., curves.Dataset]) -> None:
    """A format this module does not read is refused."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        manifest["format"] = curves.FORMAT + 1

    with pytest.raises(ValueError, match="format"):
        write(change)


def test_load_refuses_another_kind(write: Callable[..., curves.Dataset]) -> None:
    """A manifest without the kind of a curve, as before the kind was written, is refused."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        del manifest["kind"]

    with pytest.raises(ValueError, match="kind"):
        write(change)


def test_load_refuses_a_wrong_shape(write: Callable[..., curves.Dataset]) -> None:
    """An array whose shape is not the one of the manifest is refused."""

    def change(arrays: dict[str, np.ndarray], manifest: dict[str, Any]) -> None:
        arrays["prov_spine"] = arrays["prov_spine"][:, 1:]

    with pytest.raises(ValueError, match="prov_spine"):
        write(change)


def test_check_passes(write: Callable[..., curves.Dataset]) -> None:
    """A coherent dataset has no problems."""
    small = write()
    assert curves.check(small) == []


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
def test_check_reports_problems(write: Callable[..., curves.Dataset], change: Change, problem: str) -> None:
    """A problem put in on purpose is reported."""
    small = write(change)
    problems = curves.check(small)
    assert any(problem in text for text in problems), problems


def test_real_dataset_checks(real: curves.Dataset) -> None:
    """The dataset of the scenario has no problems."""
    assert curves.check(real) == []


def test_real_dataset_matches_the_definition(real: curves.Dataset) -> None:
    """The values exported by Java match the spine computed here from its definition."""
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
