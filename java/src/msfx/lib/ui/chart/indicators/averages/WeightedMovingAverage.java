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
 * The weighted moving average of the closes over a number of bars, the weights
 * falling in a straight line into the past: the close of the bar with the
 * weight of the period, the bar before it with the period less one, down to
 * the oldest bar of the window with one, divided by the sum of the weights.
 * Its lag on a straight trend is a third of the period less one, against a
 * half for the simple average: it is the regression line of the window read a
 * third of the window back. Computed with running sums. With the band, its
 * lines at a number of deviations of the closes from the average, weighted as
 * the average (see {@link AverageIndicator}).
 *
 * @author Miquel Sas
 */
public class WeightedMovingAverage extends AverageIndicator {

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
	public WeightedMovingAverage(int period, int smoothing, boolean band, double deviations) {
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
	 * @param offset The offset of a bar of the window, from one less than minus
	 *               the period to zero.
	 * @return The period for the bar itself, one less for each bar back.
	 */
	@Override
	protected double weight(int offset) {
		return period + offset;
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
	 * Computes the average at each bar with a full period behind it. The
	 * weighted sum of a bar is the one of the bar before plus the period times
	 * its close, less the plain sum of the window of the bar before, since each
	 * bar of that window loses one of weight and the oldest leaves.
	 *
	 * @param prices The closes.
	 * @param fits   The averages to set.
	 */
	@Override
	protected void fit(double[] prices, double[] fits) {
		double weightSum = period * (period + 1) / 2.0;
		double sum = 0;
		double weighted = 0;
		for (int i = 0; i < prices.length; i++) {
			weighted += period * prices[i] - sum;
			sum += prices[i];
			if (i >= period) {
				sum -= prices[i - period];
			}
			if (i >= period - 1) {
				fits[i] = weighted / weightSum;
			}
		}
	}
}
