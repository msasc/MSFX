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

import java.util.Arrays;

import msfx.lib.ui.chart.Bars;

/**
 * The bars of a range of slots as a sequence without the empty slots, what
 * the indicators compute on: bar <i>i</i> has its slot, its open, high, low and
 * close, and the bar before it is the previous bar, however many empty slots
 * lie between them.
 *
 * @author Miquel Sas
 */
public class BarSequence {

	/**
	 * The slots of the bars.
	 */
	private final long[] slots;
	/**
	 * The open prices.
	 */
	private final double[] open;
	/**
	 * The high prices.
	 */
	private final double[] high;
	/**
	 * The low prices.
	 */
	private final double[] low;
	/**
	 * The close prices.
	 */
	private final double[] close;

	/**
	 * Creates the sequence of the bars of a range of slots, leaving out the
	 * empty slots.
	 *
	 * @param bars The bars of the range.
	 */
	public BarSequence(Bars bars) {
		int count = 0;
		for (int i = 0; i < bars.size(); i++) {
			boolean empty = bars.isEmpty(i);
			if (!empty) {
				count++;
			}
		}
		slots = new long[count];
		open = new double[count];
		high = new double[count];
		low = new double[count];
		close = new double[count];
		long firstSlot = bars.getFirstSlot();
		int index = 0;
		for (int i = 0; i < bars.size(); i++) {
			boolean empty = bars.isEmpty(i);
			if (empty) {
				continue;
			}
			slots[index] = firstSlot + i;
			open[index] = bars.getOpen(i);
			high[index] = bars.getHigh(i);
			low[index] = bars.getLow(i);
			close[index] = bars.getClose(i);
			index++;
		}
	}

	/**
	 * Creates a sequence of the bars given.
	 *
	 * @param slots The slots of the bars.
	 * @param open  The open prices.
	 * @param high  The high prices.
	 * @param low   The low prices.
	 * @param close The close prices.
	 */
	private BarSequence(long[] slots, double[] open, double[] high, double[] low, double[] close) {
		this.slots = slots;
		this.open = open;
		this.high = high;
		this.low = low;
		this.close = close;
	}

	/**
	 * Returns a part of the sequence, a copy of its bars, to compute an
	 * indicator as it was known at a bar, with the bars up to it.
	 *
	 * @param from The index of the first bar, included.
	 * @param to   The index of the last bar, not included.
	 * @return The sequence of the bars of the part.
	 */
	public BarSequence range(int from, int to) {
		long[] rangeSlots = Arrays.copyOfRange(slots, from, to);
		double[] rangeOpen = Arrays.copyOfRange(open, from, to);
		double[] rangeHigh = Arrays.copyOfRange(high, from, to);
		double[] rangeLow = Arrays.copyOfRange(low, from, to);
		double[] rangeClose = Arrays.copyOfRange(close, from, to);
		BarSequence range = new BarSequence(rangeSlots, rangeOpen, rangeHigh, rangeLow, rangeClose);
		return range;
	}

	/**
	 * @return The number of bars.
	 */
	public int size() {
		return slots.length;
	}

	/**
	 * @param index The index of a bar.
	 * @return The slot of the bar.
	 */
	public long getSlot(int index) {
		return slots[index];
	}

	/**
	 * @param slot A slot.
	 * @return The index of the bar of the slot, or -1 if the slot has no bar in
	 *         the sequence.
	 */
	public int indexOf(long slot) {
		int found = Arrays.binarySearch(slots, slot);
		int index = found >= 0 ? found : -1;
		return index;
	}

	/**
	 * @param index The index of a bar.
	 * @return The open price.
	 */
	public double getOpen(int index) {
		return open[index];
	}

	/**
	 * @param index The index of a bar.
	 * @return The high price.
	 */
	public double getHigh(int index) {
		return high[index];
	}

	/**
	 * @param index The index of a bar.
	 * @return The low price.
	 */
	public double getLow(int index) {
		return low[index];
	}

	/**
	 * @param index The index of a bar.
	 * @return The close price.
	 */
	public double getClose(int index) {
		return close[index];
	}
}
