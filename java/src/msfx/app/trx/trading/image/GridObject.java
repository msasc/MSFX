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

import java.util.ArrayList;
import java.util.List;

import msfx.lib.app.Text;

/**
 * The grid: a continuous horizontal line through the last close, and dotted ones
 * at round percentages from it, the same above and below. The interval is the same
 * in all the images, so the lines tell how large the moves are: close together in
 * a moved image, far apart in a calm one.
 *
 * @author Miquel Sas
 */
public class GridObject extends ImageObject {

	/**
	 * The columns from a dot to the next one.
	 */
	private static final int DOTS = 4;

	/**
	 * The interval between two lines, as a fraction of the last close.
	 */
	private final double interval;

	/**
	 * @param name     The name shown.
	 * @param interval The interval between two lines, as a fraction of the last
	 *                 close, greater than zero: 0.01 is 1 %.
	 */
	public GridObject(Text name, double interval) {
		super(name);
		if (!(interval > 0)) {
			throw new IllegalArgumentException("The interval of a grid must be greater than zero");
		}
		this.interval = interval;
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
	 * @return Minus infinity, the grid follows the limits.
	 */
	@Override
	protected double getHighest(int from, int to, ImagePosition position) {
		return Double.NEGATIVE_INFINITY;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position Not used.
	 * @return Infinity, the grid follows the limits.
	 */
	@Override
	protected double getLowest(int from, int to, ImagePosition position) {
		return Double.POSITIVE_INFINITY;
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
		List<Level> levels = getLevels(scale);
		for (Level level : levels) {
			int dots = level.change() == 0 ? 1 : DOTS;
			sheet.drawRow(level.row(), dots);
		}
	}

	/**
	 * Returns the lines of the grid.
	 *
	 * @param scale The scales of the image.
	 * @return The lines inside the image, from the last close outwards.
	 */
	@Override
	public List<Level> getLevels(ImageScale scale) {
		List<Level> levels = new ArrayList<>();
		addLevel(levels, scale, 0);
		// A rise reaches further in percentage than a fall. One line more: those
		// out of the image are left out.
		double highest = Math.expm1(scale.getReach());
		int lines = (int) (highest / interval) + 1;
		for (int line = 1; line <= lines; line++) {
			addLevel(levels, scale, line * interval);
			addLevel(levels, scale, -line * interval);
		}
		return levels;
	}

	/**
	 * Adds a line, if it is inside the image.
	 *
	 * @param levels The lines.
	 * @param scale  The scales of the image.
	 * @param change The change from the last close, as a fraction.
	 */
	private static void addLevel(List<Level> levels, ImageScale scale, double change) {
		if (change <= -1) {
			// A price never falls so much.
			return;
		}
		double move = Math.log1p(change);
		int row = scale.rowOf(scale.getClose() + move);
		if (scale.isInside(row)) {
			levels.add(new Level(row, change));
		}
	}
}
