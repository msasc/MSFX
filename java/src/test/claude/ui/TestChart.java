/*
 * Copyright (c) 2026 Miquel Sas
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package test.claude.ui;

import static test.claude.Check.*;

import java.time.LocalDateTime;
import java.util.List;

import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.PriceScale;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.Ticks;
import msfx.lib.ui.chart.TimeScale;
import msfx.lib.ui.chart.TimeTicks;
import msfx.lib.util.Dates;
import test.claude.Check;

/**
 * Tests the parts of the chart without JavaFX: {@link Slots}, {@link Bars},
 * {@link TimeScale} and {@link PriceScale}. The drawing is tried in TRXApp.
 *
 * @author Miquel Sas
 */
public class TestChart {

	/**
	 * One hour, in milliseconds.
	 */
	private static final long HOUR = 60L * 60 * 1000;
	/**
	 * One week, in milliseconds.
	 */
	private static final long WEEK = 7L * 24 * HOUR;

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestChart");
		slots();
		bars();
		timeScale();
		priceScale();
		ticks();
		timeTicks();
	}

	/**
	 * Checks the labels of the time axis.
	 */
	private static void timeTicks() {
		section("Time ticks");
		long minutes5 = 5 * 60 * 1000L;
		long day = 24 * HOUR;
		StringBuilder kinds = new StringBuilder();
		kinds.append(TimeTicks.kindOf(minutes5));
		kinds.append(" ");
		kinds.append(TimeTicks.kindOf(day));
		kinds.append(" ");
		kinds.append(TimeTicks.kindOf(WEEK));
		equal("Kinds by the period", kinds.toString(), "INTRADAY DAILY WEEKLY");

		long first = Slots.slotOf(millis("2026-12-11T09:50"), minutes5);
		long last = Slots.slotOf(millis("2026-12-11T12:10"), minutes5);
		List<TimeTicks.Tick> ticks = TimeTicks.ticks(first, last, minutes5, 6, 70);
		equal("Intraday, hourly labels, the day on the first one", ticks(ticks),
				"12/11 10:00 ; 11:00 ; 12:00");

		first = Slots.slotOf(millis("2026-09-30T10:00"), HOUR);
		last = Slots.slotOf(millis("2026-10-01T14:00"), HOUR);
		ticks = TimeTicks.ticks(first, last, HOUR, 6, 70);
		equal("Intraday, 12 hours, the year on the first day of a quarter", ticks(ticks),
				"09/30 12:00 ; 26/10/01 00:00 ; 12:00");

		first = Slots.slotOf(millis("2026-01-15T00:00"), day);
		last = Slots.slotOf(millis("2026-05-15T00:00"), day);
		ticks = TimeTicks.ticks(first, last, day, 3, 70);
		equal("Daily, monthly labels", ticks(ticks), "02/01 ; 03/01 ; 26/04/01 ; 05/01");

		first = Slots.slotOf(millis("2025-11-03T00:00"), WEEK);
		last = Slots.slotOf(millis("2026-07-27T00:00"), WEEK);
		ticks = TimeTicks.ticks(first, last, WEEK, 6, 70);
		equal("Weekly, quarterly labels of year and month", ticks(ticks), "26/01 ; 26/04 ; 26/07");
		long firstTickSlot = ticks.get(0).slot();
		equal("Weekly, at the first week starting in the month", time(Slots.timeOf(firstTickSlot, WEEK)),
				"2026-01-05T00:00");

		long slot = Slots.slotOf(millis("2026-12-11T21:00"), HOUR);
		equal("Mouse label, intraday", String.join(" ", TimeTicks.cursorLines(slot, HOUR)), "26/12/11 21:00");
		long daySlot = Slots.slotOf(millis("2026-12-11T00:00"), day);
		equal("Mouse label, daily", String.join(" ", TimeTicks.cursorLines(daySlot, day)), "26/12/11");
	}

	/**
	 * @param ticks Labels of the time axis.
	 * @return Their texts, the date and the time of each, separated by " ; ".
	 */
	private static String ticks(List<TimeTicks.Tick> ticks) {
		StringBuilder b = new StringBuilder();
		for (TimeTicks.Tick tick : ticks) {
			if (!b.isEmpty()) {
				b.append(" ; ");
			}
			StringBuilder one = new StringBuilder();
			one.append(tick.date());
			if (!tick.date().isEmpty() && !tick.time().isEmpty()) {
				one.append(" ");
			}
			one.append(tick.time());
			b.append(one);
		}
		return b.toString();
	}

	/**
	 * Checks the values of the labels of an axis.
	 */
	private static void ticks() {
		section("Ticks");
		equal("Step of 1 in ten parts", String.valueOf(Ticks.step(1, 10)), "0.1");
		equal("Raw step 2.3 rounded to 2.5", String.valueOf(Ticks.step(23, 10)), "2.5");
		equal("Raw step 1.4 rounded to 2", String.valueOf(Ticks.step(14, 10)), "2.0");
		equal("Raw step 0.00734 rounded to 0.01", String.valueOf(Ticks.step(0.0734, 10)), "0.01");
		equal("Decimals of 0.25", String.valueOf(Ticks.decimals(0.25)), "2");
		equal("Decimals of 0.01", String.valueOf(Ticks.decimals(0.01)), "2");
		equal("Decimals of 500", String.valueOf(Ticks.decimals(500)), "0");
		List<Double> values = Ticks.values(1.0832, 1.0875, 0.001);
		StringBuilder labels = new StringBuilder();
		for (double value : values) {
			if (!labels.isEmpty()) {
				labels.append(" ");
			}
			labels.append(Ticks.format(value, 3));
		}
		equal("Multiples of the step within the range", labels.toString(), "1.084 1.085 1.086 1.087");
		equal("Format without decimals", Ticks.format(25000, 0), "25000");
		equal("Format rounds the binary error", Ticks.format(0.1 + 0.2, 1), "0.3");
	}

	/**
	 * Checks the slots of the time axis.
	 */
	private static void slots() {
		section("Slots");
		equal("The origin is a Monday at midnight", time(Slots.ORIGIN), "1970-01-05T00:00");
		long barTime = millis("2026-12-11T21:00");
		long slot = Slots.slotOf(barTime, HOUR);
		equal("Hourly slot and back to its time", time(Slots.timeOf(slot, HOUR)), "2026-12-11T21:00");
		long inside = millis("2026-12-11T21:30");
		equal("A time inside a slot falls in it", String.valueOf(Slots.slotOf(inside, HOUR)), String.valueOf(slot));
		long thursday = millis("2026-12-10T12:00");
		long week = Slots.slotOf(thursday, WEEK);
		equal("Weekly slots start on Mondays", time(Slots.timeOf(week, WEEK)), "2026-12-07T00:00");
		equal("The epoch, before the origin", String.valueOf(Slots.slotOf(0, HOUR)), "-96");
		long beforeEpoch = millis("1969-12-31T23:30");
		equal("Half an hour before the epoch, floored", String.valueOf(Slots.slotOf(beforeEpoch, HOUR)), "-97");
	}

	/**
	 * Checks the bars of a range of slots.
	 */
	private static void bars() {
		section("Bars");
		long first = Slots.slotOf(millis("2026-12-11T10:00"), HOUR);
		Bars bars = new Bars(HOUR, first, 3);
		equal("Size", String.valueOf(bars.size()), "3");
		equal("From time, the start of the first slot", time(bars.getFromTime()), "2026-12-11T10:00");
		equal("To time, the start of the slot after the last", time(bars.getToTime()), "2026-12-11T13:00");
		equal("Created empty", String.valueOf(bars.isEmpty(0) && bars.isEmpty(1) && bars.isEmpty(2)), "true");
		bars.set(millis("2026-12-11T11:00"), 1.1, 1.3, 1.0, 1.2);
		equal("Bar set in its slot", String.valueOf(bars.isEmpty(1)), "false");
		StringBuilder values = new StringBuilder();
		values.append(bars.getOpen(1));
		values.append(" ");
		values.append(bars.getHigh(1));
		values.append(" ");
		values.append(bars.getLow(1));
		values.append(" ");
		values.append(bars.getClose(1));
		equal("Open, high, low and close", values.toString(), "1.1 1.3 1.0 1.2");
		equal("The other slots stay empty", String.valueOf(bars.isEmpty(0) && bars.isEmpty(2)), "true");
		long before = millis("2026-12-11T09:00");
		error("A time before the range", IllegalArgumentException.class, () -> bars.set(before, 1, 1, 1, 1));
		long after = millis("2026-12-11T13:00");
		error("A time after the range", IllegalArgumentException.class, () -> bars.set(after, 1, 1, 1, 1));
		error("A period not positive", IllegalArgumentException.class, () -> new Bars(0, 0, 1));
	}

	/**
	 * Checks the time scale.
	 */
	private static void timeScale() {
		section("Time scale");
		TimeScale unknown = new TimeScale();
		unknown.setWidth(600);
		unknown.zoom(0.000001, 0);
		equal("Zoom out, series not known: ten slots per pixel", String.valueOf(unknown.getSlotWidth()), "0.1");

		// A width of 600 keeps 12 pixels at each side, a plot band from 12 to 588
		// of 96 slots of 6 pixels; the series has slots 0 to 999.
		TimeScale scale = new TimeScale();
		scale.setWidth(600);
		scale.setSeries(0, 999);
		StringBuilder band = new StringBuilder();
		band.append(scale.getPlotLeft());
		band.append(" ");
		band.append(scale.getPlotRight());
		equal("Plot band", band.toString(), "12.0 588.0");
		scale.showLast();
		equal("Last bar at the right of the band: first visible slot", String.valueOf(scale.getFirstVisibleSlot()),
				"904");
		equal("Last visible slot", String.valueOf(scale.getLastVisibleSlot()), "1000");
		equal("End of the last bar at the right edge of the band", String.valueOf(scale.toX(1000)), "588.0");
		scale.pan(60);
		equal("A drag to the right shows earlier slots", String.valueOf(scale.getFirstVisibleSlot()), "894");
		equal("The left edge of the band is the first visible slot", String.valueOf(scale.toSlot(12)), "894.0");
		scale.pan(-600);
		equal("The pan stops at the right edge of the band", String.valueOf(scale.toX(1000)), "588.0");
		scale.pan(100000);
		equal("The pan stops at the left edge of the band", String.valueOf(scale.toX(0)), "12.0");
		scale.pan(-100000);
		equal("Visible fraction, 96 slots of 1000", rounded(scale.getVisibleFraction()), "0.096");
		equal("Position at the end of the series", rounded(scale.getPosition()), "1.0");
		scale.setPosition(0);
		equal("Position 0, the first bar at the left edge of the band", String.valueOf(scale.toX(0)), "12.0");
		scale.setPosition(0.5);
		equal("Position 0.5, halfway", String.valueOf(scale.getFirstVisibleSlot()), "452");
		equal("Position read back", rounded(scale.getPosition()), "0.5");
		scale.setPosition(1);
		scale.zoom(2, 300);
		equal("Zoom in doubles the slot width", String.valueOf(scale.getSlotWidth()), "12.0");
		equal("The slot under the mouse stays", String.valueOf(scale.toSlot(300)), "952.0");
		scale.zoom(1000, 0);
		equal("Zoom in up to the largest slot width", String.valueOf(scale.getSlotWidth()), "60.0");
		scale.zoom(0.000001, 300);
		equal("Zoom out until the whole series fits", String.valueOf(scale.getSlotWidth()), "0.576");
		long left = Math.round(scale.toX(0));
		long right = Math.round(scale.toX(1000));
		StringBuilder fitted = new StringBuilder();
		fitted.append(left);
		fitted.append(" ");
		fitted.append(right);
		equal("Fully zoomed out, the series fills the band", fitted.toString(), "12 588");
		equal("Fully zoomed out, all of it visible", rounded(scale.getVisibleFraction()), "1.0");
		equal("Fully zoomed out, the position is the end", rounded(scale.getPosition()), "1.0");
		scale.setSeries(0, 4);
		equal("A short series never limits beyond the largest width", String.valueOf(scale.getMinSlotWidth()),
				"60.0");
	}

	/**
	 * Checks the price scale.
	 */
	private static void priceScale() {
		section("Price scale");
		PriceScale scale = new PriceScale();
		equal("Logarithmic by default", String.valueOf(scale.getType()), "LOGARITHMIC");

		// A height of 200 keeps 10 pixels at the top and at the bottom.
		scale.setType(PriceScale.Type.LINEAR);
		scale.setHeight(200);
		scale.setRange(100, 200);
		equal("Highest price at the top space", String.valueOf(scale.toY(200)), "10.0");
		equal("Lowest price at the bottom space", String.valueOf(scale.toY(100)), "190.0");
		equal("Middle", String.valueOf(scale.toY(150)), "100.0");
		equal("Price of the middle", String.valueOf(scale.toPrice(100)), "150.0");
		equal("Price of the top space", String.valueOf(scale.toPrice(10)), "200.0");
		scale.setRange(50, 50);
		boolean widened = scale.getMinimum() < 50 && scale.getMaximum() > 50;
		equal("A single price is widened around it", String.valueOf(widened), "true");

		// Logarithmic, from 10 to 1000: 100 is in the middle.
		PriceScale log = new PriceScale();
		log.setHeight(200);
		log.setRange(10, 1000);
		equal("Logarithmic: highest price at the top space", rounded(log.toY(1000)), "10.0");
		equal("Logarithmic: lowest price at the bottom space", rounded(log.toY(10)), "190.0");
		equal("Logarithmic: equal ratios, equal heights", rounded(log.toY(100)), "100.0");
		equal("Logarithmic: price of the middle", rounded(log.toPrice(100)), "100.0");
		error("Logarithmic: a price not positive", IllegalArgumentException.class, () -> log.setRange(0, 10));
	}

	/**
	 * @param value A value.
	 * @return The value rounded to six decimals, as text.
	 */
	private static String rounded(double value) {
		double rounded = Math.round(value * 1000000) / 1000000.0;
		return String.valueOf(rounded);
	}

	/**
	 * @param text A date-time in UTC, as 2026-12-11T21:00.
	 * @return Its milliseconds since the epoch.
	 */
	private static long millis(String text) {
		LocalDateTime time = LocalDateTime.parse(text);
		long millis = Dates.toEpochMilli(time);
		return millis;
	}

	/**
	 * @param millis Milliseconds since the epoch.
	 * @return The date-time in UTC, as 2026-12-11T21:00.
	 */
	private static String time(long millis) {
		LocalDateTime time = Dates.fromEpochMilli(millis);
		return time.toString();
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		summary();
	}
}
