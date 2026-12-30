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
"""Tests of the search for the direction of the price, on made-up quotes.

Author: Miquel Sas
"""

from dataclasses import replace
from pathlib import Path

import numpy as np
import pytest
import torch

from msfx.experiments.direction import linear, network
from msfx.experiments.direction.judge import Measured, measure, rules
from msfx.experiments.direction.planted import plant
from msfx.experiments.direction.quotes import CLOSED, CURRENCIES, Quotes, read
from msfx.experiments.direction.samples import WARMUP, Samples, build, day_ends, sources, windows
from msfx.experiments.direction.stage import YEAR, moved

HORIZON = 14


@pytest.fixture(scope="module")
def quotes() -> Quotes:
    """Makes quotes of random walks, a bar every four hours, up to the closed period."""
    generator = np.random.default_rng(1)
    time = np.arange(np.datetime64("2004-01-01", "ms"), CLOSED, np.timedelta64(4, "h"))
    changes = generator.standard_normal((len(time), len(CURRENCIES))) * 0.001
    return Quotes(time=time, closes=np.exp(np.cumsum(changes, axis=0)))


@pytest.fixture(scope="module")
def samples(quotes: Quotes) -> Samples:
    """Builds the samples of the quotes."""
    return build(quotes, HORIZON)


def write_files(folder: Path, hours: dict[str, list[str]]) -> None:
    """Writes the files of the currencies, the ask two above the bid.

    Args:
        folder: The folder.
        hours: The bars of each currency.
    """
    for currency, times in hours.items():
        for side, extra in (("BID", 0), ("ASK", 2)):
            lines = ["timestamp,open,high,low,close,volume"]
            lines += [f"{time},9,9,9,{10 + index + extra},5.5" for index, time in enumerate(times)]
            (folder / f"{currency}_H01_{side}_1_2.csv").write_text("\n".join(lines), encoding="utf-8")


def test_read_gives_the_mid_of_the_common_bars_before_the_closed_period(tmp_path: Path) -> None:
    """The mid closes, on the bars of all, none of the closed period."""
    times = ["2024-12-31 21:00:00", "2024-12-31 22:00:00", "2024-12-31 23:00:00", "2025-01-01 00:00:00"]
    hours = dict.fromkeys(CURRENCIES, times)
    hours["AUDUSD"] = times[1:]
    write_files(tmp_path, hours)
    quotes = read(tmp_path)
    assert list(quotes.time) == [np.datetime64("2024-12-31T22:00", "ms"), np.datetime64("2024-12-31T23:00", "ms")]
    assert list(quotes.closes[:, 0]) == [12, 13]
    assert list(quotes.closes[:, CURRENCIES.index("AUDUSD")]) == [11, 12]


def test_read_rejects_a_missing_file(tmp_path: Path) -> None:
    """A file missing is an error, not a currency less."""
    with pytest.raises(ValueError, match="EURUSD"):
        read(tmp_path)


def test_moves_look_only_back(quotes: Quotes, samples: Samples) -> None:
    """Changing the closes after a bar changes nothing of what is seen at it."""
    position = 5000
    bar = position + WARMUP
    closes = quotes.closes.copy()
    closes[bar + 1 :] *= 1.5
    other = build(replace(quotes, closes=closes), HORIZON)
    assert np.array_equal(other.moves[: position + 1], samples.moves[: position + 1])
    assert not np.allclose(other.target[position], samples.target[position])


def test_target_is_the_change_after_the_bar(quotes: Quotes, samples: Samples) -> None:
    """The change goes from the close of the bar to that of 14 bars later."""
    position = 5000
    bar = position + WARMUP
    change = np.log(quotes.closes[bar + HORIZON] / quotes.closes[bar])
    assert np.array_equal(np.sign(samples.target[position]), np.sign(change))
    assert samples.time[position] == quotes.time[bar]
    assert samples.end[position] == quotes.time[bar + HORIZON]


def test_windows_do_not_overlap(samples: Samples) -> None:
    """No change learned reaches the test, and no test the closed period."""
    tests = windows(samples)
    assert [window.name for window in tests][0] == "2009-2010"
    assert [window.name for window in tests][-1] == "2023-2024"
    assert len(tests) == 8
    for window in tests:
        ranges = [*window.years, window.test]
        for one, following in zip(ranges, ranges[1:], strict=False):
            assert samples.end[one.stop - 1] < samples.time[following.start]
    assert samples.end[tests[-1].test.stop - 1] < CLOSED


def test_day_ends_follow_the_clock_of_new_york() -> None:
    """From 16:00 to 18:59 in New York, in winter and in summer."""
    time = np.array(["2024-01-10T20", "2024-01-10T21", "2024-07-10T20", "2024-07-10T23"], dtype="datetime64[ms]")
    assert list(day_ends(time)) == [False, True, True, False]


def test_sources_keep_the_currency_and_move_the_others(samples: Samples) -> None:
    """A control moves the other currencies and leaves the own one."""
    real, control, own = (sources(samples, 1, shift) for shift in (0, 100, None))
    moves = own.shape[1]
    assert np.array_equal(real[:, :moves], own)
    assert np.array_equal(control[:, :moves], own)
    assert np.array_equal(control[100:, moves:], real[:-100, moves:])


def test_network_sees_the_same_as_the_linear_model(samples: Samples) -> None:
    """The inputs of the network are those of the linear model, in their places."""
    device = torch.device("cpu")
    inputs = network.Inputs(samples, [0, None, 100], device)
    position, currency = 5000, 2
    seen, target = inputs.cut(torch.full((3, 1), position * len(CURRENCIES) + currency))
    moves = samples.moves.shape[2]
    for index, shift in enumerate((0, None, 100)):
        values = seen[index, 0, :-5].numpy()
        assert np.allclose(values[:moves], samples.moves[position, currency])
        others = values[moves:].reshape(5, moves)
        assert np.all(others[currency] == 0)
        others = np.delete(others, currency, axis=0).ravel()
        expected = sources(samples, currency, shift)[position, moves:] if shift is not None else 0
        assert np.allclose(others, expected)
        assert target[index, 0] == pytest.approx(samples.target[position, currency])


def test_folds_leave_every_year_out_once(samples: Samples) -> None:
    """Each seed is validated on its own years, all of them between the three."""
    window = windows(samples)[0]
    learned, validated = network.folds(window, torch.device("cpu"))
    every = torch.cat([torch.arange(year.start * 5, year.stop * 5) for year in window.years])
    assert torch.equal(torch.sort(torch.cat(validated)).values, every)
    for one, other in zip(learned, validated, strict=True):
        assert torch.equal(torch.sort(torch.cat([one, other])).values, every)


def test_a_direction_planted_is_found_and_nothing_is_not(quotes: Quotes) -> None:
    """Both models gain with a clear direction planted, and not without it."""
    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    for direction in (0.5, 0.58):
        made = plant(quotes, direction, 4, HORIZON, np.random.default_rng(0))
        assert made.direction == pytest.approx(direction, abs=0.001)
        samples = build(made.quotes, HORIZON)
        tests = windows(samples)[-2:]
        for values in (linear.forecast(samples, tests, 0), network.forecast(samples, tests, [0], device)[0]):
            outside = np.ones(len(values), dtype=bool)
            for window in tests:
                outside[window.test] = False
            assert np.all(np.isnan(values[outside]))
            measured = measure(samples, tests, values)
            if direction > 0.5:
                assert measured.interval[0] > 0
                assert measured.direction > 0.54
            else:
                assert measured.interval[0] <= 0
                assert abs(measured.gain) < 0.01


def test_measure_of_a_perfect_and_of_no_forecast(samples: Samples) -> None:
    """The gain is one if everything is known, and zero if nothing is forecast."""
    tests = windows(samples)
    perfect = measure(samples, tests, samples.target)
    assert perfect.gain == 1
    assert perfect.interval == pytest.approx((1, 1))
    assert perfect.direction == 1
    nothing = measure(samples, tests, np.zeros_like(samples.target))
    assert nothing.gain == 0
    assert np.isnan(nothing.direction)


def test_rules_need_every_condition() -> None:
    """A source is accepted only if it meets the five rules."""
    good = Measured(
        gain=0.01,
        interval=(0.002, 0.02),
        direction=0.53,
        windows={str(index): 0.01 if index < 6 else -0.01 for index in range(8)},
        currencies={name: 0.01 if name != "AUDUSD" else -0.01 for name in CURRENCIES},
        day=0.01,
        day_interval=(0.001, 0.02),
    )
    own = replace(good, gain=0.001)
    controls = [replace(good, gain=0.002), replace(good, gain=-0.001)]
    assert list(rules(good, own, controls).values()) == [True] * 5
    fewer = {**good.windows, "0": -0.01}
    cases = [
        rules(replace(good, interval=(-0.001, 0.02)), own, controls),
        rules(good, replace(own, gain=0.02), controls),
        rules(replace(good, windows=fewer), own, controls),
        rules(replace(good, day_interval=(-0.001, 0.02)), own, controls),
        rules(good, own, [*controls, replace(good, gain=0.02)]),
    ]
    for index, met in enumerate(cases):
        assert [position for position, value in enumerate(met.values()) if not value] == [index]


def test_controls_are_moved_at_least_a_year() -> None:
    """A control is never close to the real dates, going around the end either."""
    shifts = moved(130_000, 20)
    assert len(set(shifts)) == 20
    assert min(shifts) >= YEAR
    assert max(shifts) <= 130_000 - YEAR
