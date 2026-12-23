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
package msfx.lib.ui.chart.indicators.averages;

import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * The simple moving average of the closes over a number of bars: the value at
 * a bar the mean of its close and the closes of the bars before it, computed
 * with a running sum, every bar of the window with the same weight. With the
 * band, its lines at a number of deviations of the closes from the average
 * (see {@link AverageIndicator}).
 *
 * @author Miquel Sas
 */
public class SimpleMovingAverage extends AverageIndicator {

	/**
	 * The number of bars averaged.
	 */
	private final int period;

	/**
	 * @param period     The number of bars averaged, at least one.
	 * @param smoothing  The number of bars of the weighted average that smooths
	 *                   it, at least one, one for no smoothing.
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations to the lines of the band,
	 *                   greater than zero.
	 * @throws IllegalArgumentException If the period or the smoothing is less
	 *                                  than one or the deviations are not
	 *                                  greater than zero.
	 */
	public SimpleMovingAverage(int period, int smoothing, boolean band, double deviations) {
		super(smoothing, band, deviations);
		if (period < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("The period must be at least 1: ");
			msg.append(period);
			throw new IllegalArgumentException(msg.toString());
		}
		this.period = period;
	}

	/**
	 * @return The number of bars averaged.
	 */
	public int getPeriod() {
		return period;
	}

	/**
	 * @return The bars before a bar in its window, the period less one.
	 */
	@Override
	protected int getWindowBack() {
		return period - 1;
	}

	/**
	 * @return No bars: the average looks only back.
	 */
	@Override
	protected int getWindowAhead() {
		return 0;
	}

	/**
	 * @param offset The offset of a bar of the window.
	 * @return One, the same weight for every bar.
	 */
	@Override
	protected double weight(int offset) {
		return 1;
	}

	/**
	 * @param bars  The sequence of bars.
	 * @param index The index of a bar.
	 * @return The close.
	 */
	@Override
	protected double priceOf(BarSequence bars, int index) {
		double close = bars.getClose(index);
		return close;
	}

	/**
	 * Computes the average at each bar with a full period behind it.
	 *
	 * @param prices The closes.
	 * @param fits   The averages to set.
	 */
	@Override
	protected void fit(double[] prices, double[] fits) {
		double sum = 0;
		for (int i = 0; i < prices.length; i++) {
			sum += prices[i];
			if (i >= period) {
				sum -= prices[i - period];
			}
			if (i >= period - 1) {
				fits[i] = sum / period;
			}
		}
	}
}
