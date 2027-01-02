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
 * An object of the position: a price of it, drawn as a continuous level from side
 * to side. Its sheet is empty when out. The image always holds the level.
 *
 * @author Miquel Sas
 */
public abstract class PositionObject extends ImageObject {

	/**
	 * @param name The name shown.
	 */
	protected PositionObject(Text name) {
		super(name);
	}

	/**
	 * @param position The position.
	 * @return The price of the level.
	 */
	protected abstract double getPrice(ImagePosition position);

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
	 * @param position The position, or null when out.
	 * @return The level, or minus infinity when out.
	 */
	@Override
	protected double getHighest(int from, int to, ImagePosition position) {
		double highest = position != null ? Math.log(getPrice(position)) : Double.NEGATIVE_INFINITY;
		return highest;
	}

	/**
	 * @param from     The first bar.
	 * @param to       The last one, included.
	 * @param position The position, or null when out.
	 * @return The level, or infinity when out.
	 */
	@Override
	protected double getLowest(int from, int to, ImagePosition position) {
		double lowest = position != null ? Math.log(getPrice(position)) : Double.POSITIVE_INFINITY;
		return lowest;
	}

	/**
	 * Draws the level, and nothing when out.
	 *
	 * @param sheet    The sheet.
	 * @param scale    The scales.
	 * @param from     The first bar of the image.
	 * @param position The position, or null when out.
	 */
	@Override
	protected void draw(Sheet sheet, ImageScale scale, int from, ImagePosition position) {
		if (position == null) {
			return;
		}
		double price = Math.log(getPrice(position));
		int row = scale.rowOf(price);
		sheet.drawRow(row, 1);
	}
}
