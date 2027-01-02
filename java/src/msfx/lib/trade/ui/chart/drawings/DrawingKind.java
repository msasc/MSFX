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

import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;

/**
 * The drawings that can be placed on a chart, a closed list: the menu of the
 * chart is built from it, and adding a drawing is adding a constant, with the
 * compiler pointing at every switch to complete.
 * <p>
 * A drawing of one point is placed with a click; one of two points with a
 * drag from the first point to the second. Some keep the bar or the price of
 * the first point for the second, so a shaky hand still draws exact vertical
 * or horizontal lines.
 *
 * @author Miquel Sas
 */
public enum DrawingKind {
	/**
	 * A line across the whole height of the chart at a bar.
	 */
	VERTICAL_LINE,
	/**
	 * A segment at a bar between two prices.
	 */
	VERTICAL_SEGMENT,
	/**
	 * A line across the whole width of the chart at a price.
	 */
	HORIZONTAL_LINE,
	/**
	 * A line at a price from a bar to the right edge of the chart: a support or
	 * a resistance from the bar where it first appears.
	 */
	HORIZONTAL_LINE_FROM_BAR,
	/**
	 * A segment at a price between two bars.
	 */
	HORIZONTAL_SEGMENT,
	/**
	 * A segment between any two points.
	 */
	TREND_LINE,
	/**
	 * A segment at a bar between two prices, with the prices at its ends and the
	 * change from the first to the second, in price and in percentage.
	 */
	VERTICAL_RULE,
	/**
	 * A segment at a price between two bars, with the time of the bar at each
	 * end, and the bars and the calendar time between them.
	 */
	HORIZONTAL_RULE,
	/**
	 * A rectangle between two opposite corners, filled translucent: a zone of
	 * bars and prices.
	 */
	RECTANGLE;

	/**
	 * @return The name of the kind, a localized text.
	 */
	public Text getName() {
		Text name = switch (this) {
			case VERTICAL_LINE:
				yield TradeTexts.Chart.DRAWING_VERTICAL_LINE;
			case VERTICAL_SEGMENT:
				yield TradeTexts.Chart.DRAWING_VERTICAL_SEGMENT;
			case HORIZONTAL_LINE:
				yield TradeTexts.Chart.DRAWING_HORIZONTAL_LINE;
			case HORIZONTAL_LINE_FROM_BAR:
				yield TradeTexts.Chart.DRAWING_HORIZONTAL_LINE_FROM_BAR;
			case HORIZONTAL_SEGMENT:
				yield TradeTexts.Chart.DRAWING_HORIZONTAL_SEGMENT;
			case TREND_LINE:
				yield TradeTexts.Chart.DRAWING_TREND_LINE;
			case VERTICAL_RULE:
				yield TradeTexts.Chart.DRAWING_VERTICAL_RULE;
			case HORIZONTAL_RULE:
				yield TradeTexts.Chart.DRAWING_HORIZONTAL_RULE;
			case RECTANGLE:
				yield TradeTexts.Chart.DRAWING_RECTANGLE;
		};
		return name;
	}

	/**
	 * @return True if the drawing has two points, placed with a drag; false if
	 *         it has one, placed with a click.
	 */
	public boolean isDragged() {
		boolean dragged = switch (this) {
			case VERTICAL_LINE:
				yield false;
			case VERTICAL_SEGMENT:
				yield true;
			case HORIZONTAL_LINE:
				yield false;
			case HORIZONTAL_LINE_FROM_BAR:
				yield false;
			case HORIZONTAL_SEGMENT:
				yield true;
			case TREND_LINE:
				yield true;
			case VERTICAL_RULE:
				yield true;
			case HORIZONTAL_RULE:
				yield true;
			case RECTANGLE:
				yield true;
		};
		return dragged;
	}

	/**
	 * @return True if the second point keeps the bar of the first: a vertical
	 *         segment or rule.
	 */
	public boolean keepsBar() {
		boolean keeps = switch (this) {
			case VERTICAL_LINE:
				yield false;
			case VERTICAL_SEGMENT:
				yield true;
			case HORIZONTAL_LINE:
				yield false;
			case HORIZONTAL_LINE_FROM_BAR:
				yield false;
			case HORIZONTAL_SEGMENT:
				yield false;
			case TREND_LINE:
				yield false;
			case VERTICAL_RULE:
				yield true;
			case HORIZONTAL_RULE:
				yield false;
			case RECTANGLE:
				yield false;
		};
		return keeps;
	}

	/**
	 * @return The bars that tell where the drawing is, shown in its properties:
	 *         none for a horizontal line, which has no bar; one for a drawing
	 *         at a bar or from a bar; two for one between two bars.
	 */
	public int getBarCount() {
		int count = switch (this) {
			case VERTICAL_LINE:
				yield 1;
			case VERTICAL_SEGMENT:
				yield 1;
			case HORIZONTAL_LINE:
				yield 0;
			case HORIZONTAL_LINE_FROM_BAR:
				yield 1;
			case HORIZONTAL_SEGMENT:
				yield 2;
			case TREND_LINE:
				yield 2;
			case VERTICAL_RULE:
				yield 1;
			case HORIZONTAL_RULE:
				yield 2;
			case RECTANGLE:
				yield 2;
		};
		return count;
	}

	/**
	 * @return The prices that tell where the drawing is, edited in its
	 *         properties: none for a vertical line, which has no price; one for
	 *         a drawing at a price; two for one between two prices.
	 */
	public int getPriceCount() {
		int count = switch (this) {
			case VERTICAL_LINE:
				yield 0;
			case VERTICAL_SEGMENT:
				yield 2;
			case HORIZONTAL_LINE:
				yield 1;
			case HORIZONTAL_LINE_FROM_BAR:
				yield 1;
			case HORIZONTAL_SEGMENT:
				yield 1;
			case TREND_LINE:
				yield 2;
			case VERTICAL_RULE:
				yield 2;
			case HORIZONTAL_RULE:
				yield 1;
			case RECTANGLE:
				yield 2;
		};
		return count;
	}

	/**
	 * @return True if the second point keeps the price of the first: a
	 *         horizontal segment or rule.
	 */
	public boolean keepsPrice() {
		boolean keeps = switch (this) {
			case VERTICAL_LINE:
				yield false;
			case VERTICAL_SEGMENT:
				yield false;
			case HORIZONTAL_LINE:
				yield false;
			case HORIZONTAL_LINE_FROM_BAR:
				yield false;
			case HORIZONTAL_SEGMENT:
				yield true;
			case TREND_LINE:
				yield false;
			case VERTICAL_RULE:
				yield false;
			case HORIZONTAL_RULE:
				yield true;
			case RECTANGLE:
				yield false;
		};
		return keeps;
	}
}
