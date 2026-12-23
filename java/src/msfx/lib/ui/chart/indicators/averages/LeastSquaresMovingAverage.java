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
 * The least-squares moving average of the closes over a number of bars, also
 * known as the linear regression curve: the value at a bar the regression line
 * of the closes of its window, fitted by ordinary least squares, read at the
 * bar itself. On a straight trend it has no lag; in exchange it is noisier
 * than the simple average, and it overshoots at the turns, since as an
 * average its oldest third of the window has negative weights. Computed as
 * three times the weighted moving average less twice the simple one, with
 * running sums. With the band, its lines at a number of deviations of the
 * closes from the curve, every bar of the window with the same weight, as in
 * the regression (see {@link AverageIndicator}).
 *
 * @author Miquel Sas
 */
public class LeastSquaresMovingAverage extends AverageIndicator {

	/**
	 * The number of bars of the regression.
	 */
	private final int period;

	/**
	 * @param period     The number of bars of the regression, at least one.
	 * @param smoothing  The number of bars of the weighted average that smooths
	 *                   it, at least one, one for no smoothing.
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations to the lines of the band,
	 *                   greater than zero.
	 * @throws IllegalArgumentException If the period or the smoothing is less
	 *                                  than one or the deviations are not
	 *                                  greater than zero.
	 */
	public LeastSquaresMovingAverage(int period, int smoothing, boolean band, double deviations) {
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
	 * @return The number of bars of the regression.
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
	 * @return No bars: the curve looks only back.
	 */
	@Override
	protected int getWindowAhead() {
		return 0;
	}

	/**
	 * @param offset The offset of a bar of the window.
	 * @return One, the same weight for every bar, as in the regression.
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
	 * Computes the curve at each bar with a full period behind it, from the
	 * running sums of the simple and the weighted average (see
	 * {@link WeightedMovingAverage}).
	 *
	 * @param prices The closes.
	 * @param fits   The values to set.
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
				double wma = weighted / weightSum;
				double sma = sum / period;
				fits[i] = 3 * wma - 2 * sma;
			}
		}
	}
}
