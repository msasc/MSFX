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

/**
 * The high to low of each bar, a vertical line one pixel wide.
 *
 * @author Miquel Sas
 */
public class RangesObject extends ImageObject {

	/**
	 * The natural logarithms of the highs.
	 */
	private final double[] highs;
	/**
	 * The natural logarithms of the lows.
	 */
	private final double[] lows;

	/**
	 * @param name The name shown.
	 * @param bars The bars of the series.
	 */
	public RangesObject(Text name, BarSequence bars) {
		super(name);
		int size = bars.size();
		highs = new double[size];
		lows = new double[size];
		for (int i = 0; i < size; i++) {
			highs[i] = Math.log(bars.getHigh(i));
			lows[i] = Math.log(bars.getLow(i));
		}
	}

	/**
	 * @return The first bar of the series.
	 */
	@Override
	protected int getFirst() {
		return 0;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position Not used.
	 * @return The highest high.
	 */
	@Override
	protected double getHighest(int from, int to, ImagePosition position) {
		double highest = Double.NEGATIVE_INFINITY;
		for (int i = from; i <= to; i++) {
			highest = Math.max(highest, highs[i]);
		}
		return highest;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position Not used.
	 * @return The lowest low.
	 */
	@Override
	protected double getLowest(int from, int to, ImagePosition position) {
		double lowest = Double.POSITIVE_INFINITY;
		for (int i = from; i <= to; i++) {
			lowest = Math.min(lowest, lows[i]);
		}
		return lowest;
	}

	/**
	 * Draws the lines.
	 *
	 * @param sheet    The sheet.
	 * @param scale    The scales.
	 * @param from     The first bar of the image.
	 * @param position Not used.
	 */
	@Override
	protected void draw(Sheet sheet, ImageScale scale, int from, ImagePosition position) {
		for (int bar = 0; bar < scale.getCount(); bar++) {
			int column = scale.columnOf(bar);
			int upper = scale.rowOf(highs[from + bar]);
			int lower = scale.rowOf(lows[from + bar]);
			sheet.drawLine(column, upper, column, lower);
		}
	}
}
