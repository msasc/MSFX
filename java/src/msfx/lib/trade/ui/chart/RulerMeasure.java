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
package msfx.lib.trade.ui.chart;

import msfx.lib.trade.market.Slots;

/**
 * What the ruler of a chart measures from one slot to another: the calendar
 * time between the starts of the two slots, weekends and holidays included,
 * and the bars from one to the other, those that exist; both negative when
 * the second slot is before the first. With the texts of the rows of values
 * the ruler shows, the price and each line of the indicators: the value at
 * each point, and the change from the first to the second, in the units of the
 * chart and in percentage of the first value. Without JavaFX.
 *
 * @param millis The calendar time between the starts of the slots, in
 *               milliseconds.
 * @param bars   The bars from the first slot to the second.
 * @author Miquel Sas
 */
public record RulerMeasure(long millis, long bars) {

	/**
	 * The text of a value that does not exist.
	 */
	public static final String NO_VALUE = "—";

	/**
	 * One minute, in milliseconds.
	 */
	private static final long MINUTE = 60L * 1000;
	/**
	 * One hour, in milliseconds.
	 */
	private static final long HOUR = 60 * MINUTE;
	/**
	 * One day, in milliseconds.
	 */
	private static final long DAY = 24 * HOUR;
	/**
	 * One week, in milliseconds.
	 */
	private static final long WEEK = 7 * DAY;

	/**
	 * The names of the units of the time, short, in the language of the
	 * session.
	 *
	 * @param week   The unit of the weeks, like w.
	 * @param day    The unit of the days, like d.
	 * @param hour   The unit of the hours, like h.
	 * @param minute The unit of the minutes, like m.
	 */
	public record Units(String week, String day, String hour, String minute) {
	}

	/**
	 * Measures from one slot to another.
	 *
	 * @param fromSlot The first slot.
	 * @param toSlot   The second slot.
	 * @param period   The period of the slots, in milliseconds.
	 * @param barIndex The index of the slots with a bar, to count the bars, or
	 *                 null if the series has no bars.
	 * @return The measure.
	 */
	public static RulerMeasure of(long fromSlot, long toSlot, long period, SlotIndex barIndex) {
		long fromTime = Slots.timeOf(fromSlot, period);
		long toTime = Slots.timeOf(toSlot, period);
		long millis = toTime - fromTime;
		long bars = barIndex == null ? 0 : barIndex.barsBetween(fromSlot, toSlot);
		RulerMeasure measure = new RulerMeasure(millis, bars);
		return measure;
	}

	/**
	 * @param value    A value, NaN if it does not exist.
	 * @param decimals The decimals of the prices of the chart.
	 * @return The value with the decimals, or {@link #NO_VALUE}.
	 */
	public static String valueText(double value, int decimals) {
		if (Double.isNaN(value)) {
			return NO_VALUE;
		}
		String text = Ticks.format(value, decimals);
		return text;
	}

	/**
	 * @param from     The value at the first point, NaN if it does not exist.
	 * @param to       The value at the second point, NaN if it does not exist.
	 * @param decimals The decimals of the prices of the chart.
	 * @return The change with the decimals and its sign, like +0.02041, or
	 *         {@link #NO_VALUE} without one of the values.
	 */
	public static String changeText(double from, double to, int decimals) {
		if (Double.isNaN(from) || Double.isNaN(to)) {
			return NO_VALUE;
		}
		double change = to - from;
		String text = signed(change, decimals);
		return text;
	}

	/**
	 * @param from The value at the first point, NaN if it does not exist.
	 * @param to   The value at the second point, NaN if it does not exist.
	 * @return The change in percentage of the first value, with two decimals
	 *         and its sign, like +1.84%, or {@link #NO_VALUE} without one of the
	 *         values or with a first value of zero.
	 */
	public static String percentText(double from, double to) {
		if (Double.isNaN(from) || Double.isNaN(to) || from == 0) {
			return NO_VALUE;
		}
		double percentage = (to - from) / from * 100;
		StringBuilder text = new StringBuilder();
		text.append(signed(percentage, 2));
		text.append("%");
		return text.toString();
	}

	/**
	 * @param one  The name of one bar, like bar.
	 * @param many The name of several bars, like bars.
	 * @return The bars and their name, like 102 bars, 1 bar or -1 bar.
	 */
	public String barsText(String one, String many) {
		boolean single = Math.abs(bars) == 1;
		StringBuilder text = new StringBuilder();
		text.append(bars);
		text.append(" ");
		text.append(single ? one : many);
		return text.toString();
	}

	/**
	 * Returns the time in the units that the period of the chart makes useful,
	 * with its sign when negative: days, hours and minutes below one hour, like
	 * 2d 3h 15m; days and hours below one day, like 6d 4h; days below one week,
	 * like 23d; and weeks from one week, like 12w. The units with nothing are
	 * left out, and no time at all is written as zero of the smallest unit.
	 *
	 * @param period The period of the slots, in milliseconds.
	 * @param units  The names of the units.
	 * @return The text.
	 */
	public String timeText(long period, Units units) {
		long time = Math.abs(millis);
		StringBuilder text = new StringBuilder();
		if (millis < 0) {
			text.append("-");
		}
		if (period >= WEEK) {
			text.append(time / WEEK);
			text.append(units.week());
			return text.toString();
		}
		if (period >= DAY) {
			text.append(time / DAY);
			text.append(units.day());
			return text.toString();
		}
		long days = time / DAY;
		long hours = time % DAY / HOUR;
		long minutes = time % HOUR / MINUTE;
		boolean withMinutes = period < HOUR;
		StringBuilder parts = new StringBuilder();
		appendPart(parts, days, units.day());
		appendPart(parts, hours, units.hour());
		if (withMinutes) {
			appendPart(parts, minutes, units.minute());
		}
		if (parts.isEmpty()) {
			parts.append("0");
			parts.append(withMinutes ? units.minute() : units.hour());
		}
		text.append(parts);
		return text.toString();
	}

	/**
	 * Appends a part of a time, an amount and its unit, separated from the
	 * previous part by a space, unless the amount is zero.
	 *
	 * @param parts  The parts written.
	 * @param amount The amount.
	 * @param unit   The name of the unit.
	 */
	private static void appendPart(StringBuilder parts, long amount, String unit) {
		if (amount == 0) {
			return;
		}
		if (!parts.isEmpty()) {
			parts.append(" ");
		}
		parts.append(amount);
		parts.append(unit);
	}

	/**
	 * @param value    A value.
	 * @param decimals The decimals.
	 * @return The value with the decimals, with a plus sign when it is positive
	 *         and not written as zero.
	 */
	private static String signed(double value, int decimals) {
		String number = Ticks.format(value, decimals);
		boolean zero = Double.parseDouble(number) == 0;
		StringBuilder text = new StringBuilder();
		if (value > 0 && !zero) {
			text.append("+");
		}
		text.append(number);
		return text.toString();
	}
}
