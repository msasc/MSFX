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

import java.util.Arrays;

/**
 * The bars of a range of consecutive slots, created empty by the chart for the
 * range it shows and filled by a {@link BarSource}. Each slot holds the open,
 * high, low and close of its bar, or NaN when it has no bar, so an empty slot
 * draws nothing.
 *
 * @author Miquel Sas
 */
public class Bars {

	/**
	 * The period of the slots, in milliseconds.
	 */
	private final long period;
	/**
	 * The first slot of the range.
	 */
	private final long firstSlot;
	/**
	 * The open prices, by slot from the first one, NaN in an empty slot.
	 */
	private final double[] open;
	/**
	 * The high prices, by slot from the first one, NaN in an empty slot.
	 */
	private final double[] high;
	/**
	 * The low prices, by slot from the first one, NaN in an empty slot.
	 */
	private final double[] low;
	/**
	 * The close prices, by slot from the first one, NaN in an empty slot.
	 */
	private final double[] close;

	/**
	 * Creates the bars of a range of slots, all of them empty.
	 *
	 * @param period    The period of the slots, in milliseconds.
	 * @param firstSlot The first slot.
	 * @param size      The number of slots.
	 * @throws IllegalArgumentException If the period is not positive or the size
	 *                                  is negative.
	 */
	public Bars(long period, long firstSlot, int size) {
		if (period <= 0) {
			throw new IllegalArgumentException("The period must be positive");
		}
		if (size < 0) {
			throw new IllegalArgumentException("The size can not be negative");
		}
		this.period = period;
		this.firstSlot = firstSlot;
		open = new double[size];
		high = new double[size];
		low = new double[size];
		close = new double[size];
		Arrays.fill(open, Double.NaN);
		Arrays.fill(high, Double.NaN);
		Arrays.fill(low, Double.NaN);
		Arrays.fill(close, Double.NaN);
	}

	/**
	 * @return The first slot of the range.
	 */
	public long getFirstSlot() {
		return firstSlot;
	}

	/**
	 * @return The number of slots of the range.
	 */
	public int size() {
		return close.length;
	}

	/**
	 * @return The start time of the first slot, the first time of the range, in
	 *         milliseconds since the epoch.
	 */
	public long getFromTime() {
		long time = Slots.timeOf(firstSlot, period);
		return time;
	}

	/**
	 * @return The start time of the slot after the last one, the end of the
	 *         range, not included, in milliseconds since the epoch.
	 */
	public long getToTime() {
		long time = Slots.timeOf(firstSlot + close.length, period);
		return time;
	}

	/**
	 * Sets the bar of the slot of a time.
	 *
	 * @param time  The start time of the bar, in milliseconds since the epoch.
	 * @param open  The open price.
	 * @param high  The high price.
	 * @param low   The low price.
	 * @param close The close price.
	 * @throws IllegalArgumentException If the time is out of the range.
	 */
	public void set(long time, double open, double high, double low, double close) {
		long slot = Slots.slotOf(time, period);
		long index = slot - firstSlot;
		if (index < 0 || index >= this.close.length) {
			StringBuilder msg = new StringBuilder();
			msg.append("Time ");
			msg.append(time);
			msg.append(" out of the range of the bars");
			throw new IllegalArgumentException(msg.toString());
		}
		int i = (int) index;
		this.open[i] = open;
		this.high[i] = high;
		this.low[i] = low;
		this.close[i] = close;
	}

	/**
	 * Copies the slots that another range of bars has in common with this one,
	 * the empty slots too.
	 *
	 * @param other The bars of the other range.
	 * @throws IllegalArgumentException If the periods differ.
	 */
	void copyFrom(Bars other) {
		if (other.period != period) {
			throw new IllegalArgumentException("The bars are of another period");
		}
		long from = Math.max(firstSlot, other.firstSlot);
		long to = Math.min(firstSlot + size(), other.firstSlot + other.size());
		if (from >= to) {
			return;
		}
		int length = (int) (to - from);
		int index = (int) (from - firstSlot);
		int otherIndex = (int) (from - other.firstSlot);
		System.arraycopy(other.open, otherIndex, open, index, length);
		System.arraycopy(other.high, otherIndex, high, index, length);
		System.arraycopy(other.low, otherIndex, low, index, length);
		System.arraycopy(other.close, otherIndex, close, index, length);
	}

	/**
	 * @param index The index of the slot, from zero at the first slot.
	 * @return True if the slot has no bar.
	 */
	public boolean isEmpty(int index) {
		return Double.isNaN(close[index]);
	}

	/**
	 * @param index The index of the slot, from zero at the first slot.
	 * @return The open price, NaN if the slot is empty.
	 */
	public double getOpen(int index) {
		return open[index];
	}

	/**
	 * @param index The index of the slot, from zero at the first slot.
	 * @return The high price, NaN if the slot is empty.
	 */
	public double getHigh(int index) {
		return high[index];
	}

	/**
	 * @param index The index of the slot, from zero at the first slot.
	 * @return The low price, NaN if the slot is empty.
	 */
	public double getLow(int index) {
		return low[index];
	}

	/**
	 * @param index The index of the slot, from zero at the first slot.
	 * @return The close price, NaN if the slot is empty.
	 */
	public double getClose(int index) {
		return close[index];
	}
}
