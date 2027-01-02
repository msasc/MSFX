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
package msfx.app.trx.trading.image;

import java.util.Arrays;

import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * The unit of the trading agent, in which the margin of the images and the
 * distances of the orders are measured: the average range of 24 bars, the highest
 * high over the lowest low, of the last 20 groups one after another, as a
 * fraction of the price. In hourly bars, the average range of a day over 20
 * days.
 *
 * @author Miquel Sas
 */
public final class RangeUnit {
	private RangeUnit() { }

	/**
	 * The bars of a range.
	 */
	private static final int BARS = 24;
	/**
	 * The ranges averaged.
	 */
	private static final int RANGES = 20;
	/**
	 * The first bar with a unit.
	 */
	static final int FIRST = BARS * RANGES - 1;

	/**
	 * Calculates the unit of each bar, with it and the bars before.
	 *
	 * @param bars The bars.
	 * @return The units, NaN at the bars before the first whole window.
	 */
	public static double[] compute(BarSequence bars) {
		int size = bars.size();
		double[] ranges = new double[size];
		for (int i = BARS - 1; i < size; i++) {
			double high = Double.NEGATIVE_INFINITY;
			double low = Double.POSITIVE_INFINITY;
			for (int k = i - BARS + 1; k <= i; k++) {
				high = Math.max(high, bars.getHigh(k));
				low = Math.min(low, bars.getLow(k));
			}
			ranges[i] = high / low - 1;
		}
		double[] units = new double[size];
		Arrays.fill(units, Double.NaN);
		for (int i = FIRST; i < size; i++) {
			double sum = 0;
			for (int range = 0; range < RANGES; range++) {
				sum += ranges[i - range * BARS];
			}
			units[i] = sum / RANGES;
		}
		return units;
	}
}
