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
package msfx.lib.trade.ui.chart;

/**
 * The vertical scale of a pane: converts between prices and y coordinates, in
 * pixels from the top edge. The range of the prices shown, from the lowest to
 * the highest, fills the height of the pane except a space at the top and the
 * bottom, the same percentage of the height.
 * <p>
 * The scale is linear or logarithmic, logarithmic by default: on a
 * logarithmic scale equal percentage moves get equal heights, and only
 * positive prices can be shown, so a pane whose values can be zero or
 * negative uses the linear scale.
 *
 * @author Miquel Sas
 */
public class PriceScale {

	/**
	 * The type of a price scale.
	 */
	public enum Type {
		/**
		 * Equal price differences get equal heights.
		 */
		LINEAR,
		/**
		 * Equal price ratios get equal heights; only positive prices.
		 */
		LOGARITHMIC
	}

	/**
	 * The space kept at the top and at the bottom, as a fraction of the height.
	 */
	public static final double MARGIN = 0.05;

	/**
	 * The type of the scale.
	 */
	private Type type = Type.LOGARITHMIC;
	/**
	 * The lowest price, at the bottom space.
	 */
	private double minimum = 1;
	/**
	 * The highest price, at the top space.
	 */
	private double maximum = 10;
	/**
	 * The logarithm of the lowest price, kept for the logarithmic scale.
	 */
	private double logMinimum = Math.log(minimum);
	/**
	 * The logarithm of the highest price, kept for the logarithmic scale.
	 */
	private double logMaximum = Math.log(maximum);
	/**
	 * The height of the pane, in pixels.
	 */
	private double height = 0;

	/**
	 * Creates the scale, logarithmic, with a range from 1 to 10 and no height.
	 */
	public PriceScale() {
	}

	/**
	 * @return The type of the scale.
	 */
	public Type getType() {
		return type;
	}

	/**
	 * Sets the type of the scale. The range is set again on the next fit.
	 *
	 * @param type The type.
	 */
	public void setType(Type type) {
		this.type = type;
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
	 * @throws IllegalArgumentException If the scale is logarithmic and the
	 *                                  lowest price is not positive.
	 */
	public void setRange(double low, double high) {
		if (type == Type.LOGARITHMIC && low <= 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("A logarithmic scale can not show the price ");
			msg.append(low);
			throw new IllegalArgumentException(msg.toString());
		}
		double range = high - low;
		if (range > 0) {
			minimum = low;
			maximum = high;
		} else {
			double half = Math.abs(high) * 0.005;
			if (half == 0) {
				half = 0.5;
			}
			minimum = low - half;
			maximum = high + half;
		}
		logMinimum = Math.log(minimum);
		logMaximum = Math.log(maximum);
	}

	/**
	 * @return The space at the top and the bottom, in pixels.
	 */
	private double getMarginHeight() {
		double margin = height * MARGIN;
		return margin;
	}

	/**
	 * Returns the y coordinate of a price. On a logarithmic scale, a price that
	 * is not positive gives NaN and is not drawn.
	 *
	 * @param price The price.
	 * @return The y coordinate, in pixels from the top edge.
	 */
	public double toY(double price) {
		double fraction = switch (type) {
			case LINEAR:
				yield (maximum - price) / (maximum - minimum);
			case LOGARITHMIC: {
				double logPrice = Math.log(price);
				yield (logMaximum - logPrice) / (logMaximum - logMinimum);
			}
		};
		double margin = getMarginHeight();
		double available = height - 2 * margin;
		double y = margin + fraction * available;
		return y;
	}

	/**
	 * @param y The y coordinate, in pixels from the top edge.
	 * @return The price.
	 */
	public double toPrice(double y) {
		double margin = getMarginHeight();
		double available = height - 2 * margin;
		double fraction = (y - margin) / available;
		double price = switch (type) {
			case LINEAR:
				yield maximum - fraction * (maximum - minimum);
			case LOGARITHMIC: {
				double logPrice = logMaximum - fraction * (logMaximum - logMinimum);
				yield Math.exp(logPrice);
			}
		};
		return price;
	}
}
