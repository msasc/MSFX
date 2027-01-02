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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javafx.geometry.Bounds;
import javafx.geometry.HPos;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.ui.chart.ChartLayer;
import msfx.lib.trade.ui.chart.ChartStyle;
import msfx.lib.trade.ui.chart.PriceScale;
import msfx.lib.trade.ui.chart.RulerMeasure;
import msfx.lib.trade.ui.chart.SlotIndex;
import msfx.lib.trade.ui.chart.TimeScale;
import msfx.lib.trade.ui.chart.TimeTicks;

/**
 * The layer of the drawings of a chart pane, on top of the other layers: every
 * drawing shown, in the order they were placed, in the color of the drawings,
 * the selected one brighter and thicker, and the one being placed, fainter,
 * while the mouse drags. The lines are at
 * the middle of the pixels, so they are sharp; a bar is at the center of its
 * position. The rules write their labels in boxes like those of the ruler:
 * <ul>
 * <li>a vertical rule, the price at each end, at the right of the segment, and
 * the change from the first price to the second, in price and in percentage,
 * at its left, in the color of a move up or down;</li>
 * <li>a horizontal rule, the time of the bar at each end, under the segment,
 * and the bars and the calendar time between them, above it, as the ruler
 * counts them.</li>
 * </ul>
 * The drawings take no part in fitting the price scale: a line far from the
 * bars would squash them.
 *
 * @author Miquel Sas
 */
public class DrawingLayer extends ChartLayer {

	/**
	 * Half the length of the ticks at the ends of a rule, in pixels.
	 */
	private static final double TICK = 4;
	/**
	 * The space between a label and the line or point it belongs to, in pixels.
	 */
	private static final double LABEL_GAP = 6;
	/**
	 * The padding inside the box of a label, in pixels.
	 */
	private static final double LABEL_PADDING = 3;
	/**
	 * The width of the lines of the selected drawing, in pixels.
	 */
	private static final double SELECTED_WIDTH = 2;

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
	 * The drawings, in the order they were placed.
	 */
	private final List<Drawing> drawings = new ArrayList<>();
	/**
	 * The drawing being placed, or null.
	 */
	private Drawing preview;
	/**
	 * The selected drawing, drawn brighter and thicker, or null.
	 */
	private Drawing selected;
	/**
	 * The index of the slots with a bar, to count the bars of a horizontal rule,
	 * or null until the pane reads it or if the series has no bars.
	 */
	private SlotIndex barIndex;

	/**
	 * Creates the layer of a series, without drawings.
	 *
	 * @param period   The period of the slots, in milliseconds.
	 * @param decimals The number of decimals of the prices.
	 */
	public DrawingLayer(long period, int decimals) {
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
	}

	/**
	 * @param barIndex The index of the slots with a bar, or null if the series
	 *                 has no bars.
	 */
	public void setBarIndex(SlotIndex barIndex) {
		this.barIndex = barIndex;
	}

	/**
	 * Adds a drawing on top of the others.
	 *
	 * @param drawing The drawing.
	 */
	public void add(Drawing drawing) {
		drawings.add(drawing);
	}

	/**
	 * Removes a drawing.
	 *
	 * @param drawing The drawing.
	 */
	public void remove(Drawing drawing) {
		drawings.remove(drawing);
	}

	/**
	 * Puts a drawing in the place of another, the one moved for the one it was.
	 *
	 * @param drawing     The drawing replaced.
	 * @param replacement The drawing that takes its place.
	 */
	public void replace(Drawing drawing, Drawing replacement) {
		int index = drawings.indexOf(drawing);
		drawings.set(index, replacement);
	}

	/**
	 * @param selected The selected drawing, drawn brighter and thicker, or null.
	 */
	public void setSelected(Drawing selected) {
		this.selected = selected;
	}

	/**
	 * @return The drawings, in the order they were placed, not to be modified.
	 */
	public List<Drawing> getDrawings() {
		List<Drawing> placed = Collections.unmodifiableList(drawings);
		return placed;
	}

	/**
	 * @param preview The drawing being placed, drawn fainter, or null.
	 */
	public void setPreview(Drawing preview) {
		this.preview = preview;
	}

	/**
	 * Nothing to read: the drawings keep their points.
	 *
	 * @param firstSlot The first visible slot.
	 * @param lastSlot  The last visible slot.
	 */
	@Override
	protected void read(long firstSlot, long lastSlot) {
	}

	/**
	 * @return NaN: the drawings take no part in fitting the price scale.
	 */
	@Override
	protected double getMinimum() {
		return Double.NaN;
	}

	/**
	 * @return NaN: the drawings take no part in fitting the price scale.
	 */
	@Override
	protected double getMaximum() {
		return Double.NaN;
	}

	/**
	 * Draws the drawings shown and, fainter, the one being placed.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	@Override
	protected void draw(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale) {
		gc.setFont(ChartStyle.FONT);
		for (Drawing drawing : drawings) {
			if (drawing.isShown()) {
				boolean isSelected = drawing == selected;
				Color color = isSelected ? ChartStyle.DRAWING_SELECTED : ChartStyle.DRAWING;
				double lineWidth = isSelected ? SELECTED_WIDTH : 1;
				drawDrawing(gc, timeScale, priceScale, drawing, color, lineWidth);
			}
		}
		if (preview != null) {
			gc.setGlobalAlpha(ChartStyle.FAINT_OPACITY);
			drawDrawing(gc, timeScale, priceScale, preview, ChartStyle.DRAWING, 1);
			gc.setGlobalAlpha(1);
		}
	}

	/**
	 * Draws a drawing by its kind.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 * @param drawing    The drawing.
	 * @param color      The color of its lines.
	 * @param lineWidth  The width of its lines, in pixels.
	 */
	private void drawDrawing(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, Drawing drawing,
			Color color, double lineWidth) {
		double width = gc.getCanvas().getWidth();
		double height = gc.getCanvas().getHeight();
		double x1 = sharp(timeScale.slotX(drawing.getFromSlot()));
		double y1 = sharp(priceScale.toY(drawing.getFromPrice()));
		double x2 = sharp(timeScale.slotX(drawing.getToSlot()));
		double y2 = sharp(priceScale.toY(drawing.getToPrice()));
		gc.setStroke(color);
		gc.setLineWidth(lineWidth);
		Runnable action = switch (drawing.getKind()) {
			case VERTICAL_LINE:
				yield () -> gc.strokeLine(x1, 0, x1, height);
			case VERTICAL_SEGMENT:
				yield () -> gc.strokeLine(x1, y1, x1, y2);
			case HORIZONTAL_LINE:
				yield () -> gc.strokeLine(0, y1, width, y1);
			case HORIZONTAL_LINE_FROM_BAR:
				yield () -> gc.strokeLine(x1, y1, width, y1);
			case HORIZONTAL_SEGMENT:
				yield () -> gc.strokeLine(x1, y1, x2, y1);
			case TREND_LINE:
				yield () -> gc.strokeLine(x1, y1, x2, y2);
			case VERTICAL_RULE:
				yield () -> drawVerticalRule(gc, drawing, x1, y1, y2);
			case HORIZONTAL_RULE:
				yield () -> drawHorizontalRule(gc, drawing, x1, x2, y1);
			case RECTANGLE:
				yield () -> drawRectangle(gc, x1, y1, x2, y2);
		};
		action.run();
	}

	/**
	 * Draws a vertical rule: the segment with a tick at each end, the price of
	 * each end at its right, and the change at the left of the middle, in the
	 * color of its sign.
	 *
	 * @param gc      The graphics context of the canvas.
	 * @param drawing The drawing.
	 * @param x       The x coordinate of the bar.
	 * @param y1      The y coordinate of the first price.
	 * @param y2      The y coordinate of the second price.
	 */
	private void drawVerticalRule(GraphicsContext gc, Drawing drawing, double x, double y1, double y2) {
		gc.strokeLine(x, y1, x, y2);
		gc.strokeLine(x - TICK, y1, x + TICK, y1);
		gc.strokeLine(x - TICK, y2, x + TICK, y2);
		double from = drawing.getFromPrice();
		double to = drawing.getToPrice();
		String fromText = RulerMeasure.valueText(from, decimals);
		String toText = RulerMeasure.valueText(to, decimals);
		String changeText = RulerMeasure.changeText(from, to, decimals);
		String percentText = RulerMeasure.percentText(from, to);
		StringBuilder change = new StringBuilder();
		change.append(changeText);
		change.append(" (");
		change.append(percentText);
		change.append(")");
		Color changeColor = changeColor(to - from);
		double labelX = x + TICK + LABEL_GAP;
		drawLabel(gc, fromText, ChartStyle.CURSOR_TEXT, ChartStyle.DRAWING, labelX, y1, HPos.LEFT, VPos.CENTER);
		drawLabel(gc, toText, ChartStyle.CURSOR_TEXT, ChartStyle.DRAWING, labelX, y2, HPos.LEFT, VPos.CENTER);
		double middle = (y1 + y2) / 2;
		double changeX = x - TICK - LABEL_GAP;
		drawLabel(gc, change.toString(), changeColor, changeColor, changeX, middle, HPos.RIGHT, VPos.CENTER);
	}

	/**
	 * Draws a rectangle between two opposite corners: its inside filled with the
	 * translucent fill of the drawings, so the bars under it still show, and its
	 * border in the color of the lines.
	 *
	 * @param gc The graphics context of the canvas.
	 * @param x1 The x coordinate of one corner.
	 * @param y1 The y coordinate of that corner.
	 * @param x2 The x coordinate of the opposite corner.
	 * @param y2 The y coordinate of the opposite corner.
	 */
	private static void drawRectangle(GraphicsContext gc, double x1, double y1, double x2, double y2) {
		double left = Math.min(x1, x2);
		double top = Math.min(y1, y2);
		double width = Math.abs(x2 - x1);
		double height = Math.abs(y2 - y1);
		gc.setFill(ChartStyle.DRAWING_FILL);
		gc.fillRect(left, top, width, height);
		gc.strokeRect(left, top, width, height);
	}

	/**
	 * Draws a horizontal rule: the segment with a tick at each end, the time of
	 * the bar of each end under it, and the bars and the calendar time between
	 * them above the middle.
	 *
	 * @param gc      The graphics context of the canvas.
	 * @param drawing The drawing.
	 * @param x1      The x coordinate of the first bar.
	 * @param x2      The x coordinate of the second bar.
	 * @param y       The y coordinate of the price.
	 */
	private void drawHorizontalRule(GraphicsContext gc, Drawing drawing, double x1, double x2, double y) {
		gc.strokeLine(x1, y, x2, y);
		gc.strokeLine(x1, y - TICK, x1, y + TICK);
		gc.strokeLine(x2, y - TICK, x2, y + TICK);
		long fromSlot = drawing.getFromSlot();
		long toSlot = drawing.getToSlot();
		String fromText = TimeTicks.barTime(fromSlot, period);
		String toText = TimeTicks.barTime(toSlot, period);
		RulerMeasure measure = RulerMeasure.of(fromSlot, toSlot, period, barIndex);
		StringBuilder between = new StringBuilder();
		between.append(measure.barsText(barName, barsName));
		between.append(", ");
		between.append(measure.timeText(period, units));
		double labelY = y + TICK + LABEL_GAP;
		drawLabel(gc, fromText, ChartStyle.CURSOR_TEXT, ChartStyle.DRAWING, x1, labelY, HPos.CENTER, VPos.TOP);
		drawLabel(gc, toText, ChartStyle.CURSOR_TEXT, ChartStyle.DRAWING, x2, labelY, HPos.CENTER, VPos.TOP);
		double middle = (x1 + x2) / 2;
		double betweenY = y - TICK - LABEL_GAP;
		String betweenText = between.toString();
		drawLabel(gc, betweenText, ChartStyle.CURSOR_TEXT, ChartStyle.DRAWING, middle, betweenY, HPos.CENTER,
				VPos.BOTTOM);
	}

	/**
	 * Draws a label: a box with a translucent background, so what is under it
	 * still shows, and a border, and the text inside, placed by an anchor point.
	 *
	 * @param gc          The graphics context of the canvas.
	 * @param text        The text.
	 * @param textColor   The color of the text.
	 * @param borderColor The color of the border.
	 * @param x           The x coordinate of the anchor.
	 * @param y           The y coordinate of the anchor.
	 * @param hpos        Where the anchor is in the box horizontally: its left
	 *                    side, its center or its right side.
	 * @param vpos        Where the anchor is in the box vertically: its top, its
	 *                    center or its bottom.
	 */
	private static void drawLabel(GraphicsContext gc, String text, Color textColor, Color borderColor, double x,
			double y, HPos hpos, VPos vpos) {
		Text measure = new Text(text);
		measure.setFont(ChartStyle.FONT);
		Bounds bounds = measure.getLayoutBounds();
		double boxWidth = Math.ceil(bounds.getWidth() + 2 * LABEL_PADDING);
		double boxHeight = Math.ceil(bounds.getHeight() + 2 * LABEL_PADDING);
		double left = switch (hpos) {
			case LEFT:
				yield x;
			case CENTER:
				yield x - boxWidth / 2;
			case RIGHT:
				yield x - boxWidth;
		};
		double top = switch (vpos) {
			case TOP:
				yield y;
			case CENTER:
				yield y - boxHeight / 2;
			case BASELINE:
				yield y - boxHeight / 2;
			case BOTTOM:
				yield y - boxHeight;
		};
		double boxX = Math.floor(left) + 0.5;
		double boxY = Math.floor(top) + 0.5;
		// The stroke and the width of the lines of the drawing are kept for the
		// rest of it.
		gc.save();
		gc.setLineWidth(1);
		gc.setFill(ChartStyle.DRAWING_LABEL_BACKGROUND);
		gc.fillRect(boxX, boxY, boxWidth, boxHeight);
		gc.setStroke(borderColor);
		gc.strokeRect(boxX, boxY, boxWidth, boxHeight);
		gc.setFill(textColor);
		gc.setTextAlign(TextAlignment.LEFT);
		gc.setTextBaseline(VPos.TOP);
		gc.fillText(text, boxX + LABEL_PADDING, boxY + LABEL_PADDING);
		gc.restore();
	}

	/**
	 * @param change A change.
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
	 * @param coordinate A coordinate.
	 * @return The middle of its pixel, where a line of one pixel is sharp.
	 */
	private static double sharp(double coordinate) {
		double middle = Math.floor(coordinate) + 0.5;
		return middle;
	}
}
