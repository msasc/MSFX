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
package msfx.app.trx.trading.position;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * The nights that each bar passes, to charge the swap. A night is a 17:00 of New
 * York passed. Those of a weekend are charged together in the bar that crosses
 * it, so the total is that of a triple swap without telling its day.
 *
 * @author Miquel Sas
 */
public final class TradingNights {
	private TradingNights() { }

	/**
	 * The zone of the hour of the swap.
	 */
	private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
	/**
	 * The hours from 17:00, when the swap is charged, to the midnight after it.
	 */
	private static final int TO_MIDNIGHT = 7;

	/**
	 * Counts the nights from the start of each bar to that of the next.
	 *
	 * @param bars   The bars.
	 * @param period The period of the bars, in milliseconds.
	 * @return For each bar, the nights since the start of the bar before, zero for
	 *         the first.
	 */
	public static int[] compute(BarSequence bars, long period) {
		int size = bars.size();
		int[] nights = new int[size];
		long previous = 0;
		for (int i = 0; i < size; i++) {
			long slot = bars.getSlot(i);
			long time = Slots.timeOf(slot, period);
			long day = getTradingDay(time);
			if (i > 0) {
				nights[i] = (int) (day - previous);
			}
			previous = day;
		}
		return nights;
	}

	/**
	 * Returns the day a moment belongs to, the days starting at 17:00 of New York.
	 *
	 * @param millis The moment, in milliseconds since the epoch.
	 * @return The day, that of the midnight that follows its start, in days since
	 *         the epoch.
	 */
	private static long getTradingDay(long millis) {
		Instant instant = Instant.ofEpochMilli(millis);
		LocalDateTime local = LocalDateTime.ofInstant(instant, NEW_YORK);
		LocalDateTime moved = local.plusHours(TO_MIDNIGHT);
		long day = moved.toLocalDate().toEpochDay();
		return day;
	}
}
