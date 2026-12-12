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
package msfx.lib.ui.chart;

/**
 * The vertical scale of a pane: converts between prices and y coordinates, in
 * pixels from the top edge. The range of the prices shown, from the lowest to
 * the highest, fills the height of the pane except a space at the top and the
 * bottom, the same percentage of the height. Linear for the moment; the
 * exponential scale comes later.
 *
 * @author Miquel Sas
 */
public class PriceScale {

	/**
	 * The space kept at the top and at the bottom, as a fraction of the height.
	 */
	public static final double MARGIN = 0.05;

	/**
	 * The lowest price, at the bottom space.
	 */
	private double minimum = 0;
	/**
	 * The highest price, at the top space.
	 */
	private double maximum = 1;
	/**
	 * The height of the pane, in pixels.
	 */
	private double height = 0;

	/**
	 * Creates the scale, with a range from 0 to 1 and no height.
	 */
	public PriceScale() {
	}

	/**
	 * @return The height of the pane, in pixels.
	 */
	public double getHeight() {
		return height;
	}

	/**
	 * @param height The height of the pane, in pixels.
	 */
	public void setHeight(double height) {
		this.height = height;
	}

	/**
	 * @return The lowest price, at the bottom space.
	 */
	public double getMinimum() {
		return minimum;
	}

	/**
	 * @return The highest price, at the top space.
	 */
	public double getMaximum() {
		return maximum;
	}

	/**
	 * Sets the range to the lowest and highest prices shown. A range without
	 * height, a single price, is widened around it.
	 *
	 * @param low  The lowest price.
	 * @param high The highest price.
	 */
	public void setRange(double low, double high) {
		double range = high - low;
		if (range > 0) {
			minimum = low;
			maximum = high;
			return;
		}
		double half = Math.abs(high) * 0.005;
		if (half == 0) {
			half = 0.5;
		}
		minimum = low - half;
		maximum = high + half;
	}

	/**
	 * @return The space at the top and the bottom, in pixels.
	 */
	private double getMarginHeight() {
		double margin = height * MARGIN;
		return margin;
	}

	/**
	 * @param price The price.
	 * @return The y coordinate, in pixels from the top edge.
	 */
	public double toY(double price) {
		double margin = getMarginHeight();
		double available = height - 2 * margin;
		double y = margin + (maximum - price) / (maximum - minimum) * available;
		return y;
	}

	/**
	 * @param y The y coordinate, in pixels from the top edge.
	 * @return The price.
	 */
	public double toPrice(double y) {
		double margin = getMarginHeight();
		double available = height - 2 * margin;
		double price = maximum - (y - margin) / available * (maximum - minimum);
		return price;
	}
}
