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

/**
 * The scales of an image. The horizontal one gives each bar its share of the
 * width, and the bar is drawn at its center, like in a chart. The vertical one is
 * logarithmic and relative to the last close, which is always at the middle row,
 * with the same distance above and below. It
 * works on the natural logarithms of the prices, so the same moves give the same
 * rows at any price, and a move up takes as many rows as the same move down.
 *
 * @author Miquel Sas
 */
public class ImageScale {

	/**
	 * The logarithm of the last close.
	 */
	private final double close;
	/**
	 * The distance from the last close to each edge, as a logarithm.
	 */
	private final double reach;
	/**
	 * The row of the last close, and the rows at each side of it. With an even
	 * height the last row of the image is left empty.
	 */
	private final int middle;
	/**
	 * The number of bars.
	 */
	private final int count;
	/**
	 * The number of columns.
	 */
	private final int width;

	/**
	 * @param close  The logarithm of the last close.
	 * @param reach  The distance from the last close to each edge, as a logarithm,
	 *               greater than zero.
	 * @param count  The number of bars.
	 * @param width  The number of columns.
	 * @param height The number of rows.
	 */
	ImageScale(double close, double reach, int count, int width, int height) {
		this.close = close;
		this.reach = reach;
		this.middle = (height - 1) / 2;
		this.count = count;
		this.width = width;
	}

	/**
	 * @return The number of bars.
	 */
	int getCount() {
		return count;
	}

	/**
	 * @param bar The bar in the image, 0 the first one.
	 * @return The column of its center.
	 */
	int columnOf(int bar) {
		long column = (2L * bar + 1) * width / (2L * count);
		return (int) column;
	}

	/**
	 * @param price The logarithm of a price.
	 * @return Its row.
	 */
	int rowOf(double price) {
		// From the last close, so it is always in the same row, with no rounding.
		double rows = Math.rint((close - price) * middle / reach);
		int row = middle + (int) rows;
		return row;
	}

	/**
	 * Returns where a price goes, for what is drawn over the image and not in it.
	 *
	 * @param price A price.
	 * @return Its height from the top, in rows, the middle of a row being a half.
	 */
	public double heightOf(double price) {
		double height = middle + 0.5 + (close - Math.log(price)) * middle / reach;
		return height;
	}

	/**
	 * The opposite of {@link #heightOf(double)}.
	 *
	 * @param height A height from the top, in rows.
	 * @return Its price.
	 */
	public double priceAt(double height) {
		double price = Math.exp(close + (middle + 0.5 - height) * reach / middle);
		return price;
	}

	/**
	 * @param row A row.
	 * @return Whether it is inside the image.
	 */
	boolean isInside(int row) {
		return row >= 0 && row <= 2 * middle;
	}

	/**
	 * @return The logarithm of the last close.
	 */
	double getClose() {
		return close;
	}

	/**
	 * @return The distance from the last close to each edge, as a logarithm.
	 */
	double getReach() {
		return reach;
	}
}
