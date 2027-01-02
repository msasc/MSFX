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

import java.util.List;

import msfx.lib.app.Text;

/**
 * The root of the objects of an image, each one drawn on its own sheet: the
 * closes, an average, the grid. An object is defined only here, for the player
 * and for the training: a new one is a new class, added to the list of the
 * {@link ImagePainter}.
 * <p>
 * An object is created over a whole series and calculates then what it needs at
 * every bar. The value at a bar can use that bar and those before it, never
 * those that come after. The values are the natural logarithms of the prices. The
 * position, which depends on who trades, is given with each image; the objects of
 * the market do not look at it.
 *
 * @author Miquel Sas
 */
public abstract class ImageObject {

	/**
	 * The name shown.
	 */
	private final Text name;

	/**
	 * @param name The name shown.
	 */
	protected ImageObject(Text name) {
		this.name = name;
	}

	/**
	 * @return The name shown.
	 */
	public Text getName() {
		return name;
	}

	/**
	 * @return The first bar of the series where the object is known.
	 */
	protected abstract int getFirst();

	/**
	 * @param from     The first bar of an image.
	 * @param to       The last one, included.
	 * @param position The position, or null when out.
	 * @return The highest value of the object, that the image has to hold, or minus
	 *         infinity if it takes no part in the limits.
	 */
	protected abstract double getHighest(int from, int to, ImagePosition position);

	/**
	 * @param from     The first bar of an image.
	 * @param to       The last one, included.
	 * @param position The position, or null when out.
	 * @return The lowest value of the object, that the image has to hold, or
	 *         infinity if it takes no part in the limits.
	 */
	protected abstract double getLowest(int from, int to, ImagePosition position);

	/**
	 * Draws the object.
	 *
	 * @param sheet    The sheet, empty.
	 * @param scale    The scales, of the bars and of the prices.
	 * @param from     The first bar of the image.
	 * @param position The position, or null when out.
	 */
	protected abstract void draw(Sheet sheet, ImageScale scale, int from, ImagePosition position);

	/**
	 * Returns the horizontal levels of the object, whose numbers are shown beside the
	 * image. By default, none.
	 *
	 * @param scale The scales of the image.
	 * @return The levels inside the image, the most important first.
	 */
	public List<Level> getLevels(ImageScale scale) {
		return List.of();
	}
}
