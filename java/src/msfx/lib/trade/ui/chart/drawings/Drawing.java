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
package msfx.lib.trade.ui.chart.drawings;

import msfx.lib.trade.ui.chart.Ticks;
import msfx.lib.trade.ui.chart.TimeTicks;

/**
 * A drawing on a chart, without JavaFX: its kind and its two points, each a
 * slot and a price, so it follows the bars when the chart pans or zooms and
 * may lie in the empty space after the last bar. A drawing of one point has
 * both points equal; one that keeps the bar or the price of its first point
 * has them in its second one too (see {@link DrawingKind}). The points do not
 * change once created: a drawing moved on the chart is a new one, which takes
 * its place; whether it is shown does change, set from the dialog of the
 * objects of the chart. Two drawings are different objects even with the same
 * points.
 *
 * @author Miquel Sas
 */
public final class Drawing {

	/**
	 * The separator of the values of the two points in a description.
	 */
	private static final String TO = " - ";

	/**
	 * The kind.
	 */
	private final DrawingKind kind;
	/**
	 * The slot of the first point.
	 */
	private final long fromSlot;
	/**
	 * The price of the first point.
	 */
	private final double fromPrice;
	/**
	 * The slot of the second point.
	 */
	private final long toSlot;
	/**
	 * The price of the second point.
	 */
	private final double toPrice;
	/**
	 * Whether the drawing is shown.
	 */
	private boolean shown = true;

	/**
	 * @param kind      The kind.
	 * @param fromSlot  The slot of the first point.
	 * @param fromPrice The price of the first point.
	 * @param toSlot    The slot of the second point.
	 * @param toPrice   The price of the second point.
	 */
	private Drawing(DrawingKind kind, long fromSlot, double fromPrice, long toSlot, double toPrice) {
		this.kind = kind;
		this.fromSlot = fromSlot;
		this.fromPrice = fromPrice;
		this.toSlot = toSlot;
		this.toPrice = toPrice;
	}

	/**
	 * Creates a drawing from the points where it was placed: the second point is
	 * the first for a drawing of one point, and keeps the bar or the price of
	 * the first for the kinds that keep them.
	 *
	 * @param kind      The kind.
	 * @param fromSlot  The slot of the first point.
	 * @param fromPrice The price of the first point.
	 * @param toSlot    The slot of the second point.
	 * @param toPrice   The price of the second point.
	 * @return The drawing, shown.
	 */
	public static Drawing of(DrawingKind kind, long fromSlot, double fromPrice, long toSlot, double toPrice) {
		boolean dragged = kind.isDragged();
		boolean keepsBar = !dragged || kind.keepsBar();
		boolean keepsPrice = !dragged || kind.keepsPrice();
		long slot = keepsBar ? fromSlot : toSlot;
		double price = keepsPrice ? fromPrice : toPrice;
		Drawing drawing = new Drawing(kind, fromSlot, fromPrice, slot, price);
		return drawing;
	}

	/**
	 * Returns the drawing moved whole to new points, of the same kind and shown
	 * as this one; the points are taken as given, so they keep the bar or the
	 * price that this one shares between its points when both are moved alike.
	 *
	 * @param newFromSlot  The slot of the first point.
	 * @param newFromPrice The price of the first point.
	 * @param newToSlot    The slot of the second point.
	 * @param newToPrice   The price of the second point.
	 * @return The drawing moved, a new one.
	 */
	public Drawing moveTo(long newFromSlot, double newFromPrice, long newToSlot, double newToPrice) {
		Drawing moved = new Drawing(kind, newFromSlot, newFromPrice, newToSlot, newToPrice);
		moved.shown = shown;
		return moved;
	}

	/**
	 * Returns the drawing with one of its points moved, of the same kind and
	 * shown as this one. The point moves only along what its kind leaves free:
	 * a vertical segment or rule keeps its bar and moves in price, a horizontal
	 * one keeps its price and moves in bars, a trend line moves freely. A
	 * drawing of one point moves whole.
	 *
	 * @param first True to move the first point, false the second.
	 * @param slot  The slot where the point goes.
	 * @param price The price where the point goes.
	 * @return The drawing changed, a new one.
	 */
	public Drawing movePoint(boolean first, long slot, double price) {
		if (!kind.isDragged()) {
			Drawing moved = moveTo(slot, price, slot, price);
			return moved;
		}
		long newSlot = kind.keepsBar() ? fromSlot : slot;
		double newPrice = kind.keepsPrice() ? fromPrice : price;
		long newFromSlot = first ? newSlot : fromSlot;
		double newFromPrice = first ? newPrice : fromPrice;
		long newToSlot = first ? toSlot : newSlot;
		double newToPrice = first ? toPrice : newPrice;
		Drawing moved = moveTo(newFromSlot, newFromPrice, newToSlot, newToPrice);
		return moved;
	}

	/**
	 * Returns the drawing at new prices, typed in its properties, of the same
	 * kind and bars as this one, and shown as given: a drawing of one price
	 * takes the first for both points, one of no price keeps its own.
	 *
	 * @param firstPrice  The price of the first point.
	 * @param secondPrice The price of the second point, used only by the
	 *                    drawings of two prices.
	 * @param isShown     Whether the drawing is shown.
	 * @return The drawing changed, a new one.
	 */
	public Drawing withPrices(double firstPrice, double secondPrice, boolean isShown) {
		int prices = kind.getPriceCount();
		double newFrom = prices == 0 ? fromPrice : firstPrice;
		double newTo = switch (prices) {
			case 0:
				yield toPrice;
			case 1:
				yield firstPrice;
			default:
				yield secondPrice;
		};
		Drawing changed = new Drawing(kind, fromSlot, newFrom, toSlot, newTo);
		changed.shown = isShown;
		return changed;
	}

	/**
	 * @return The kind.
	 */
	public DrawingKind getKind() {
		return kind;
	}

	/**
	 * @return The slot of the first point.
	 */
	public long getFromSlot() {
		return fromSlot;
	}

	/**
	 * @return The price of the first point.
	 */
	public double getFromPrice() {
		return fromPrice;
	}

	/**
	 * @return The slot of the second point.
	 */
	public long getToSlot() {
		return toSlot;
	}

	/**
	 * @return The price of the second point.
	 */
	public double getToPrice() {
		return toPrice;
	}

	/**
	 * @return Whether the drawing is shown.
	 */
	public boolean isShown() {
		return shown;
	}

	/**
	 * @param shown Whether the drawing is shown.
	 */
	public void setShown(boolean shown) {
		this.shown = shown;
	}

	/**
	 * Describes the points of the drawing, for its row in the objects of the
	 * chart, after the name of its kind: the bar, the price, or both, of each
	 * point that tells something, like "1.16500 26/05/10 11:00" for a
	 * horizontal line from a bar.
	 *
	 * @param period   The period of the slots, in milliseconds.
	 * @param decimals The decimals of the prices.
	 * @return The description.
	 */
	public String describe(long period, int decimals) {
		String fromTime = TimeTicks.barTime(fromSlot, period);
		String toTime = TimeTicks.barTime(toSlot, period);
		String from = Ticks.format(fromPrice, decimals);
		String to = Ticks.format(toPrice, decimals);
		String text = switch (kind) {
			case VERTICAL_LINE:
				yield fromTime;
			case VERTICAL_SEGMENT, VERTICAL_RULE:
				yield range(fromTime, from, to);
			case HORIZONTAL_LINE:
				yield from;
			case HORIZONTAL_LINE_FROM_BAR:
				yield join(from, fromTime);
			case HORIZONTAL_SEGMENT, HORIZONTAL_RULE:
				yield range(from, fromTime, toTime);
			case TREND_LINE, RECTANGLE:
				yield fromTo(join(fromTime, from), join(toTime, to));
		};
		return text;
	}

	/**
	 * @param from The value of the first point.
	 * @param to   The value of the second point.
	 * @return The values from one point to the other, like "1.18200 - 1.23500".
	 */
	private static String fromTo(String from, String to) {
		StringBuilder text = new StringBuilder();
		text.append(from);
		text.append(TO);
		text.append(to);
		return text.toString();
	}

	/**
	 * @param first  A text.
	 * @param second Another text.
	 * @return Both texts separated by a space.
	 */
	private static String join(String first, String second) {
		StringBuilder text = new StringBuilder();
		text.append(first);
		text.append(" ");
		text.append(second);
		return text.toString();
	}

	/**
	 * @param at   What both points share, the bar or the price.
	 * @param from The value of the first point.
	 * @param to   The value of the second point.
	 * @return What they share and the values from one point to the other, like
	 *         "26/05/10 11:00 1.18200 - 1.23500".
	 */
	private static String range(String at, String from, String to) {
		String values = fromTo(from, to);
		String text = join(at, values);
		return text;
	}
}
