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

/**
 * The grid: a continuous horizontal line through the last close, and dotted ones
 * above and below at a fixed distance in units. The scale of an image is fitted to what it holds, so the lines tell
 * how large its moves are: close together in a moved image, far apart in a calm
 * one.
 *
 * @author Miquel Sas
 */
public class GridObject extends ImageObject {

	/**
	 * The columns from a dot to the next one.
	 */
	private static final int DOTS = 4;

	/**
	 * The distance between two lines, in units.
	 */
	private final double distance;

	/**
	 * @param name     The name shown.
	 * @param distance The distance between two lines, in units.
	 */
	public GridObject(Text name, double distance) {
		super(name);
		this.distance = distance;
	}

	/**
	 * @return The first bar of the series.
	 */
	@Override
	protected int getFirst() {
		return 0;
	}

	/**
	 * @param from The first bar.
	 * @param to   The last one, included.
	 * @return Minus infinity, the grid follows the limits.
	 */
	@Override
	protected double getHighest(int from, int to) {
		return Double.NEGATIVE_INFINITY;
	}

	/**
	 * @param from The first bar.
	 * @param to   The last one, included.
	 * @return Infinity, the grid follows the limits.
	 */
	@Override
	protected double getLowest(int from, int to) {
		return Double.POSITIVE_INFINITY;
	}

	/**
	 * Draws the lines.
	 *
	 * @param sheet The sheet.
	 * @param scale The scales.
	 * @param from  The first bar of the image.
	 */
	@Override
	protected void draw(Sheet sheet, ImageScale scale, int from) {
		double step = distance * scale.getUnit();
		double close = scale.getClose();
		// One line more at each side: the sheet leaves out what is out of it.
		int lines = (int) (scale.getReach() / step) + 1;
		for (int line = -lines; line <= lines; line++) {
			int row = scale.rowOf(close + line * step);
			int dots = line == 0 ? 1 : DOTS;
			sheet.drawRow(row, dots);
		}
	}
}
