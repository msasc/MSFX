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

import msfx.lib.app.LibTexts;
import msfx.lib.app.Text;

/**
 * An indicator that fits a price of the bars with a weighted average over a
 * window around or before each bar: the moving average, the trend spine. Its
 * main line is the fit; with the band, two more lines, the fit plus and minus
 * a number of deviations.
 * <p>
 * The deviation is measured against the curve: at each bar, the square root of
 * the mean of the squared residuals, the price less the fit at the same bar,
 * over the window of the bar, weighted with the weights of the fit. A price
 * that follows the curve, as a straight line, gives a band of no width, and a
 * trend alone does not widen it. Since the fit at the edges of a window needs
 * its own window, the band needs twice the bars back and ahead, and at the end
 * of the series its values stay provisional over twice the bars of the fit.
 *
 * @author Miquel Sas
 */
public abstract class AverageIndicator extends Indicator {

	/**
	 * Whether the band is drawn.
	 */
	private final boolean band;
	/**
	 * The number of deviations from the fit to the lines of the band.
	 */
	private final double deviations;

	/**
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations from the fit to the lines of
	 *                   the band, greater than zero.
	 * @throws IllegalArgumentException If the deviations are not greater than
	 *                                  zero.
	 */
	protected AverageIndicator(boolean band, double deviations) {
		if (!(deviations > 0)) {
			StringBuilder msg = new StringBuilder();
			msg.append("The deviations must be greater than 0: ");
			msg.append(deviations);
			throw new IllegalArgumentException(msg.toString());
		}
		this.band = band;
		this.deviations = deviations;
	}

	/**
	 * @return Whether the band is drawn.
	 */
	public boolean hasBand() {
		return band;
	}

	/**
	 * @return The number of deviations from the fit to the lines of the band.
	 */
	public double getDeviations() {
		return deviations;
	}

	/**
	 * @return The bars of the window of a bar before it.
	 */
	protected abstract int getWindowBack();

	/**
	 * @return The bars of the window of a bar after it, zero if the average
	 *         looks only back.
	 */
	protected abstract int getWindowAhead();

	/**
	 * @param offset The offset of a bar of the window from the bar fitted, from
	 *               minus the bars back to the bars ahead of the window.
	 * @return The weight of the bar in the fit.
	 */
	protected abstract double weight(int offset);

	/**
	 * @param bars  The sequence of bars.
	 * @param index The index of a bar.
	 * @return The price of the bar that is fitted.
	 */
	protected abstract double priceOf(BarSequence bars, int index);

	/**
	 * Fits the prices.
	 *
	 * @param prices The prices of the bars.
	 * @param fits   The fits to set, all NaN, left NaN at the bars without
	 *               enough history.
	 */
	protected abstract void fit(double[] prices, double[] fits);

	/**
	 * @return The bars before a bar that its values need: the window, twice with
	 *         the band.
	 */
	@Override
	public int getBarsBack() {
		int back = getWindowBack();
		return band ? 2 * back : back;
	}

	/**
	 * @return The bars after a bar that its values need: the window, twice with
	 *         the band.
	 */
	@Override
	public int getBarsAhead() {
		int ahead = getWindowAhead();
		return band ? 2 * ahead : ahead;
	}

	/**
	 * @return One line, the fit, or three with the band: the fit, the upper
	 *         line and the lower one.
	 */
	@Override
	public int getLineCount() {
		return band ? 3 : 1;
	}

	/**
	 * @param line The line.
	 * @return The name of the line: the curve, the fit, and with the band the
	 *         upper and the lower line.
	 */
	@Override
	public Text getLineName(int line) {
		if (line == 0) {
			return LibTexts.Chart.LINE_CURVE;
		}
		if (line == 1) {
			return LibTexts.Chart.LINE_UPPER;
		}
		return LibTexts.Chart.LINE_LOWER;
	}

	/**
	 * @param line The line.
	 * @return Whether the line is a line of the band.
	 */
	@Override
	public boolean isBand(int line) {
		return line > 0;
	}

	/**
	 * @param line The line.
	 * @return The bars ahead of the window for the fit, and twice for the lines
	 *         of the band.
	 */
	@Override
	public int getProvisionalBars(int line) {
		int ahead = getWindowAhead();
		return line == 0 ? ahead : 2 * ahead;
	}

	/**
	 * Computes the fit and, with the band, its lines.
	 *
	 * @param bars The sequence of bars.
	 * @param data The data to fill.
	 */
	@Override
	public void compute(BarSequence bars, IndicatorData data) {
		int size = bars.size();
		double[] prices = new double[size];
		for (int i = 0; i < size; i++) {
			prices[i] = priceOf(bars, i);
		}
		double[] fits = new double[size];
		Arrays.fill(fits, Double.NaN);
		fit(prices, fits);
		for (int i = 0; i < size; i++) {
			data.set(0, i, fits[i]);
		}
		if (band) {
			computeBand(prices, fits, data);
		}
	}

	/**
	 * Computes the lines of the band at each bar with a fit: the weighted mean
	 * of the squared residuals over the window of the bar, with the residuals
	 * there are, the bars without a fit left out.
	 *
	 * @param prices The prices of the bars.
	 * @param fits   The fits.
	 * @param data   The data to fill.
	 */
	private void computeBand(double[] prices, double[] fits, IndicatorData data) {
		int size = prices.length;
		int back = getWindowBack();
		int ahead = getWindowAhead();
		for (int i = 0; i < size; i++) {
			double fit = fits[i];
			if (Double.isNaN(fit)) {
				continue;
			}
			int from = Math.max(0, i - back);
			int to = Math.min(size - 1, i + ahead);
			double sum = 0;
			double weightSum = 0;
			for (int j = from; j <= to; j++) {
				if (Double.isNaN(fits[j])) {
					continue;
				}
				double residual = prices[j] - fits[j];
				double weight = weight(j - i);
				sum += weight * residual * residual;
				weightSum += weight;
			}
			double deviation = Math.sqrt(sum / weightSum);
			double offset = deviations * deviation;
			data.set(1, i, fit + offset);
			data.set(2, i, fit - offset);
		}
	}
}
