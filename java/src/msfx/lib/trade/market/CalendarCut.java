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
package msfx.lib.trade.market;

import java.time.LocalDateTime;
import java.util.Arrays;

import msfx.lib.util.Dates;

/**
 * The cut of the history of a series in three periods, by shares of its bars:
 * 70 % for training, 15 % for validation and the rest for test, each boundary
 * moved back to the first bar of its UTC day, so a period never splits a day.
 * Each series gets its own dates: two instruments with different histories are
 * tested on different years.
 *
 * @author Miquel Sas
 */
public final class CalendarCut {
	private CalendarCut() { }

	/**
	 * The share of the bars of the training period, from the first bar.
	 */
	private static final double TRAINING_SHARE = 0.70;
	/**
	 * The share of the bars of the validation period, after the training; the
	 * test period has the rest, up to the last bar.
	 */
	private static final double VALIDATION_SHARE = 0.15;

	/**
	 * @param times The start times of the bars of a series, ascending.
	 * @return The index after the last bar of the training period, the first bar of
	 *         the validation.
	 */
	public static int findTrainingEnd(long[] times) {
		int end = boundary(times, TRAINING_SHARE);
		return end;
	}

	/**
	 * @param times The start times of the bars of a series, ascending.
	 * @return The index after the last bar of the validation period, the first bar
	 *         of the test.
	 */
	public static int findValidationEnd(long[] times) {
		int end = boundary(times, TRAINING_SHARE + VALIDATION_SHARE);
		return end;
	}

	/**
	 * Returns the first bar of a period of the cut: the bar at a share of the
	 * bars, moved back to the first bar of its UTC day.
	 *
	 * @param times The start times of the bars, ascending.
	 * @param share The share of the bars before the period.
	 * @return The index of the first bar of the period.
	 */
	private static int boundary(long[] times, double share) {
		int index = (int) (times.length * share);
		LocalDateTime time = Dates.fromEpochMilli(times[index]);
		LocalDateTime dayStart = time.toLocalDate().atStartOfDay();
		long startMillis = Dates.toEpochMilli(dayStart);
		int found = Arrays.binarySearch(times, startMillis);
		int first = found >= 0 ? found : -found - 1;
		return first;
	}

	/**
	 * @return The rule of the cut, in English, for the files.
	 */
	public static String getRule() {
		long training = Math.round(TRAINING_SHARE * 100);
		long validation = Math.round(VALIDATION_SHARE * 100);
		long test = 100 - training - validation;
		StringBuilder rule = new StringBuilder();
		rule.append("shares of the bars, ");
		rule.append(training);
		rule.append(" / ");
		rule.append(validation);
		rule.append(" / ");
		rule.append(test);
		rule.append(" %, each boundary moved back to the first bar of its UTC day");
		return rule.toString();
	}
}
