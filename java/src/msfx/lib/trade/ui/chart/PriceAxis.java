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

import java.util.ArrayList;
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
 * The price axis at the right of a chart pane: the labels of round prices at
 * their heights, with a short tick, drawn on a canvas with the price scale of
 * the pane each time the pane redraws, and the label of the price at the
 * height of the mouse, a scene node over the canvas. First stage, a first
 * approximation.
 * <p>
 * Its width fits the widest label and the label of the mouse, so they always
 * fit; it grows when wider labels need it and does not shrink, so the chart
 * does not jump while panning.
 *
 * @author Miquel Sas
 */
class PriceAxis extends Pane {

	/**
	 * The approximate distance between two labels, in pixels.
	 */
	private static final double LABEL_SPACING = 60;

	/**
	 * The price scale of the pane.
	 */
	private final PriceScale priceScale;
	/**
	 * The canvas, sized with the axis and not laid out by it.
	 */
	private final Canvas canvas = new Canvas();
	/**
	 * The label of the price at the height of the mouse, a scene node over the
	 * canvas that moves without redrawing it.
	 */
	private final Label cursorLabel = ChartStyle.createCursorLabel();
	/**
	 * The y coordinate of the mouse, or NaN when the mouse is not over the pane.
	 */
	private double cursorY = Double.NaN;
	/**
	 * The decimals of the labels, plus one for the label of the mouse.
	 */
	private int cursorDecimals = 0;

	/**
	 * Creates the axis of a price scale.
	 *
	 * @param priceScale The price scale of the pane.
	 */
	PriceAxis(PriceScale priceScale) {
		this.priceScale = priceScale;
		setBackground(ChartStyle.background());
		canvas.setManaged(false);
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		getChildren().add(canvas);
		getChildren().add(cursorLabel);

		InvalidationListener resized = observable -> redraw();
		widthProperty().addListener(resized);
	}

	/**
	 * Redraws the labels with the current price scale: chooses the round step
	 * for the height, makes the width fit the widest label and the label of the
	 * mouse, and draws each label with its tick, skipping those that would be
	 * cut at the edges.
	 */
	void redraw() {
		double width = getWidth();
		double height = getHeight();
		GraphicsContext gc = canvas.getGraphicsContext2D();
		gc.clearRect(0, 0, width, height);
		if (height <= 0) {
			return;
		}

		// The range shown is the one of the whole height, the spaces included.
		double top = priceScale.toPrice(0);
		double bottom = priceScale.toPrice(height);
		double low = Math.min(top, bottom);
		double high = Math.max(top, bottom);
		int parts = (int) Math.max(1, Math.round(height / LABEL_SPACING));
		double step = Ticks.step(high - low, parts);
		int decimals = Ticks.decimals(step);
		cursorDecimals = decimals + 1;
		List<Double> values = Ticks.values(low, high, step);
		List<String> labels = new ArrayList<>();
		double widest = 0;
		Text measure = new Text();
		measure.setFont(ChartStyle.FONT);
		for (double value : values) {
			String label = Ticks.format(value, decimals);
			labels.add(label);
			measure.setText(label);
			Bounds bounds = measure.getLayoutBounds();
			double labelWidth = bounds.getWidth();
			widest = Math.max(widest, labelWidth);
		}
		// The label of the mouse has one decimal more, its padding and its
		// border: the widest one is at either end of the range.
		double cursorWidest = 0;
		double[] ends = { low, high };
		for (double end : ends) {
			String text = Ticks.format(end, cursorDecimals);
			measure.setText(text);
			Bounds bounds = measure.getLayoutBounds();
			double textWidth = bounds.getWidth();
			cursorWidest = Math.max(cursorWidest, textWidth);
		}
		double cursorWidth = cursorWidest + 2 * ChartStyle.CURSOR_PADDING + 2 * ChartStyle.CURSOR_BORDER;
		double labelsWidth = ChartStyle.PADDING + widest + ChartStyle.PADDING;
		double minimum = Math.ceil(ChartStyle.TICK + Math.max(labelsWidth, cursorWidth) + 1);
		setMinWidth(minimum);
		if (getPrefWidth() < minimum) {
			setPrefWidth(minimum);
		}

		gc.setStroke(ChartStyle.BORDER);
		gc.setLineWidth(1);
		gc.strokeLine(0.5, 0, 0.5, height);
		Bounds fontBounds = measure.getLayoutBounds();
		double fontHeight = fontBounds.getHeight();
		gc.setFont(ChartStyle.FONT);
		gc.setFill(ChartStyle.TEXT);
		gc.setStroke(ChartStyle.TEXT);
		gc.setTextAlign(TextAlignment.LEFT);
		gc.setTextBaseline(VPos.CENTER);
		for (int i = 0; i < values.size(); i++) {
			double value = values.get(i);
			String label = labels.get(i);
			double y = priceScale.toY(value);
			boolean cut = y < fontHeight / 2 || y > height - fontHeight / 2;
			if (cut) {
				continue;
			}
			double lineY = Math.floor(y) + 0.5;
			gc.strokeLine(0, lineY, ChartStyle.TICK, lineY);
			gc.fillText(label, ChartStyle.TICK + ChartStyle.PADDING, lineY);
		}
		placeCursor();
	}

	/**
	 * Shows the label of the price at the height of the mouse.
	 *
	 * @param y The y coordinate of the mouse, the one of the horizontal line.
	 */
	void showCursor(double y) {
		cursorY = y;
		placeCursor();
	}

	/**
	 * Hides the label of the mouse, when the mouse leaves the pane.
	 */
	void hideCursor() {
		cursorY = Double.NaN;
		cursorLabel.setVisible(false);
	}

	/**
	 * Places the label of the mouse at its height, from the tick to the right
	 * edge and within the axis, with the price there, which a pan or a zoom
	 * changes.
	 */
	private void placeCursor() {
		if (Double.isNaN(cursorY)) {
			return;
		}
		double price = priceScale.toPrice(cursorY);
		String text = Ticks.format(price, cursorDecimals);
		cursorLabel.setText(text);
		double width = getWidth() - ChartStyle.TICK;
		double height = cursorLabel.prefHeight(width);
		double y = cursorY - height / 2;
		y = Math.max(y, 0);
		y = Math.min(y, getHeight() - height);
		cursorLabel.resizeRelocate(ChartStyle.TICK, Math.floor(y), width, height);
		cursorLabel.setVisible(true);
	}
}
