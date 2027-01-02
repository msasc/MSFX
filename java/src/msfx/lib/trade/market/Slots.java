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

/**
 * The slots of the time axis of a chart. The axis is cut into slots of the
 * period of the chart, all of them shown, with or without a bar, so a slot and
 * its start time are related by arithmetic: slot <i>i</i> starts at
 * {@link #ORIGIN} plus <i>i</i> periods. Times are milliseconds since the
 * epoch, in UTC, and periods milliseconds.
 * <p>
 * The origin is a Monday at midnight, so that every period of the charts
 * divides the axis evenly from it and weekly slots start on Mondays.
 *
 * @author Miquel Sas
 */
public class Slots {
	private Slots() { }

	/**
	 * The start of slot zero: Monday 1970-01-05T00:00Z, in milliseconds since the
	 * epoch.
	 */
	public static final long ORIGIN = 4L * 24 * 60 * 60 * 1000;

	/**
	 * Returns the slot of a time: the slot whose period contains it, so a time
	 * that is not the start of a slot falls in its slot.
	 *
	 * @param time   The time, in milliseconds since the epoch.
	 * @param period The period, in milliseconds.
	 * @return The slot.
	 */
	public static long slotOf(long time, long period) {
		long slot = Math.floorDiv(time - ORIGIN, period);
		return slot;
	}

	/**
	 * Returns the start time of a slot.
	 *
	 * @param slot   The slot.
	 * @param period The period, in milliseconds.
	 * @return The start time, in milliseconds since the epoch.
	 */
	public static long timeOf(long slot, long period) {
		long time = ORIGIN + slot * period;
		return time;
	}
}
