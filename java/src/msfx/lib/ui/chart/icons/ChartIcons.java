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
package msfx.lib.ui.chart.icons;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;

/**
 * The icons of the chart, drawn in code with JavaFX shapes, so they are sharp
 * at any display scale and their colors are parameters of the code. Each
 * method is a factory that creates a new node on each call, since a node can
 * be in only one place of the scene. The icons are designed on a grid of 16 by
 * 16 pixels, scaled to the size asked, with the lines at the middle of the
 * pixels; their colors are muted, without high contrast.
 *
 * @author Miquel Sas
 */
public class ChartIcons {
	private ChartIcons() { }

	/**
	 * The size of the grid of the design, in pixels.
	 */
	private static final double GRID = 16;
	/**
	 * The color of the lines of the icons.
	 */
	private static final Color GRAY = Color.rgb(165, 165, 172);
	/**
	 * The color of the bodies that go up.
	 */
	private static final Color UP = Color.rgb(84, 150, 142);
	/**
	 * The color of the bodies that go down.
	 */
	private static final Color DOWN = Color.rgb(176, 98, 95);

	/**
	 * Returns the icon of the line chart: a rising line through five points.
	 *
	 * @param size The size of the icon, in pixels.
	 * @return A new node.
	 */
	public static Node line(double size) {
		double unit = size / GRID;
		Polyline polyline = new Polyline();
		double[] points = { 1.5, 12.5, 5.5, 8.5, 8.5, 10.5, 11.5, 5.5, 14.5, 3.5 };
		for (double point : points) {
			polyline.getPoints().add(point * unit);
		}
		polyline.setStroke(GRAY);
		polyline.setStrokeWidth(1.5 * unit);
		polyline.setFill(null);
		polyline.setStrokeLineCap(StrokeLineCap.ROUND);
		Node icon = icon(size, polyline);
		return icon;
	}

	/**
	 * Returns the icon of the bar chart: three bars with the ticks of the open
	 * and the close.
	 *
	 * @param size The size of the icon, in pixels.
	 * @return A new node.
	 */
	public static Node bar(double size) {
		double unit = size / GRID;
		Path path = new Path();
		addBar(path, unit, 3.5, 6.5, 13.5, 11.5, 8.5);
		addBar(path, unit, 8.5, 2.5, 11.5, 9.5, 4.5);
		addBar(path, unit, 13.5, 4.5, 12.5, 5.5, 10.5);
		path.setStroke(GRAY);
		path.setStrokeWidth(unit);
		path.setStrokeLineCap(StrokeLineCap.SQUARE);
		Node icon = icon(size, path);
		return icon;
	}

	/**
	 * Returns the icon of the candle chart: three candles, two up and one down,
	 * with filled bodies and wicks.
	 *
	 * @param size The size of the icon, in pixels.
	 * @return A new node.
	 */
	public static Node candle(double size) {
		double unit = size / GRID;
		Node first = candleShape(unit, 3.5, 5.5, 14.5, 8, 12, UP);
		Node second = candleShape(unit, 8.5, 1.5, 10.5, 4, 8, UP);
		Node third = candleShape(unit, 13.5, 3.5, 12.5, 6, 10, DOWN);
		Node icon = icon(size, first, second, third);
		return icon;
	}

	/**
	 * Adds a bar to a path, on the grid of the design.
	 *
	 * @param path  The path.
	 * @param unit  The pixels of a unit of the grid.
	 * @param x     The x coordinate of the bar.
	 * @param high  The y coordinate of the high.
	 * @param low   The y coordinate of the low.
	 * @param open  The y coordinate of the open.
	 * @param close The y coordinate of the close.
	 */
	private static void addBar(Path path, double unit, double x, double high, double low, double open,
			double close) {
		MoveTo top = new MoveTo(x * unit, high * unit);
		LineTo bottom = new LineTo(x * unit, low * unit);
		MoveTo openStart = new MoveTo((x - 2) * unit, open * unit);
		LineTo openEnd = new LineTo(x * unit, open * unit);
		MoveTo closeStart = new MoveTo(x * unit, close * unit);
		LineTo closeEnd = new LineTo((x + 2) * unit, close * unit);
		path.getElements().addAll(top, bottom, openStart, openEnd, closeStart, closeEnd);
	}

	/**
	 * Returns a candle, on the grid of the design: the wick and the body, three
	 * units wide, in one color.
	 *
	 * @param unit       The pixels of a unit of the grid.
	 * @param x          The x coordinate of the wick.
	 * @param high       The y coordinate of the high.
	 * @param low        The y coordinate of the low.
	 * @param bodyTop    The y coordinate of the top of the body.
	 * @param bodyBottom The y coordinate of the bottom of the body.
	 * @param color      The color.
	 * @return The candle.
	 */
	private static Node candleShape(double unit, double x, double high, double low, double bodyTop,
			double bodyBottom, Color color) {
		Line wick = new Line(x * unit, high * unit, x * unit, low * unit);
		wick.setStroke(color);
		wick.setStrokeWidth(unit);
		double left = (x - 1.5) * unit;
		double width = 3 * unit;
		double top = bodyTop * unit;
		double height = (bodyBottom - bodyTop) * unit;
		Rectangle body = new Rectangle(left, top, width, height);
		body.setFill(color);
		Group candle = new Group(wick, body);
		return candle;
	}

	/**
	 * Returns an icon: its shapes over a transparent square of its size, so that
	 * all the icons have the same bounds whatever they draw.
	 *
	 * @param size   The size of the icon, in pixels.
	 * @param shapes The shapes.
	 * @return The icon.
	 */
	private static Node icon(double size, Node... shapes) {
		Rectangle bounds = new Rectangle(size, size);
		bounds.setFill(Color.TRANSPARENT);
		Group icon = new Group(bounds);
		icon.getChildren().addAll(shapes);
		return icon;
	}
}
