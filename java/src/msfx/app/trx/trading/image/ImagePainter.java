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

import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * Builds the images that the trading agent sees, the same for the player and for
 * the training: the chart at the close of a bar with a number of bars back, a
 * sheet for each object of a list. Without JavaFX and without prices or dates.
 * <p>
 * An image is drawn at any size, like a chart: each bar takes its share of the
 * width, and the lines are always one pixel wide.
 * <p>
 * The last close is always at the middle of the height, and the image reaches the
 * same distance above and below: enough to see the highest and the lowest value
 * of the objects, with a margin of a unit (see {@link RangeUnit}). The averages
 * count too: at the left edge they come from bars before the image, and may be
 * beyond all its prices.
 * <p>
 * An image depends only on its bar and the position given, and drawing one changes nothing here, so
 * several threads can draw at once.
 *
 * @author Miquel Sas
 */
public class ImagePainter {

	/**
	 * The margin beyond the value farthest from the last close, in units.
	 */
	private static final double MARGIN = 1;

	/**
	 * The natural logarithms of the closes.
	 */
	private final double[] closes;
	/**
	 * The unit of each bar, as a logarithm.
	 */
	private final double[] units;
	/**
	 * The objects, a sheet for each one.
	 */
	private final List<ImageObject> objects;
	/**
	 * The bars of an image.
	 */
	private final int count;

	/**
	 * @param bars    The bars of the series.
	 * @param units   The unit of each bar.
	 * @param objects The objects, created over the same bars.
	 * @param count   The bars of an image, those back included, at least two.
	 */
	public ImagePainter(BarSequence bars, double[] units, List<ImageObject> objects, int count) {
		if (count < 2) {
			throw new IllegalArgumentException("An image needs two bars at least");
		}
		int size = bars.size();
		this.closes = new double[size];
		this.units = new double[size];
		for (int i = 0; i < size; i++) {
			this.closes[i] = Math.log(bars.getClose(i));
			this.units[i] = Math.log1p(units[i]);
		}
		this.objects = objects;
		this.count = count;
	}

	/**
	 * @return The objects, a sheet for each one, in the order of the sheets.
	 */
	public List<ImageObject> getObjects() {
		return objects;
	}

	/**
	 * @return The first bar with an image: every object is known from its left
	 *         edge, and the unit at the bar. Beyond {@link #getLast()} if the
	 *         series is too short.
	 */
	public int getFirst() {
		int known = 0;
		for (ImageObject object : objects) {
			known = Math.max(known, object.getFirst());
		}
		int first = Math.max(known + count - 1, RangeUnit.FIRST);
		return first;
	}

	/**
	 * @return The last bar with an image, that of the series.
	 */
	public int getLast() {
		return closes.length - 1;
	}

	/**
	 * Draws the image of a bar without a position, with what is known at its close.
	 *
	 * @param index  The bar, from the first one to the last one with an image.
	 * @param width  The width of the image, in pixels.
	 * @param height The height of the image, in pixels, at least three.
	 * @return The sheets, in the order of the objects.
	 */
	public List<Sheet> draw(int index, int width, int height) {
		List<Sheet> sheets = draw(index, null, width, height);
		return sheets;
	}

	/**
	 * Draws the image of a bar, with what is known at its close.
	 *
	 * @param index    The bar, from the first one to the last one with an image.
	 * @param position The position, or null when out.
	 * @param width    The width of the image, in pixels.
	 * @param height   The height of the image, in pixels, at least three.
	 * @return The sheets, in the order of the objects.
	 */
	public List<Sheet> draw(int index, ImagePosition position, int width, int height) {
		ImageScale scale = createScale(index, position, width, height);
		int from = index - count + 1;
		List<Sheet> sheets = new ArrayList<>();
		for (ImageObject object : objects) {
			Sheet sheet = new Sheet(width, height);
			object.draw(sheet, scale, from, position);
			sheets.add(sheet);
		}
		return sheets;
	}

	/**
	 * Creates the scales of the image of a bar.
	 *
	 * @param index    The bar, from the first one to the last one with an image.
	 * @param position The position, or null when out.
	 * @param width    The width of the image, in pixels.
	 * @param height   The height of the image, in pixels, at least three.
	 * @return The scales.
	 */
	public ImageScale createScale(int index, ImagePosition position, int width, int height) {
		if (width < 1 || height < 3) {
			throw new IllegalArgumentException("An image needs a column and three rows at least");
		}
		if (index < getFirst() || index > getLast()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The bar has no image: ");
			msg.append(index);
			throw new IllegalArgumentException(msg.toString());
		}
		int from = index - count + 1;
		double highest = Double.NEGATIVE_INFINITY;
		double lowest = Double.POSITIVE_INFINITY;
		for (ImageObject object : objects) {
			double high = object.getHighest(from, index, position);
			double low = object.getLowest(from, index, position);
			highest = Math.max(highest, high);
			lowest = Math.min(lowest, low);
		}
		double unit = units[index];
		double close = closes[index];
		double farthest = Math.max(highest - close, close - lowest);
		double reach = farthest + MARGIN * unit;
		ImageScale scale = new ImageScale(close, reach, count, width, height);
		return scale;
	}
}
