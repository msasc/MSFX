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
package msfx.lib.ui.chart.indicators;

import msfx.lib.ui.chart.BarSource;
import msfx.lib.ui.chart.Bars;

/**
 * Reads the bars of a visible range of slots together with a number of bars
 * before it and a number of bars after it, in growing windows: the slots
 * around the range are not all bars (weekends, holidays), so it reads twice
 * the bars wanted in slots at each side first and, if the window of a side
 * holds too few bars, a window twice as long at that side, until each side
 * holds enough or reaches the end of the series.
 *
 * @author Miquel Sas
 */
public class BarsAround {
	private BarsAround() { }

	/**
	 * Reads the bars of a range of slots and, before it, at least a number of
	 * bars, or all of them back to the first bar of the series, and after it at
	 * least a number of bars, or all of them up to the last bar of the series.
	 *
	 * @param source          The source of the bars.
	 * @param firstSlot       The first slot of the range.
	 * @param lastSlot        The last slot of the range.
	 * @param barsBack        The number of bars wanted before the range.
	 * @param barsAhead       The number of bars wanted after the range.
	 * @param seriesFirstSlot The slot of the first bar of the series.
	 * @param seriesLastSlot  The slot of the last bar of the series.
	 * @return The bars, from the first slot read to the last slot read.
	 * @throws Exception If the bars can not be read.
	 */
	public static Bars read(BarSource source, long firstSlot, long lastSlot, int barsBack, int barsAhead,
			long seriesFirstSlot, long seriesLastSlot) throws Exception {
		long period = source.getPeriod().toMillis();
		long backWindow = 2L * barsBack;
		long aheadWindow = 2L * barsAhead;
		while (true) {
			long from = firstSlot - backWindow;
			boolean seriesStart = from <= seriesFirstSlot;
			if (seriesStart) {
				from = Math.min(firstSlot, seriesFirstSlot);
			}
			long to = lastSlot + aheadWindow;
			boolean seriesEnd = to >= seriesLastSlot;
			if (seriesEnd) {
				to = Math.max(lastSlot, seriesLastSlot);
			}
			int size = (int) (to - from + 1);
			Bars bars = new Bars(period, from, size);
			source.readBars(bars);

			boolean backDone = seriesStart || barsBack == 0;
			if (!backDone) {
				int before = (int) (firstSlot - from);
				int found = count(bars, 0, before);
				backDone = found >= barsBack;
			}
			boolean aheadDone = seriesEnd || barsAhead == 0;
			if (!aheadDone) {
				int after = (int) (lastSlot - from + 1);
				int found = count(bars, after, size);
				aheadDone = found >= barsAhead;
			}
			if (backDone && aheadDone) {
				return bars;
			}
			if (!backDone) {
				backWindow *= 2;
			}
			if (!aheadDone) {
				aheadWindow *= 2;
			}
		}
	}

	/**
	 * @param bars The bars.
	 * @param from The first index, included.
	 * @param to   The last index, not included.
	 * @return The number of slots with a bar between the indexes.
	 */
	private static int count(Bars bars, int from, int to) {
		int found = 0;
		for (int i = from; i < to; i++) {
			boolean empty = bars.isEmpty(i);
			if (!empty) {
				found++;
			}
		}
		return found;
	}
}
