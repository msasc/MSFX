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

import java.time.Duration;

/**
 * The source of the bars of a chart: one series, an instrument in a period. The
 * chart does not know where the bars are stored: {@link QuotesBarSource} reads
 * those of the table of quotes. The chart reads the range it shows each time it
 * draws, through a {@link CachedBarSource} that keeps the blocks of slots read,
 * so an implementation reads what it is asked, with no cache of its own.
 * <p>
 * Times are milliseconds since the epoch, in UTC, the start of the bars.
 *
 * @author Miquel Sas
 */
public interface BarSource {

	/**
	 * @return The period of the bars.
	 */
	Duration getPeriod();

	/**
	 * @return The number of decimals of the prices, the precision of the
	 *         instrument, to write them.
	 */
	int getPriceDecimals();

	/**
	 * Returns the start time of the first bar, which limits the zoom out: the
	 * chart can zoom out until the whole series fits.
	 *
	 * @return The time, or -1 if there are no bars.
	 * @throws Exception If the bars can not be read.
	 */
	long getFirstTime() throws Exception;

	/**
	 * Returns the start time of the last bar, where the chart starts.
	 *
	 * @return The time, or -1 if there are no bars.
	 * @throws Exception If the bars can not be read.
	 */
	long getLastTime() throws Exception;

	/**
	 * Returns the start times of all the bars, read when a chart opens without
	 * the empty slots, to know the slots with a bar.
	 *
	 * @return The times, in ascending order, empty if there are no bars.
	 * @throws Exception If the bars can not be read.
	 */
	long[] readTimes() throws Exception;

	/**
	 * Reads the bars of the range of some bars, from
	 * {@link Bars#getFromTime()} included to {@link Bars#getToTime()} not
	 * included, and sets each one with {@link Bars#set(long, double, double,
	 * double, double)}.
	 *
	 * @param bars The bars, empty, that give the range.
	 * @throws Exception If the bars can not be read.
	 */
	void readBars(Bars bars) throws Exception;
}
