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
 * The entry of the position: its level, and a circle at its bar if it is within
 * the image. An entry older than the image keeps only its level.
 *
 * @author Miquel Sas
 */
public class EntryObject extends PositionObject {

	/**
	 * The radius of the circle, in pixels.
	 */
	private static final int RADIUS = 4;

	/**
	 * @param name The name shown.
	 */
	public EntryObject(Text name) {
		super(name);
	}

	/**
	 * @param position The position.
	 * @return The price of its entry.
	 */
	@Override
	protected double getPrice(ImagePosition position) {
		return position.entry();
	}

	/**
	 * Draws the level and the circle, and nothing when out.
	 *
	 * @param sheet    The sheet.
	 * @param scale    The scales.
	 * @param from     The first bar of the image.
	 * @param position The position, or null when out.
	 */
	@Override
	protected void draw(Sheet sheet, ImageScale scale, int from, ImagePosition position) {
		super.draw(sheet, scale, from, position);
		if (position == null || position.entryIndex() < from) {
			return;
		}
		int column = scale.columnOf(position.entryIndex() - from);
		int row = scale.rowOf(Math.log(position.entry()));
		sheet.drawCircle(column, row, RADIUS);
	}
}
