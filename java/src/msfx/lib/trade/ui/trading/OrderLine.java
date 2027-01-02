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
package msfx.lib.trade.ui.trading;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.input.MouseEvent;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import msfx.lib.trade.ui.chart.ChartStyle;

/**
 * A level of the position over the image, only for the person: a line in a color,
 * with its text at one side. The orders can be dragged up and down. While it is
 * not decided yet, its line is dashed.
 *
 * @author Miquel Sas
 */
class OrderLine extends Group {

	/**
	 * The height where the mouse takes the line, in pixels.
	 */
	private static final double GRIP = 11;
	/**
	 * The space around the text, in pixels.
	 */
	private static final double PADDING = 3;
	/**
	 * The space from the text to the side of the image, in pixels.
	 */
	private static final double MARGIN = 8;
	/**
	 * The dashes of a line not decided yet, in pixels.
	 */
	private static final double DASH = 6;
	/**
	 * The color behind the text, that of the image, a bit transparent.
	 */
	private static final Color BACKGROUND = Color.rgb(24, 24, 28, 0.85);

	/**
	 * The line.
	 */
	private final Line line = new Line();
	/**
	 * Where the mouse takes it.
	 */
	private final Rectangle grip = new Rectangle();
	/**
	 * The text.
	 */
	private final Text text = new Text();
	/**
	 * What is behind the text.
	 */
	private final Rectangle background = new Rectangle();
	/**
	 * Whether the text is at the right side.
	 */
	private final boolean right;
	/**
	 * The distance from the line to the mouse when it was pressed.
	 */
	private double offset;
	/**
	 * Whether the line follows the mouse.
	 */
	private boolean dragged;

	/**
	 * @param color The color.
	 * @param right Whether the text is at the right side, or at the left one.
	 */
	OrderLine(Color color, boolean right) {
		this.right = right;
		line.setStroke(color);
		line.setMouseTransparent(true);
		grip.setFill(Color.TRANSPARENT);
		grip.setHeight(GRIP);
		grip.setMouseTransparent(true);
		text.setFill(color);
		text.setFont(ChartStyle.FONT);
		text.setTextOrigin(VPos.TOP);
		text.setMouseTransparent(true);
		background.setFill(BACKGROUND);
		background.setMouseTransparent(true);
		getChildren().addAll(line, background, text, grip);
		setManaged(false);
		setVisible(false);
	}

	/**
	 * Lets the line be dragged.
	 *
	 * @param pressed  What to do when it is pressed. It tells whether the line can
	 *                 be dragged now.
	 * @param moved    What to do with each new height.
	 * @param released What to do when it is released.
	 */
	void setOnDrag(BooleanSupplier pressed, DoubleConsumer moved, Runnable released) {
		grip.setMouseTransparent(false);
		grip.setCursor(Cursor.V_RESIZE);
		EventHandler<MouseEvent> press = event -> {
			dragged = pressed.getAsBoolean();
			offset = event.getY() - line.getStartY();
			event.consume();
		};
		EventHandler<MouseEvent> drag = event -> {
			if (dragged) {
				moved.accept(event.getY() - offset);
			}
			event.consume();
		};
		EventHandler<MouseEvent> release = event -> {
			if (dragged) {
				dragged = false;
				released.run();
			}
			event.consume();
		};
		grip.setOnMousePressed(press);
		grip.setOnMouseDragged(drag);
		grip.setOnMouseReleased(release);
	}

	/**
	 * Shows the line.
	 *
	 * @param width   The width of the image.
	 * @param height  The height of the line, from the top.
	 * @param label   Its text.
	 * @param decided False if it is not decided yet.
	 */
	void show(double width, double height, String label, boolean decided) {
		// At the center of the pixel, so it is one wide.
		double y = Math.floor(height) + 0.5;
		line.setStartX(0);
		line.setEndX(width);
		line.setStartY(y);
		line.setEndY(y);
		line.getStrokeDashArray().clear();
		if (!decided) {
			line.getStrokeDashArray().add(DASH);
		}
		grip.setWidth(width);
		grip.setY(y - GRIP / 2);
		text.setText(label);
		Bounds bounds = text.getLayoutBounds();
		double boxWidth = bounds.getWidth() + 2 * PADDING;
		double boxHeight = bounds.getHeight() + 2;
		double x = right ? width - MARGIN - boxWidth : MARGIN;
		// Above the line, or below it if there is no space.
		double top = y - boxHeight - 2;
		if (top < 0) {
			top = y + 2;
		}
		background.setX(x);
		background.setY(top);
		background.setWidth(boxWidth);
		background.setHeight(boxHeight);
		text.setX(x + PADDING);
		text.setY(top + 1);
		setVisible(true);
	}
}
