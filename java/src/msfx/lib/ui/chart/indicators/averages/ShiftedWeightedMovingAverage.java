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

import msfx.lib.app.LibTexts;
import msfx.lib.app.Text;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorData;

/**
 * A weighted moving average of the closes and the same average moved towards
 * the price: at each bar, the average plus a factor of the shift, the mean of
 * the differences, the close less the average at the same bar, over the last
 * bars of the shift period.
 * <p>
 * The differences can be taken from a fast weighted average of the closes, with
 * its own smoothing, instead of the closes, so less of the noise of the price
 * reaches the shifted line. The closes are the fast average of one bar.
 * <p>
 * The differences keep their sign, so the shifted line is below the average
 * while the closes have been mostly below it, and above it while they have been
 * mostly above; the two lines cross where the mean difference changes its sign,
 * whatever the factor. On a straight trend the shift from the closes is the lag
 * of the average, so the factor is the share of the lag removed: with one, none
 * is left. From a fast average, with one, the lag of the fast average is left.
 *
 * @author Miquel Sas
 */
public class ShiftedWeightedMovingAverage extends Indicator {

	/**
	 * The average, without band.
	 */
	private final WeightedMovingAverage average;
	/**
	 * The fast average the differences are taken from, without band, of one bar
	 * for the closes.
	 */
	private final WeightedMovingAverage fast;
	/**
	 * The number of bars whose differences are averaged.
	 */
	private final int shiftPeriod;
	/**
	 * The factor of the mean difference added to the average.
	 */
	private final double factor;

	/**
	 * Creates the indicator with the differences taken from the closes.
	 *
	 * @param period      The number of bars of the average, at least one.
	 * @param smoothing   The number of bars of the weighted average that smooths
	 *                    it, at least one, one for no smoothing.
	 * @param shiftPeriod The number of bars whose differences are averaged, at
	 *                    least one.
	 * @param factor      The factor of the mean difference added to the average,
	 *                    greater than zero.
	 * @throws IllegalArgumentException If the period, the smoothing or the shift
	 *                                  period is less than one or the factor is
	 *                                  not greater than zero.
	 */
	public ShiftedWeightedMovingAverage(int period, int smoothing, int shiftPeriod, double factor) {
		this(period, smoothing, 1, 1, shiftPeriod, factor);
	}

	/**
	 * Creates the indicator with the differences taken from a fast average.
	 *
	 * @param period        The number of bars of the average, at least one.
	 * @param smoothing     The number of bars of the weighted average that
	 *                      smooths it, at least one, one for no smoothing.
	 * @param fastPeriod    The number of bars of the fast average, at least one,
	 *                      one for the closes.
	 * @param fastSmoothing The number of bars of the weighted average that
	 *                      smooths the fast one, at least one, one for no
	 *                      smoothing.
	 * @param shiftPeriod   The number of bars whose differences are averaged, at
	 *                      least one.
	 * @param factor        The factor of the mean difference added to the
	 *                      average, greater than zero.
	 * @throws IllegalArgumentException If a period or a smoothing is less than
	 *                                  one or the factor is not greater than
	 *                                  zero.
	 */
	public ShiftedWeightedMovingAverage(int period, int smoothing, int fastPeriod, int fastSmoothing, int shiftPeriod,
			double factor) {
		if (shiftPeriod < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("The shift period must be at least 1: ");
			msg.append(shiftPeriod);
			throw new IllegalArgumentException(msg.toString());
		}
		if (!(factor > 0)) {
			StringBuilder msg = new StringBuilder();
			msg.append("The factor must be greater than 0: ");
			msg.append(factor);
			throw new IllegalArgumentException(msg.toString());
		}
		// The deviations are those of a band that is not drawn.
		this.average = new WeightedMovingAverage(period, smoothing, false, 1);
		this.fast = new WeightedMovingAverage(fastPeriod, fastSmoothing, false, 1);
		this.shiftPeriod = shiftPeriod;
		this.factor = factor;
	}

	/**
	 * @return The bars before a bar that a difference needs, those of the longer
	 *         of the two averages.
	 */
	private int getDifferenceBack() {
		int averageBack = average.getBarsBack();
		int fastBack = fast.getBarsBack();
		return Math.max(averageBack, fastBack);
	}

	/**
	 * @return The bars before a bar that its values need: those of the oldest
	 *         difference of the shift.
	 */
	@Override
	public int getBarsBack() {
		int back = getDifferenceBack();
		return back + shiftPeriod - 1;
	}

	/**
	 * @return No bars: both lines look only back.
	 */
	@Override
	public int getBarsAhead() {
		return 0;
	}

	/**
	 * @return Two lines, the average and the shifted one.
	 */
	@Override
	public int getLineCount() {
		return 2;
	}

	/**
	 * @param line The line.
	 * @return The name of the line: the curve, the average, or the shifted line.
	 */
	@Override
	public Text getLineName(int line) {
		return line == 0 ? LibTexts.Chart.LINE_CURVE : LibTexts.Chart.LINE_SHIFTED;
	}

	/**
	 * @param line The line.
	 * @return True for the shifted line, drawn fainter than the average as the
	 *         lines of a band, to tell them apart.
	 */
	@Override
	public boolean isBand(int line) {
		return line > 0;
	}

	/**
	 * @param line The line.
	 * @return No bars: both lines look only back.
	 */
	@Override
	public int getProvisionalBars(int line) {
		return 0;
	}

	/**
	 * Computes the average, and the shifted line at each bar with a full shift
	 * period of differences behind it, their mean computed with a running sum.
	 *
	 * @param bars The sequence of bars.
	 * @param data The data to fill.
	 */
	@Override
	public void compute(BarSequence bars, IndicatorData data) {
		average.compute(bars, data);
		int size = bars.size();
		IndicatorData fastData = new IndicatorData(fast.getLineCount(), size);
		fast.compute(bars, fastData);
		int first = getDifferenceBack();
		double[] differences = new double[size];
		double sum = 0;
		for (int i = first; i < size; i++) {
			double fastValue = fastData.get(0, i);
			double value = data.get(0, i);
			differences[i] = fastValue - value;
			sum += differences[i];
			int count = i - first + 1;
			if (count > shiftPeriod) {
				sum -= differences[i - shiftPeriod];
			}
			if (count >= shiftPeriod) {
				double shift = sum / shiftPeriod;
				data.set(1, i, value + factor * shift);
			}
		}
	}
}
