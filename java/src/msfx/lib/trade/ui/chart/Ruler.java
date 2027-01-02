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

import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.ui.chart.indicators.IndicatorLayer;

/**
 * The measure of the ruler on a chart pane: a line from the point where the
 * drag started to the point where the mouse is, a dot at each end, and a box
 * beside the second point with a table of the measure (see
 * {@link RulerMeasure}). Its first row is the bars and the calendar time from
 * one point to the other; under the names of the columns, a row for the price
 * and, for each indicator shown, its name in its color and a row for each of
 * its lines, each row with the value at the first point and at the second,
 * and the change, in the units of the chart and in percentage. A change is
 * in the color of a move up or down, and so are the line and the border of
 * the box for the price; the provisional values of the indicators, and their
 * changes, are fainter, as on the chart.
 * <p>
 * The points are kept as slots and prices, each slot at the center of its
 * position, so the measure follows the bars when the chart zooms or moves;
 * the pane places it again after each redraw. The values of the indicators
 * are taken when the second point moves, from the values the layers computed
 * for the visible slots, where both points are. The nodes are scene nodes
 * over the layers, not laid out and transparent to the mouse, and moving them
 * redraws nothing else.
 *
 * @author Miquel Sas
 */
class Ruler {

	/**
	 * The radius of the dots at the ends of the line, in pixels.
	 */
	private static final double DOT_RADIUS = 2.5;
	/**
	 * The distance from the second point to the box, in pixels.
	 */
	private static final double BOX_OFFSET = 12;
	/**
	 * The space between the columns of the table, in pixels.
	 */
	private static final double COLUMN_GAP = 10;
	/**
	 * The indent of the names of the lines under the name of their indicator,
	 * in pixels.
	 */
	private static final double LINE_INDENT = 8;
	/**
	 * The number of columns of the table: the name, the start, the end, the
	 * change and the percentage.
	 */
	private static final int COLUMNS = 5;

	/**
	 * The period of the slots, in milliseconds.
	 */
	private final long period;
	/**
	 * The number of decimals of the prices.
	 */
	private final int decimals;
	/**
	 * The names of the units of the time.
	 */
	private final RulerMeasure.Units units;
	/**
	 * The name of one bar.
	 */
	private final String barName;
	/**
	 * The name of several bars.
	 */
	private final String barsName;
	/**
	 * The names of the columns of the values: start, end, change and
	 * percentage.
	 */
	private final String[] headers;
	/**
	 * The name of the row of the price.
	 */
	private final String priceName;
	/**
	 * The line from the first point to the second.
	 */
	private final Line line = new Line();
	/**
	 * The dot of the first point.
	 */
	private final Circle fromDot = new Circle(DOT_RADIUS);
	/**
	 * The dot of the second point.
	 */
	private final Circle toDot = new Circle(DOT_RADIUS);
	/**
	 * The box of the measure, a table.
	 */
	private final GridPane box = new GridPane();
	/**
	 * Whether there is a measure to show.
	 */
	private boolean measuring = false;
	/**
	 * The slot of the first point.
	 */
	private long fromSlot;
	/**
	 * The price of the first point.
	 */
	private double fromPrice;
	/**
	 * The slot of the second point.
	 */
	private long toSlot;
	/**
	 * The price of the second point.
	 */
	private double toPrice;

	/**
	 * Creates the ruler of a series, with nothing to show.
	 *
	 * @param period   The period of the slots, in milliseconds.
	 * @param decimals The number of decimals of the prices.
	 */
	Ruler(long period, int decimals) {
		Session session = Session.getMaster();
		this.period = period;
		this.decimals = decimals;
		String week = session.getString(TradeTexts.Chart.UNIT_WEEK);
		String day = session.getString(TradeTexts.Chart.UNIT_DAY);
		String hour = session.getString(TradeTexts.Chart.UNIT_HOUR);
		String minute = session.getString(TradeTexts.Chart.UNIT_MINUTE);
		this.units = new RulerMeasure.Units(week, day, hour, minute);
		this.barName = session.getString(TradeTexts.Chart.RULER_BAR);
		this.barsName = session.getString(TradeTexts.Chart.RULER_BARS);
		String start = session.getString(TradeTexts.Chart.RULER_START);
		String end = session.getString(TradeTexts.Chart.RULER_END);
		String change = session.getString(TradeTexts.Chart.RULER_CHANGE);
		String percent = session.getString(TradeTexts.Chart.RULER_PERCENT);
		this.headers = new String[] { start, end, change, percent };
		this.priceName = session.getString(TradeTexts.Chart.RULER_PRICE);
		line.setStrokeWidth(1);
		configureBox();
		List<Node> nodes = getNodes();
		for (Node node : nodes) {
			node.setManaged(false);
			node.setMouseTransparent(true);
			node.setVisible(false);
		}
	}

	/**
	 * Configures the box: the background of the labels of the mouse, the gap
	 * between the columns, and the columns of the values aligned to the right.
	 */
	private void configureBox() {
		BackgroundFill fill = new BackgroundFill(ChartStyle.CURSOR_BACKGROUND, null, null);
		box.setBackground(new Background(fill));
		double padding = ChartStyle.CURSOR_PADDING;
		box.setPadding(new Insets(padding, padding + 1, padding, padding + 1));
		box.setHgap(COLUMN_GAP);
		ColumnConstraints names = new ColumnConstraints();
		box.getColumnConstraints().add(names);
		for (int column = 1; column < COLUMNS; column++) {
			ColumnConstraints values = new ColumnConstraints();
			values.setHalignment(HPos.RIGHT);
			box.getColumnConstraints().add(values);
		}
	}

	/**
	 * @return The nodes of the ruler, in the order they are drawn: the line, the
	 *         dots and the box on top.
	 */
	List<Node> getNodes() {
		List<Node> nodes = List.of(line, fromDot, toDot, box);
		return nodes;
	}

	/**
	 * Starts a measure at a point, both ends at it.
	 *
	 * @param slot       The slot of the point.
	 * @param price      The price of the point.
	 * @param barIndex   The index of the slots with a bar, or null if the series
	 *                   has no bars.
	 * @param indicators The indicators shown.
	 */
	void start(long slot, double price, SlotIndex barIndex, List<IndicatorLayer> indicators) {
		fromSlot = slot;
		fromPrice = price;
		measuring = true;
		extend(slot, price, barIndex, indicators);
	}

	/**
	 * Moves the second point of the measure and writes the table of the box.
	 *
	 * @param slot       The slot of the point.
	 * @param price      The price of the point.
	 * @param barIndex   The index of the slots with a bar, or null if the series
	 *                   has no bars.
	 * @param indicators The indicators shown.
	 */
	void extend(long slot, double price, SlotIndex barIndex, List<IndicatorLayer> indicators) {
		toSlot = slot;
		toPrice = price;
		box.getChildren().clear();
		int row = 0;

		RulerMeasure measure = RulerMeasure.of(fromSlot, toSlot, period, barIndex);
		StringBuilder time = new StringBuilder();
		time.append(measure.barsText(barName, barsName));
		time.append(", ");
		time.append(measure.timeText(period, units));
		Label timeLabel = createLabel(time.toString(), ChartStyle.CURSOR_TEXT);
		box.add(timeLabel, 0, row, COLUMNS, 1);
		row++;

		for (int column = 1; column < COLUMNS; column++) {
			Label header = createLabel(headers[column - 1], ChartStyle.TEXT);
			box.add(header, column, row);
		}
		row++;

		Label priceLabel = createLabel(priceName, ChartStyle.TEXT);
		addValues(row, priceLabel, fromPrice, toPrice, false);
		row++;

		Session session = Session.getMaster();
		for (IndicatorLayer indicator : indicators) {
			String name = indicator.getName();
			Color color = indicator.getColor();
			Label nameLabel = createLabel(name, color);
			box.add(nameLabel, 0, row, COLUMNS, 1);
			row++;
			for (int l = 0; l < indicator.getLineCount(); l++) {
				Text lineText = indicator.getLineName(l);
				String lineName = session.getString(lineText);
				Label lineLabel = createLabel(lineName, ChartStyle.TEXT);
				lineLabel.setPadding(new Insets(0, 0, 0, LINE_INDENT));
				double from = indicator.getValue(l, fromSlot);
				double to = indicator.getValue(l, toSlot);
				boolean fromProvisional = indicator.isProvisional(l, fromSlot);
				boolean toProvisional = indicator.isProvisional(l, toSlot);
				addValues(row, lineLabel, from, to, fromProvisional || toProvisional);
				row++;
			}
		}

		double change = toPrice - fromPrice;
		Color color = changeColor(change);
		line.setStroke(color);
		fromDot.setFill(color);
		toDot.setFill(color);
		BorderWidths widths = new BorderWidths(ChartStyle.CURSOR_BORDER);
		BorderStroke stroke = new BorderStroke(color, BorderStrokeStyle.SOLID, null, widths);
		box.setBorder(new Border(stroke));
	}

	/**
	 * Adds a row of values to the table: its name, the values at the first and
	 * at the second point, and the change, in the units of the chart and in
	 * percentage, in the color of its sign. A provisional row is fainter, its
	 * name excepted.
	 *
	 * @param row         The row.
	 * @param name        The label of the name of the row.
	 * @param from        The value at the first point, NaN if there is none.
	 * @param to          The value at the second point, NaN if there is none.
	 * @param provisional Whether a value is provisional.
	 */
	private void addValues(int row, Label name, double from, double to, boolean provisional) {
		String fromText = RulerMeasure.valueText(from, decimals);
		String toText = RulerMeasure.valueText(to, decimals);
		String changeText = RulerMeasure.changeText(from, to, decimals);
		String percentText = RulerMeasure.percentText(from, to);
		Color changeColor = changeColor(to - from);
		Label fromLabel = createLabel(fromText, ChartStyle.CURSOR_TEXT);
		Label toLabel = createLabel(toText, ChartStyle.CURSOR_TEXT);
		Label changeLabel = createLabel(changeText, changeColor);
		Label percentLabel = createLabel(percentText, changeColor);
		Label[] values = { fromLabel, toLabel, changeLabel, percentLabel };
		box.add(name, 0, row);
		for (int column = 1; column < COLUMNS; column++) {
			Label value = values[column - 1];
			if (provisional) {
				value.setOpacity(ChartStyle.FAINT_OPACITY);
			}
			box.add(value, column, row);
		}
	}

	/**
	 * @param change A change, NaN if there is none.
	 * @return The color of a move up, of a move down, or the color of the text
	 *         without a move.
	 */
	private static Color changeColor(double change) {
		if (change > 0) {
			return ChartStyle.RULER_UP;
		}
		if (change < 0) {
			return ChartStyle.RULER_DOWN;
		}
		return ChartStyle.CURSOR_TEXT;
	}

	/**
	 * @param text  The text.
	 * @param color The color of the text.
	 * @return A label of the table, in the font of the labels of the axes.
	 */
	private static Label createLabel(String text, Color color) {
		Label label = new Label(text);
		label.setFont(ChartStyle.FONT);
		label.setTextFill(color);
		return label;
	}

	/**
	 * Places the nodes at the points of the measure with the scales of the pane,
	 * the line at the middle of the pixels so it is sharp, and the box beside
	 * the second point, at its right and below it, or at the other side where
	 * it would leave the pane. Without a measure, nothing is shown.
	 *
	 * @param timeScale  The time scale of the pane.
	 * @param priceScale The price scale of the pane.
	 * @param width      The width of the pane.
	 * @param height     The height of the pane.
	 */
	void place(TimeScale timeScale, PriceScale priceScale, double width, double height) {
		if (!measuring) {
			return;
		}
		double fromX = Math.floor(timeScale.slotX(fromSlot)) + 0.5;
		double fromY = Math.floor(priceScale.toY(fromPrice)) + 0.5;
		double toX = Math.floor(timeScale.slotX(toSlot)) + 0.5;
		double toY = Math.floor(priceScale.toY(toPrice)) + 0.5;
		line.setStartX(fromX);
		line.setStartY(fromY);
		line.setEndX(toX);
		line.setEndY(toY);
		fromDot.setCenterX(fromX);
		fromDot.setCenterY(fromY);
		toDot.setCenterX(toX);
		toDot.setCenterY(toY);

		// The labels of the table are new after each move: the style gives them
		// their skins, without which they have no size yet.
		box.applyCss();
		double boxWidth = box.prefWidth(-1);
		double boxHeight = box.prefHeight(boxWidth);
		double boxX = toX + BOX_OFFSET;
		if (boxX + boxWidth > width) {
			boxX = toX - BOX_OFFSET - boxWidth;
		}
		double boxY = toY + BOX_OFFSET;
		if (boxY + boxHeight > height) {
			boxY = toY - BOX_OFFSET - boxHeight;
		}
		boxX = Math.max(boxX, 0);
		boxY = Math.max(boxY, 0);
		box.resizeRelocate(Math.floor(boxX), Math.floor(boxY), boxWidth, boxHeight);
		box.layout();

		List<Node> nodes = getNodes();
		for (Node node : nodes) {
			node.setVisible(true);
		}
	}

	/**
	 * Clears the measure and hides the nodes.
	 */
	void clear() {
		measuring = false;
		List<Node> nodes = getNodes();
		for (Node node : nodes) {
			node.setVisible(false);
		}
	}
}
