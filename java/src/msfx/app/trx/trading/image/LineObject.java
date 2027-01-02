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

import msfx.lib.app.Text;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.IndicatorData;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;

/**
 * A line through the value of each bar, one pixel wide: the closes, or an average
 * of the chart that looks only back.
 *
 * @author Miquel Sas
 */
public class LineObject extends ImageObject {

	/**
	 * The values, natural logarithms, NaN until the line is known.
	 */
	private final double[] values;
	/**
	 * The first bar where the line is known.
	 */
	private final int first;

	/**
	 * Creates the line of the closes.
	 *
	 * @param name The name shown.
	 * @param bars The bars of the series.
	 */
	public LineObject(Text name, BarSequence bars) {
		super(name);
		int size = bars.size();
		values = new double[size];
		for (int i = 0; i < size; i++) {
			values[i] = Math.log(bars.getClose(i));
		}
		first = 0;
	}

	/**
	 * Creates the line of an average, computed by the indicator of the chart.
	 *
	 * @param name    The name shown.
	 * @param bars    The bars of the series.
	 * @param average The average.
	 * @throws IllegalArgumentException If the average needs bars ahead: it would
	 *                                  show what is not known yet.
	 */
	public LineObject(Text name, BarSequence bars, AverageIndicator average) {
		super(name);
		if (average.getBarsAhead() > 0) {
			throw new IllegalArgumentException("An average of an image can not look ahead");
		}
		int size = bars.size();
		IndicatorData data = new IndicatorData(average.getLineCount(), size);
		average.compute(bars, data);
		values = new double[size];
		for (int i = 0; i < size; i++) {
			values[i] = Math.log(data.get(0, i));
		}
		first = average.getBarsBack();
	}

	/**
	 * @return The first bar where the line is known.
	 */
	@Override
	protected int getFirst() {
		return first;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position Not used.
	 * @return The highest value.
	 */
	@Override
	protected double getHighest(int from, int to, ImagePosition position) {
		double highest = Double.NEGATIVE_INFINITY;
		for (int i = from; i <= to; i++) {
			highest = Math.max(highest, values[i]);
		}
		return highest;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position Not used.
	 * @return The lowest value.
	 */
	@Override
	protected double getLowest(int from, int to, ImagePosition position) {
		double lowest = Double.POSITIVE_INFINITY;
		for (int i = from; i <= to; i++) {
			lowest = Math.min(lowest, values[i]);
		}
		return lowest;
	}

	/**
	 * Draws the line.
	 *
	 * @param sheet    The sheet.
	 * @param scale    The scales.
	 * @param from     The first bar of the image.
	 * @param position Not used.
	 */
	@Override
	protected void draw(Sheet sheet, ImageScale scale, int from, ImagePosition position) {
		int columnBefore = scale.columnOf(0);
		int rowBefore = scale.rowOf(values[from]);
		for (int bar = 0; bar < scale.getCount(); bar++) {
			int column = scale.columnOf(bar);
			int row = scale.rowOf(values[from + bar]);
			sheet.drawLine(columnBefore, rowBefore, column, row);
			columnBefore = column;
			rowBefore = row;
		}
	}
}
