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

import java.util.Arrays;

import msfx.lib.app.LibTexts;
import msfx.lib.app.Text;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorData;

/**
 * An indicator that fits a price of the bars with a weighted average over a
 * window around or before each bar: the moving averages, the trend spine. Its
 * main line is the fit; with the band, two more lines, the fit plus and minus
 * a number of deviations.
 * <p>
 * The fit can be smoothed by a second pass, a weighted moving average of the
 * fits over a number of bars, the smoothing: its weights are all positive, so
 * it adds no overshoot, it adds the least lag of those averages, a third of the
 * smoothing less one, and its weights fall to nothing at the old end, so a bar
 * leaving its window makes no jump. A smoothing of one leaves the fit as it is.
 * <p>
 * The deviation is measured against the curve: at each bar, the square root of
 * the mean of the squared residuals, the price less the curve at the same bar,
 * over the window of the bar, weighted with the weights of the curve, those of
 * the fit combined with those of the smoothing, how much each price counts in
 * it. A price that follows the curve, as a straight line, gives a band of no
 * width, and a trend alone does not widen it. Since the curve at the edges of
 * a window needs its own window, the band needs twice the bars back and ahead,
 * and at the end of the series its values stay provisional over twice the bars
 * of the fit.
 *
 * @author Miquel Sas
 */
public abstract class AverageIndicator extends Indicator {

	/**
	 * The number of bars of the weighted average that smooths the fit, one for
	 * no smoothing.
	 */
	private final int smoothing;
	/**
	 * Whether the band is drawn.
	 */
	private final boolean band;
	/**
	 * The number of deviations from the fit to the lines of the band.
	 */
	private final double deviations;

	/**
	 * @param smoothing  The number of bars of the weighted average that smooths
	 *                   the fit, at least one, one for no smoothing.
	 * @param band       Whether the band is drawn.
	 * @param deviations The number of deviations from the fit to the lines of
	 *                   the band, greater than zero.
	 * @throws IllegalArgumentException If the smoothing is less than one or the
	 *                                  deviations are not greater than zero.
	 */
	protected AverageIndicator(int smoothing, boolean band, double deviations) {
		if (smoothing < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("The smoothing must be at least 1: ");
			msg.append(smoothing);
			throw new IllegalArgumentException(msg.toString());
		}
		if (!(deviations > 0)) {
			StringBuilder msg = new StringBuilder();
			msg.append("The deviations must be greater than 0: ");
			msg.append(deviations);
			throw new IllegalArgumentException(msg.toString());
		}
		this.smoothing = smoothing;
		this.band = band;
		this.deviations = deviations;
	}

	/**
	 * @return The number of bars of the weighted average that smooths the fit,
	 *         one for no smoothing.
	 */
	public int getSmoothing() {
		return smoothing;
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
	 * @return The bars of the window of the curve before a bar: those of the fit
	 *         and those of the smoothing.
	 */
	private int getCurveBack() {
		int back = getWindowBack();
		int curveBack = back + smoothing - 1;
		return curveBack;
	}

	/**
	 * @return The bars before a bar that its values need: the window of the
	 *         curve, twice with the band.
	 */
	@Override
	public int getBarsBack() {
		int back = getCurveBack();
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
	 * Computes the fit, smoothed if asked, and, with the band, its lines.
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
		double[] curve = fits;
		if (smoothing > 1) {
			curve = smooth(fits);
		}
		for (int i = 0; i < size; i++) {
			data.set(0, i, curve[i]);
		}
		if (band) {
			computeBand(prices, curve, data);
		}
	}

	/**
	 * Smooths the fits with a weighted moving average of the smoothing: the
	 * weight of the smoothing for the fit of the bar, one less for each bar
	 * back.
	 *
	 * @param fits The fits, NaN at the bars without enough history.
	 * @return The curve, NaN where a fit of the window of the smoothing is NaN.
	 */
	private double[] smooth(double[] fits) {
		int size = fits.length;
		double[] curve = new double[size];
		double weightSum = smoothing * (smoothing + 1) / 2.0;
		for (int i = 0; i < size; i++) {
			if (i < smoothing - 1) {
				curve[i] = Double.NaN;
				continue;
			}
			double weighted = 0;
			for (int s = 0; s < smoothing; s++) {
				weighted += (smoothing - s) * fits[i - s];
			}
			curve[i] = weighted / weightSum;
		}
		return curve;
	}

	/**
	 * Returns the weights of the prices in the curve, from the first bar of its
	 * window before the bar to the last after it: the weights of the fit
	 * combined with those of the smoothing, a price weighing in the fit of each
	 * bar of the window of the smoothing. Without smoothing, the weights of the
	 * fit.
	 *
	 * @return The weights, the first at the offset minus the bars back of the
	 *         curve.
	 */
	private double[] curveWeights() {
		int back = getWindowBack();
		int ahead = getWindowAhead();
		int curveBack = getCurveBack();
		double[] weights = new double[curveBack + ahead + 1];
		for (int offset = -curveBack; offset <= ahead; offset++) {
			double weight = 0;
			for (int s = 0; s < smoothing; s++) {
				int fitOffset = offset + s;
				if (fitOffset < -back || fitOffset > ahead) {
					continue;
				}
				weight += (smoothing - s) * weight(fitOffset);
			}
			weights[offset + curveBack] = weight;
		}
		return weights;
	}

	/**
	 * Returns how much each price weighs in the curve at a bar, for a curve that
	 * looks only back: the value of the curve at the bar, as known at it, is the
	 * sum of the prices of its window by their weights. They are measured, not
	 * taken from the weights of the band: the curve at the last bar of a window
	 * whose prices are all zero but one, which is one. The exponential average
	 * starts at the first bar of its window, which takes the weight of all the
	 * bars before it.
	 *
	 * @return The weights, the bar itself first, then the bars before it, as many
	 *         as the bars back of the curve; their sum is one.
	 */
	public double[] getWeights() {
		int size = getCurveBack() + 1;
		int last = size - 1;
		double[] weights = new double[size];
		for (int k = 0; k < size; k++) {
			double[] prices = new double[size];
			prices[last - k] = 1;
			double[] fits = new double[size];
			Arrays.fill(fits, Double.NaN);
			fit(prices, fits);
			double[] curve = fits;
			if (smoothing > 1) {
				curve = smooth(fits);
			}
			weights[k] = curve[last];
		}
		return weights;
	}

	/**
	 * Computes the lines of the band at each bar with a value of the curve: the
	 * weighted mean of the squared residuals over the window of the curve at
	 * the bar, with the residuals there are, the bars without a value left out.
	 *
	 * @param prices The prices of the bars.
	 * @param curve  The values of the curve.
	 * @param data   The data to fill.
	 */
	private void computeBand(double[] prices, double[] curve, IndicatorData data) {
		int size = prices.length;
		int back = getCurveBack();
		int ahead = getWindowAhead();
		double[] weights = curveWeights();
		for (int i = 0; i < size; i++) {
			double value = curve[i];
			if (Double.isNaN(value)) {
				continue;
			}
			int from = Math.max(0, i - back);
			int to = Math.min(size - 1, i + ahead);
			double sum = 0;
			double weightSum = 0;
			for (int j = from; j <= to; j++) {
				if (Double.isNaN(curve[j])) {
					continue;
				}
				double residual = prices[j] - curve[j];
				double weight = weights[j - i + back];
				sum += weight * residual * residual;
				weightSum += weight;
			}
			double deviation = Math.sqrt(sum / weightSum);
			double offset = deviations * deviation;
			data.set(1, i, value + offset);
			data.set(2, i, value - offset);
		}
	}
}
