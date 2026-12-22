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

import msfx.lib.app.Text;

/**
 * The root of the indicators on the series of bars: the computation, without
 * JavaFX, of one or more lines from a sequence of bars, drawn by an
 * {@link IndicatorLayer}.
 * <p>
 * An indicator works on bars, not on slots: an average of 30 bars averages the
 * last 30 bars, however many empty slots lie between them. To give a value at
 * the first visible bar it needs some bars before it, its bars back; the layer
 * reads them before the visible part, and the bars without enough history get
 * no value, or a value with the bars there are. A centered indicator also needs
 * bars after a bar, its bars ahead, read after the visible part; at the end of
 * the series the values of its last bars ahead are provisional, they change as
 * new bars come.
 *
 * @author Miquel Sas
 */
public abstract class Indicator {

	/**
	 * Creates the indicator.
	 */
	protected Indicator() {
	}

	/**
	 * @return The number of bars before a bar that its value needs.
	 */
	public abstract int getBarsBack();

	/**
	 * @return The number of bars after a bar that its value needs, zero if the
	 *         indicator looks only back.
	 */
	public abstract int getBarsAhead();

	/**
	 * @return The number of lines of the indicator.
	 */
	public abstract int getLineCount();

	/**
	 * @param line The line.
	 * @return The name of the line, short, shown with its values by the ruler.
	 */
	public abstract Text getLineName(int line);

	/**
	 * @param line The line.
	 * @return Whether the line is a band around the main line, drawn fainter.
	 */
	public abstract boolean isBand(int line);

	/**
	 * @param line The line.
	 * @return The number of last bars of the series whose values of the line are
	 *         provisional, they change as new bars come; zero if the line looks
	 *         only back.
	 */
	public abstract int getProvisionalBars(int line);

	/**
	 * Computes the values of the lines over a sequence of bars, leaving NaN the
	 * bars without enough history, or computing them with the bars there are.
	 *
	 * @param bars The sequence of bars.
	 * @param data The data to fill, all NaN, with the lines of the indicator and
	 *             one value per bar.
	 */
	public abstract void compute(BarSequence bars, IndicatorData data);

	/**
	 * Computes the values of the last bars up to a bar as they were known at it:
	 * on the bars up to that bar alone, with the bars back the first of them
	 * needs, as a chart that ended at the bar would show them. The values of the
	 * bars far enough back are final, those of the last bars of each line
	 * provisional (see {@link #getProvisionalBars(int)}), what a forecast is
	 * given at the bar.
	 *
	 * @param bars  The sequence of bars.
	 * @param t     The index of the bar.
	 * @param count The number of bars, up to the bar included.
	 * @return The values of the bars from t - count + 1 to t, in this order, NaN
	 *         for the bars before the first bar of the sequence.
	 */
	public IndicatorData computeKnownAt(BarSequence bars, int t, int count) {
		int first = t - count + 1;
		int back = getBarsBack();
		int from = Math.max(0, first - back);
		BarSequence known = bars.range(from, t + 1);
		int lines = getLineCount();
		IndicatorData computed = new IndicatorData(lines, known.size());
		compute(known, computed);
		IndicatorData data = new IndicatorData(lines, count);
		for (int k = 0; k < count; k++) {
			int index = first + k - from;
			if (index < 0) {
				continue;
			}
			for (int line = 0; line < lines; line++) {
				double value = computed.get(line, index);
				data.set(line, k, value);
			}
		}
		return data;
	}
}
