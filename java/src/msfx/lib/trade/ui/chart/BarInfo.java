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

import java.util.List;
import java.util.Locale;

import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.text.Text;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Bars;

/**
 * The information of a bar, placed by the view in the toolbar of the chart:
 * the name of the day, the start of its slot in full, and its open, high, low
 * and close, written with the decimals of the instrument. The pane shows
 * the bar under the mouse, and the last bar shown when the mouse is not over
 * it; an empty slot shows only its time.
 * <p>
 * The labels are scene nodes that change without redrawing the chart. The name
 * of the day has a label of its own, as wide as the widest name of the week,
 * so the labels after it do not move from one day to another; the others grow
 * to fit their text and do not shrink, so the toolbar does not jump while the
 * mouse moves.
 *
 * @author Miquel Sas
 */
class BarInfo extends HBox {

	/**
	 * The space between the labels, in pixels.
	 */
	private static final double SPACING = 8;

	/**
	 * The period of the slots, in milliseconds.
	 */
	private final long period;
	/**
	 * The number of decimals of the prices.
	 */
	private final int decimals;
	/**
	 * The locale of the name of the day.
	 */
	private final Locale locale;
	/**
	 * The short names of the open, high, low and close prices.
	 */
	private final String[] names;
	/**
	 * The label of the name of the day of the bar, as wide as the widest name.
	 */
	private final Label day = createLabel();
	/**
	 * The label of the day and the time of the bar.
	 */
	private final Label time = createLabel();
	/**
	 * The labels of the open, high, low and close prices.
	 */
	private final Label[] prices = { createLabel(), createLabel(), createLabel(), createLabel() };

	/**
	 * Creates the information of the bars of a series, empty.
	 *
	 * @param period   The period of the slots, in milliseconds.
	 * @param decimals The number of decimals of the prices.
	 */
	BarInfo(long period, int decimals) {
		Session session = Session.getMaster();
		this.period = period;
		this.decimals = decimals;
		this.locale = session.getLocale();
		String open = session.getString(TradeTexts.Chart.BAR_OPEN);
		String high = session.getString(TradeTexts.Chart.BAR_HIGH);
		String low = session.getString(TradeTexts.Chart.BAR_LOW);
		String close = session.getString(TradeTexts.Chart.BAR_CLOSE);
		this.names = new String[] { open, high, low, close };
		setAlignment(Pos.CENTER_LEFT);
		setSpacing(SPACING);
		double dayWidth = widestDayName(locale);
		day.setMinWidth(dayWidth);
		getChildren().add(day);
		getChildren().add(time);
		getChildren().addAll(prices);
		String tooltip = session.getString(TradeTexts.Chart.BAR);
		Tooltip.install(this, new Tooltip(tooltip));
		clear();
	}

	/**
	 * @return A label of the information, in the font and the color of the
	 *         labels of the axes.
	 */
	private static Label createLabel() {
		Label label = new Label();
		label.setFont(ChartStyle.FONT);
		label.setTextFill(ChartStyle.TEXT);
		return label;
	}

	/**
	 * Returns the width of the widest name of the days of the week, in the font
	 * of the labels, so the label of the name keeps one width and the labels
	 * after it do not move from one day to another.
	 *
	 * @param locale The locale of the names.
	 * @return The width, in pixels.
	 */
	private static double widestDayName(Locale locale) {
		List<String> names = TimeTicks.dayNames(locale);
		Text measure = new Text();
		measure.setFont(ChartStyle.FONT);
		double widest = 0;
		for (String name : names) {
			measure.setText(name);
			Bounds bounds = measure.getLayoutBounds();
			double width = bounds.getWidth();
			widest = Math.max(widest, width);
		}
		double rounded = Math.ceil(widest);
		return rounded;
	}

	/**
	 * Shows the bar of a slot: its day and time, and its prices if the slot is
	 * within the bars read and has a bar.
	 *
	 * @param slot The slot.
	 * @param bars The bars read.
	 */
	void show(long slot, Bars bars) {
		String dayText = TimeTicks.dayName(slot, period, locale);
		day.setText(dayText);
		String timeText = TimeTicks.barTime(slot, period);
		setText(time, timeText);
		long index = slot - bars.getFirstSlot();
		boolean inside = index >= 0 && index < bars.size();
		if (!inside || bars.isEmpty((int) index)) {
			clearPrices();
			return;
		}
		int i = (int) index;
		double open = bars.getOpen(i);
		double high = bars.getHigh(i);
		double low = bars.getLow(i);
		double close = bars.getClose(i);
		double[] values = { open, high, low, close };
		for (int p = 0; p < prices.length; p++) {
			String value = Ticks.format(values[p], decimals);
			StringBuilder text = new StringBuilder();
			text.append(names[p]);
			text.append(" ");
			text.append(value);
			setText(prices[p], text.toString());
		}
	}

	/**
	 * Shows the last bar of the bars read, or nothing if they have none.
	 *
	 * @param bars The bars read.
	 */
	void showLast(Bars bars) {
		for (int i = bars.size() - 1; i >= 0; i--) {
			boolean empty = bars.isEmpty(i);
			if (!empty) {
				long slot = bars.getFirstSlot() + i;
				show(slot, bars);
				return;
			}
		}
		clear();
	}

	/**
	 * Shows no bar: no time, and the names of the prices alone.
	 */
	void clear() {
		day.setText("");
		setText(time, "");
		clearPrices();
	}

	/**
	 * Shows the names of the prices alone.
	 */
	private void clearPrices() {
		for (int p = 0; p < prices.length; p++) {
			setText(prices[p], names[p]);
		}
	}

	/**
	 * Sets the text of a label and lets it grow to fit it, never shrink.
	 *
	 * @param label The label.
	 * @param text  The text.
	 */
	private static void setText(Label label, String text) {
		label.setText(text);
		double width = label.prefWidth(-1);
		if (width > label.getMinWidth()) {
			label.setMinWidth(width);
		}
	}
}
