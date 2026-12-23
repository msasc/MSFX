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
 * The trend spine, a centered fit of the prices: the value at a bar the mean
 * of the prices of the bars around it, before and after, weighted by a
 * Gaussian bell, a Gaussian kernel smoother. The price of a bar is the mean of
 * its open, high, low and close: the steadiest estimate of its level, the
 * least moved by a spike, and the middle of the bar, where the line is drawn.
 * <p>
 * The period is the number of bars of the window: the half width is half the
 * period, so the window holds the bar, the half width before it and the half
 * width after it (an even period is taken as the next odd one); the standard
 * deviation of the bell is a sixth of the window, so the weights fall to about
 * one percent at its ends. Near the ends of the sequence the window is cut to
 * the bars there are and the weights of those bars are rescaled to add up to
 * one. At the end of the series, the values of the last half width of bars are
 * provisional: they change as new bars come. With the band, its lines at a
 * number of deviations of the prices from the fit (see
 * {@link AverageIndicator}).
 *
 * @author Miquel Sas
 */
public class TrendSpine extends AverageIndicator {

	/**
	 * The number of bars of the window.
	 */
	private final int period;
	/**
	 * The number of bars at each side of a bar in its window.
	 */
	private final int halfWidth;
	/**
	 * The weights of the window, from the first bar before to the last bar
	 * after, the bar itself in the middle.
	 */
	private final double[] weights;

	/**
	 * @param period     The number of bars of the window, at least three.
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations to the lines of the band,
	 *                   greater than zero.
	 * @throws IllegalArgumentException If the period is less than three or the
	 *                                  deviations are not greater than zero.
	 */
	public TrendSpine(int period, boolean band, double deviations) {
		super(1, band, deviations);
		if (period < 3) {
			StringBuilder msg = new StringBuilder();
			msg.append("The period must be at least 3: ");
			msg.append(period);
			throw new IllegalArgumentException(msg.toString());
		}
		this.period = period;
		this.halfWidth = period / 2;
		int window = 2 * halfWidth + 1;
		double sigma = window / 6.0;
		weights = new double[window];
		for (int k = -halfWidth; k <= halfWidth; k++) {
			double z = k / sigma;
			double weight = Math.exp(-0.5 * z * z);
			weights[k + halfWidth] = weight;
		}
	}

	/**
	 * @return The number of bars of the window.
	 */
	public int getPeriod() {
		return period;
	}

	/**
	 * @return The bars before a bar in its window, the half width.
	 */
	@Override
	protected int getWindowBack() {
		return halfWidth;
	}

	/**
	 * @return The bars after a bar in its window, the half width.
	 */
	@Override
	protected int getWindowAhead() {
		return halfWidth;
	}

	/**
	 * @param offset The offset of a bar of the window.
	 * @return The weight of the Gaussian bell.
	 */
	@Override
	protected double weight(int offset) {
		return weights[offset + halfWidth];
	}

	/**
	 * @param bars  The sequence of bars.
	 * @param index The index of a bar.
	 * @return The mean of its open, high, low and close.
	 */
	@Override
	protected double priceOf(BarSequence bars, int index) {
		double open = bars.getOpen(index);
		double high = bars.getHigh(index);
		double low = bars.getLow(index);
		double close = bars.getClose(index);
		double price = (open + high + low + close) / 4;
		return price;
	}

	/**
	 * Computes the fit at every bar, with the window cut near the ends of the
	 * sequence.
	 *
	 * @param prices The prices.
	 * @param fits   The fits to set.
	 */
	@Override
	protected void fit(double[] prices, double[] fits) {
		int size = prices.length;
		for (int i = 0; i < size; i++) {
			int from = Math.max(0, i - halfWidth);
			int to = Math.min(size - 1, i + halfWidth);
			double sum = 0;
			double weightSum = 0;
			for (int j = from; j <= to; j++) {
				double weight = weights[j - i + halfWidth];
				sum += weight * prices[j];
				weightSum += weight;
			}
			fits[i] = sum / weightSum;
		}
	}
}
