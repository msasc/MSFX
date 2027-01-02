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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import msfx.lib.trade.market.Slots;
import msfx.lib.util.Dates;

/**
 * The labels of the time axis: round calendar boundaries in UTC, chosen so that
 * the labels are about a given distance apart, each placed at the first slot
 * that starts at or after its boundary, or without the empty slots at the
 * first slot with a bar, showing its time, and their texts by the kind of
 * chart:
 * <ul>
 * <li>Intraday: the time, hh:mm, and the day, mm/dd, on the first label of
 * each day; with steps of a day or longer, only the day.</li>
 * <li>Daily: the day, mm/dd, on every label.</li>
 * <li>Weekly: the year and the month, yy/mm, at months, quarters or
 * years.</li>
 * </ul>
 * The first day of a quarter is written with the year, yy/mm/dd. The label of
 * the mouse shows the start of its slot in full, and the information of the
 * bar in the toolbar shows it on one line, with the name of the day apart.
 *
 * @author Miquel Sas
 */
public class TimeTicks {
	private TimeTicks() { }

	/**
	 * The kind of a chart by its period.
	 */
	public enum Kind {
		/**
		 * A period shorter than a day.
		 */
		INTRADAY,
		/**
		 * A period of one day.
		 */
		DAILY,
		/**
		 * A period of a week or longer.
		 */
		WEEKLY
	}

	/**
	 * A label of the time axis.
	 *
	 * @param slot The slot where it is placed.
	 * @param date The day, or the year and the month, empty if not shown.
	 * @param time The time, empty if not shown.
	 */
	public record Tick(long slot, String date, String time) {
	}

	/**
	 * The unit of a step between labels.
	 */
	private enum Unit {
		/**
		 * Minutes.
		 */
		MINUTE,
		/**
		 * Hours.
		 */
		HOUR,
		/**
		 * Days.
		 */
		DAY,
		/**
		 * Weeks, from Mondays.
		 */
		WEEK,
		/**
		 * Months, from the first day.
		 */
		MONTH,
		/**
		 * Years, from the first of January.
		 */
		YEAR
	}

	/**
	 * A step between labels.
	 *
	 * @param unit   The unit.
	 * @param amount The number of units.
	 * @param length The approximate length, in milliseconds.
	 */
	private record Step(Unit unit, int amount, long length) {
	}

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
	 * The average month, in milliseconds.
	 */
	private static final long MONTH = 2629746000L;
	/**
	 * The average year, in milliseconds.
	 */
	private static final long YEAR = 12 * MONTH;

	/**
	 * The steps between labels, from the shortest.
	 */
	private static final Step[] STEPS = {
			new Step(Unit.MINUTE, 5, 5 * MINUTE), new Step(Unit.MINUTE, 10, 10 * MINUTE),
			new Step(Unit.MINUTE, 15, 15 * MINUTE), new Step(Unit.MINUTE, 30, 30 * MINUTE),
			new Step(Unit.HOUR, 1, HOUR), new Step(Unit.HOUR, 2, 2 * HOUR), new Step(Unit.HOUR, 3, 3 * HOUR),
			new Step(Unit.HOUR, 4, 4 * HOUR), new Step(Unit.HOUR, 6, 6 * HOUR), new Step(Unit.HOUR, 12, 12 * HOUR),
			new Step(Unit.DAY, 1, DAY), new Step(Unit.WEEK, 1, WEEK), new Step(Unit.WEEK, 2, 2 * WEEK),
			new Step(Unit.MONTH, 1, MONTH), new Step(Unit.MONTH, 3, 3 * MONTH), new Step(Unit.MONTH, 6, 6 * MONTH),
			new Step(Unit.YEAR, 1, YEAR), new Step(Unit.YEAR, 2, 2 * YEAR), new Step(Unit.YEAR, 5, 5 * YEAR),
			new Step(Unit.YEAR, 10, 10 * YEAR) };

	/**
	 * The format of the full day.
	 */
	private static final DateTimeFormatter FULL_DAY = DateTimeFormatter.ofPattern("yy/MM/dd");
	/**
	 * The format of the day without the year.
	 */
	private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("MM/dd");
	/**
	 * The format of the year and the month.
	 */
	private static final DateTimeFormatter MONTH_OF_YEAR = DateTimeFormatter.ofPattern("yy/MM");
	/**
	 * The format of the time.
	 */
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	/**
	 * The format of the name of the day in short, in the locale it is given.
	 */
	private static final DateTimeFormatter DAY_NAME = DateTimeFormatter.ofPattern("EEE");

	/**
	 * Returns the kind of a chart by its period.
	 *
	 * @param period The period, in milliseconds.
	 * @return The kind.
	 */
	public static Kind kindOf(long period) {
		if (period < DAY) {
			return Kind.INTRADAY;
		}
		if (period < WEEK) {
			return Kind.DAILY;
		}
		return Kind.WEEKLY;
	}

	/**
	 * Returns the labels of a range of slots. Without the empty slots, a
	 * boundary that falls in a removed gap goes to the next slot with a bar, and
	 * the label then shows the time of that bar; a label closer than half a step
	 * to the previous one, as the first after a gap can be, is left out.
	 *
	 * @param firstSlot The first slot.
	 * @param lastSlot  The last slot.
	 * @param period    The period of the slots, in milliseconds.
	 * @param slotWidth The width of a slot, in pixels.
	 * @param spacing   The approximate distance between two labels, in pixels.
	 * @param index     The positions of the axis and their slots.
	 * @return The labels, from the first slot.
	 */
	public static List<Tick> ticks(long firstSlot, long lastSlot, long period, double slotWidth, double spacing,
			SlotIndex index) {
		Kind kind = kindOf(period);
		Step step = chooseStep(kind, period, slotWidth, spacing);
		boolean subDaily = step.length() < DAY;
		long halfStep = Math.max(1, step.length() / period / 2);
		// A boundary just after the start of the slot before the first one still
		// falls in the first slot.
		long from = Slots.timeOf(firstSlot - 1, period) + 1;
		long to = Slots.timeOf(lastSlot, period);
		List<Long> boundaries = boundaries(step, from, to);
		List<Tick> ticks = new ArrayList<>();
		LocalDate previousDay = null;
		long previousPosition = Long.MIN_VALUE;
		for (long boundary : boundaries) {
			long boundarySlot = Math.ceilDiv(boundary - Slots.ORIGIN, period);
			long position = index.positionOf(boundarySlot);
			long slot = index.slotAt(position);
			if (slot < firstSlot || slot > lastSlot) {
				continue;
			}
			if (previousPosition != Long.MIN_VALUE && position - previousPosition < halfStep) {
				continue;
			}
			previousPosition = position;
			long labelTime = (slot == boundarySlot ? boundary : Slots.timeOf(slot, period));
			LocalDateTime time = Dates.fromEpochMilli(labelTime);
			LocalDate day = time.toLocalDate();
			String dateText = switch (kind) {
				case INTRADAY: {
					boolean newDay = !subDaily || !day.equals(previousDay);
					yield newDay ? formatDay(day) : "";
				}
				case DAILY:
					yield formatDay(day);
				case WEEKLY:
					yield time.format(MONTH_OF_YEAR);
			};
			String timeText = "";
			if (kind == Kind.INTRADAY && subDaily) {
				timeText = time.format(TIME);
			}
			previousDay = day;
			Tick tick = new Tick(slot, dateText, timeText);
			ticks.add(tick);
		}
		return ticks;
	}

	/**
	 * Returns the lines of the label of the mouse: the start of the slot in
	 * full, the day and, in an intraday chart, the time.
	 *
	 * @param slot   The slot under the mouse.
	 * @param period The period of the slots, in milliseconds.
	 * @return The lines.
	 */
	public static List<String> cursorLines(long slot, long period) {
		long millis = Slots.timeOf(slot, period);
		LocalDateTime time = Dates.fromEpochMilli(millis);
		List<String> lines = new ArrayList<>();
		String day = time.format(FULL_DAY);
		lines.add(day);
		Kind kind = kindOf(period);
		if (kind == Kind.INTRADAY) {
			String hour = time.format(TIME);
			lines.add(hour);
		}
		return lines;
	}

	/**
	 * Returns the start of a slot in full on one line: the day and, in an
	 * intraday chart, the time, like "26/12/14 09:00".
	 *
	 * @param slot   The slot.
	 * @param period The period of the slots, in milliseconds.
	 * @return The text.
	 */
	public static String barTime(long slot, long period) {
		long millis = Slots.timeOf(slot, period);
		LocalDateTime time = Dates.fromEpochMilli(millis);
		StringBuilder text = new StringBuilder();
		text.append(time.format(FULL_DAY));
		Kind kind = kindOf(period);
		if (kind == Kind.INTRADAY) {
			text.append(" ");
			text.append(time.format(TIME));
		}
		return text.toString();
	}

	/**
	 * Returns the name of the day of the start of a slot, in short, like "Mon".
	 *
	 * @param slot   The slot.
	 * @param period The period of the slots, in milliseconds.
	 * @param locale The locale of the name.
	 * @return The name.
	 */
	public static String dayName(long slot, long period, Locale locale) {
		long millis = Slots.timeOf(slot, period);
		LocalDateTime time = Dates.fromEpochMilli(millis);
		DateTimeFormatter format = DAY_NAME.withLocale(locale);
		String name = time.format(format);
		return name;
	}

	/**
	 * Returns the names of the seven days of the week, in short, from Monday,
	 * to give their label the width of the widest one.
	 *
	 * @param locale The locale of the names.
	 * @return The names.
	 */
	public static List<String> dayNames(Locale locale) {
		DateTimeFormatter format = DAY_NAME.withLocale(locale);
		LocalDate monday = LocalDate.of(2026, 12, 14);
		List<String> names = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			LocalDate day = monday.plusDays(i);
			String name = day.format(format);
			names.add(name);
		}
		return names;
	}

	/**
	 * Chooses the shortest step that keeps the labels at least the spacing
	 * apart and is not shorter than the period; a weekly chart uses months or
	 * years.
	 *
	 * @param kind      The kind of chart.
	 * @param period    The period, in milliseconds.
	 * @param slotWidth The width of a slot, in pixels.
	 * @param spacing   The distance between two labels, in pixels.
	 * @return The step.
	 */
	private static Step chooseStep(Kind kind, long period, double slotWidth, double spacing) {
		for (Step step : STEPS) {
			if (step.length() < period) {
				continue;
			}
			boolean weekly = kind == Kind.WEEKLY;
			boolean calendar = step.unit() == Unit.MONTH || step.unit() == Unit.YEAR;
			if (weekly && !calendar) {
				continue;
			}
			double pixels = (double) step.length() / period * slotWidth;
			if (pixels >= spacing) {
				return step;
			}
		}
		Step longest = STEPS[STEPS.length - 1];
		return longest;
	}

	/**
	 * Returns the boundaries of a step within a range of times.
	 *
	 * @param step The step.
	 * @param from The first time, included.
	 * @param to   The last time, included.
	 * @return The boundaries, from the first one.
	 */
	private static List<Long> boundaries(Step step, long from, long to) {
		long length = step.length();
		int amount = step.amount();
		List<Long> boundaries = switch (step.unit()) {
			case MINUTE:
			case HOUR:
			case DAY:
				yield fixedBoundaries(0, length, from, to);
			case WEEK:
				yield fixedBoundaries(Slots.ORIGIN, length, from, to);
			case MONTH:
				yield monthBoundaries(amount, from, to);
			case YEAR:
				yield yearBoundaries(amount, from, to);
		};
		return boundaries;
	}

	/**
	 * Returns the boundaries of a step of fixed length, multiples of the length
	 * from an origin, within a range of times.
	 *
	 * @param origin The origin, a boundary.
	 * @param length The length, in milliseconds.
	 * @param from   The first time, included.
	 * @param to     The last time, included.
	 * @return The boundaries, from the first one.
	 */
	private static List<Long> fixedBoundaries(long origin, long length, long from, long to) {
		List<Long> boundaries = new ArrayList<>();
		long first = origin + Math.ceilDiv(from - origin, length) * length;
		for (long t = first; t <= to; t += length) {
			boundaries.add(t);
		}
		return boundaries;
	}

	/**
	 * Returns the first days of the months that are multiples of an amount of
	 * months from January, within a range of times.
	 *
	 * @param amount The number of months of the step.
	 * @param from   The first time, included.
	 * @param to     The last time, included.
	 * @return The boundaries, from the first one.
	 */
	private static List<Long> monthBoundaries(int amount, long from, long to) {
		List<Long> boundaries = new ArrayList<>();
		LocalDateTime fromTime = Dates.fromEpochMilli(from);
		LocalDate fromDay = fromTime.toLocalDate();
		LocalDate month = fromDay.withDayOfMonth(1);
		while ((month.getMonthValue() - 1) % amount != 0 || millis(month) < from) {
			month = month.plusMonths(1);
		}
		long t = millis(month);
		while (t <= to) {
			boundaries.add(t);
			month = month.plusMonths(amount);
			t = millis(month);
		}
		return boundaries;
	}

	/**
	 * Returns the first days of the years that are multiples of an amount of
	 * years, within a range of times.
	 *
	 * @param amount The number of years of the step.
	 * @param from   The first time, included.
	 * @param to     The last time, included.
	 * @return The boundaries, from the first one.
	 */
	private static List<Long> yearBoundaries(int amount, long from, long to) {
		List<Long> boundaries = new ArrayList<>();
		LocalDateTime fromTime = Dates.fromEpochMilli(from);
		LocalDate fromDay = fromTime.toLocalDate();
		LocalDate year = fromDay.withDayOfYear(1);
		while (year.getYear() % amount != 0 || millis(year) < from) {
			year = year.plusYears(1);
		}
		long t = millis(year);
		while (t <= to) {
			boundaries.add(t);
			year = year.plusYears(amount);
			t = millis(year);
		}
		return boundaries;
	}

	/**
	 * @param day A day.
	 * @return The start of the day in UTC, in milliseconds since the epoch.
	 */
	private static long millis(LocalDate day) {
		LocalDateTime start = day.atStartOfDay();
		long millis = Dates.toEpochMilli(start);
		return millis;
	}

	/**
	 * Writes a day: with the year on the first day of a quarter, otherwise the
	 * month and the day.
	 *
	 * @param day The day.
	 * @return The text.
	 */
	private static String formatDay(LocalDate day) {
		int month = day.getMonthValue();
		boolean quarter = day.getDayOfMonth() == 1 && (month - 1) % 3 == 0;
		String text = quarter ? day.format(FULL_DAY) : day.format(SHORT_DAY);
		return text;
	}
}
