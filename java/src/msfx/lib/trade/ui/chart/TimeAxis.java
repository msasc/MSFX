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

import javafx.beans.InvalidationListener;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;

/**
 * The time axis under a chart pane, as wide as the pane: the labels of round
 * calendar boundaries at the centers of their slots, with a short tick, drawn
 * on a canvas with the time scale of the pane each time the pane redraws, and
 * the label of the slot under the mouse, a scene node over the canvas. Its
 * height is fixed: two lines in an intraday chart, the day and the time, one
 * line in a daily or weekly chart. See {@link TimeTicks}.
 *
 * @author Miquel Sas
 */
class TimeAxis extends Pane {

	/**
	 * The approximate distance between two labels, in pixels.
	 */
	private static final double LABEL_SPACING = 70;

	/**
	 * The time scale of the pane.
	 */
	private final TimeScale timeScale;
	/**
	 * The period of the slots, in milliseconds.
	 */
	private final long period;
	/**
	 * The kind of chart, which gives the lines of the labels.
	 */
	private final TimeTicks.Kind kind;
	/**
	 * The height of a line of text, in pixels.
	 */
	private final double lineHeight;
	/**
	 * The canvas, sized with the axis and not laid out by it.
	 */
	private final Canvas canvas = new Canvas();
	/**
	 * The label of the slot under the mouse, a scene node over the canvas that
	 * moves without redrawing it.
	 */
	private final Label cursorLabel = ChartStyle.createCursorLabel();
	/**
	 * The slot under the mouse.
	 */
	private long cursorSlot;
	/**
	 * The x coordinate of the vertical line of the mouse, or NaN when the mouse
	 * is not over the pane.
	 */
	private double cursorX = Double.NaN;

	/**
	 * Creates the axis of a time scale.
	 *
	 * @param timeScale The time scale of the pane.
	 * @param period    The period of the slots, in milliseconds.
	 */
	TimeAxis(TimeScale timeScale, long period) {
		this.timeScale = timeScale;
		this.period = period;
		this.kind = TimeTicks.kindOf(period);
		setBackground(ChartStyle.background());
		canvas.setManaged(false);
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		getChildren().add(canvas);
		cursorLabel.setTextAlignment(TextAlignment.CENTER);
		getChildren().add(cursorLabel);

		Text measure = new Text("00/00/00");
		measure.setFont(ChartStyle.FONT);
		Bounds bounds = measure.getLayoutBounds();
		lineHeight = bounds.getHeight();
		int lines = (kind == TimeTicks.Kind.INTRADAY ? 2 : 1);
		double height = Math.ceil(ChartStyle.TICK + ChartStyle.PADDING + lines * lineHeight + ChartStyle.PADDING);
		setMinHeight(height);
		setPrefHeight(height);
		setMaxHeight(height);

		InvalidationListener resized = observable -> redraw();
		widthProperty().addListener(resized);
	}

	/**
	 * Redraws the labels with the current time scale, each centered on its slot
	 * within the plot band, skipping those that would be cut at the edges.
	 */
	void redraw() {
		double width = getWidth();
		double height = getHeight();
		GraphicsContext gc = canvas.getGraphicsContext2D();
		gc.clearRect(0, 0, width, height);
		if (width <= 0) {
			return;
		}
		gc.setStroke(ChartStyle.BORDER);
		gc.setLineWidth(1);
		gc.strokeLine(0, 0.5, width, 0.5);

		long firstSlot = timeScale.getFirstVisibleSlot();
		long lastSlot = timeScale.getLastVisibleSlot();
		double slotWidth = timeScale.getSlotWidth();
		SlotIndex index = timeScale.getIndex();
		List<TimeTicks.Tick> ticks = TimeTicks.ticks(firstSlot, lastSlot, period, slotWidth, LABEL_SPACING, index);
		double left = timeScale.getPlotLeft();
		double right = timeScale.getPlotRight();
		double firstLineY = ChartStyle.TICK + ChartStyle.PADDING + lineHeight / 2;
		double secondLineY = firstLineY + lineHeight;
		double timeLineY = (kind == TimeTicks.Kind.INTRADAY ? secondLineY : firstLineY);
		gc.setFont(ChartStyle.FONT);
		gc.setFill(ChartStyle.TEXT);
		gc.setStroke(ChartStyle.TEXT);
		gc.setTextAlign(TextAlignment.CENTER);
		gc.setTextBaseline(VPos.CENTER);
		Text measure = new Text();
		measure.setFont(ChartStyle.FONT);
		for (TimeTicks.Tick tick : ticks) {
			long slot = tick.slot();
			double center = timeScale.slotX(slot);
			double x = Math.floor(center) + 0.5;
			if (x < left || x > right) {
				continue;
			}
			String date = tick.date();
			String time = tick.time();
			measure.setText(date.length() >= time.length() ? date : time);
			Bounds bounds = measure.getLayoutBounds();
			double half = bounds.getWidth() / 2;
			if (x - half < 0 || x + half > width) {
				continue;
			}
			gc.strokeLine(x, 0, x, ChartStyle.TICK);
			if (!date.isEmpty()) {
				gc.fillText(date, x, firstLineY);
			}
			if (!time.isEmpty()) {
				gc.fillText(time, x, timeLineY);
			}
		}
		placeCursor();
	}

	/**
	 * Shows the label of the slot under the mouse.
	 *
	 * @param slot The slot under the mouse.
	 * @param x    The x coordinate of the vertical line of the mouse.
	 */
	void showCursor(long slot, double x) {
		cursorSlot = slot;
		cursorX = x;
		placeCursor();
	}

	/**
	 * Hides the label of the mouse, when the mouse leaves the pane.
	 */
	void hideCursor() {
		cursorX = Double.NaN;
		cursorLabel.setVisible(false);
	}

	/**
	 * Places the label of the mouse centered on the vertical line and within
	 * the axis, with the start of the slot in full.
	 */
	private void placeCursor() {
		if (Double.isNaN(cursorX)) {
			return;
		}
		List<String> lines = TimeTicks.cursorLines(cursorSlot, period);
		StringBuilder text = new StringBuilder();
		for (String line : lines) {
			if (!text.isEmpty()) {
				text.append("\n");
			}
			text.append(line);
		}
		cursorLabel.setText(text.toString());
		double labelWidth = cursorLabel.prefWidth(-1);
		double labelHeight = cursorLabel.prefHeight(labelWidth);
		double x = cursorX - labelWidth / 2;
		x = Math.min(x, getWidth() - labelWidth);
		x = Math.max(x, 0);
		double y = (getHeight() - labelHeight) / 2;
		y = Math.max(y, 0);
		cursorLabel.resizeRelocate(Math.floor(x), Math.floor(y), labelWidth, labelHeight);
		cursorLabel.setVisible(true);
	}
}
