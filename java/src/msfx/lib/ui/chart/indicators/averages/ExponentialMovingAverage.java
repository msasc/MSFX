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
 * The exponential moving average of the closes, the classic one: the value at
 * a bar the close times a smoothing factor plus the value of the bar before
 * times one less the factor, the factor two divided by the period plus one,
 * and the value at the first bar of the sequence its close.
 * <p>
 * Each value depends on every bar before it, while the chart reads only the
 * bars back an indicator declares. So it declares as its window the bars back
 * after which the weight of the first close, where the average starts, falls
 * below a thousandth: at the first bar shown the start is not seen, and
 * reading from another bar changes the values by less than a thousandth of
 * the gap between that close and the average. With the band, its lines at a
 * number of deviations of the closes from the average over that window,
 * weighted as the average (see {@link AverageIndicator}).
 *
 * @author Miquel Sas
 */
public class ExponentialMovingAverage extends AverageIndicator {

	/**
	 * The weight left to the close where the average starts, at the first bar
	 * beyond the window.
	 */
	private static final double START_WEIGHT = 0.001;

	/**
	 * The period, that gives the smoothing factor.
	 */
	private final int period;
	/**
	 * The smoothing factor, two divided by the period plus one.
	 */
	private final double alpha;
	/**
	 * The bars before a bar in its window.
	 */
	private final int windowBack;
	/**
	 * The weights of the window, from the bar itself, one, back to its oldest
	 * bar, each one less the smoothing factor times the next.
	 */
	private final double[] weights;

	/**
	 * @param period     The period, at least one.
	 * @param smoothing  The number of bars of the weighted average that smooths
	 *                   it, at least one, one for no smoothing.
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations to the lines of the band,
	 *                   greater than zero.
	 * @throws IllegalArgumentException If the period or the smoothing is less
	 *                                  than one or the deviations are not
	 *                                  greater than zero.
	 */
	public ExponentialMovingAverage(int period, int smoothing, boolean band, double deviations) {
		super(smoothing, band, deviations);
		if (period < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("The period must be at least 1: ");
			msg.append(period);
			throw new IllegalArgumentException(msg.toString());
		}
		this.period = period;
		this.alpha = 2.0 / (period + 1);
		double decay = 1 - alpha;
		double bars = Math.log(START_WEIGHT) / Math.log(decay);
		this.windowBack = (int) Math.ceil(bars);
		weights = new double[windowBack + 1];
		double weight = 1;
		for (int k = 0; k <= windowBack; k++) {
			weights[k] = weight;
			weight *= decay;
		}
	}

	/**
	 * @return The period.
	 */
	public int getPeriod() {
		return period;
	}

	/**
	 * @return The bars before a bar in its window, after which the weight of a
	 *         close falls below a thousandth.
	 */
	@Override
	protected int getWindowBack() {
		return windowBack;
	}

	/**
	 * @return No bars: the average looks only back.
	 */
	@Override
	protected int getWindowAhead() {
		return 0;
	}

	/**
	 * @param offset The offset of a bar of the window, from minus the window to
	 *               zero.
	 * @return The weight of the bar in the average, relative to the bar itself.
	 */
	@Override
	protected double weight(int offset) {
		return weights[-offset];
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
	 * Computes the average at every bar, starting at the close of the first.
	 *
	 * @param prices The closes.
	 * @param fits   The averages to set.
	 */
	@Override
	protected void fit(double[] prices, double[] fits) {
		if (prices.length == 0) {
			return;
		}
		double average = prices[0];
		fits[0] = average;
		for (int i = 1; i < prices.length; i++) {
			average = alpha * prices[i] + (1 - alpha) * average;
			fits[i] = average;
		}
	}
}
