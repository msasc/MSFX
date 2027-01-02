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

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;

/**
 * The icons of the player of images, drawn in code on a grid of 16 by 16 pixels.
 * Each method creates a new node.
 *
 * @author Miquel Sas
 */
final class PlayerIcons {
	private PlayerIcons() { }

	/**
	 * The color of the icons, a muted gray.
	 */
	private static final Color GRAY = Color.rgb(90, 90, 98);

	/**
	 * @return The icon that plays: a triangle to the right.
	 */
	static Node play() {
		Polygon triangle = triangle(4, 13);
		Node icon = icon(triangle);
		return icon;
	}

	/**
	 * @return The icon that pauses: two bars.
	 */
	static Node pause() {
		Rectangle left = bar(4, 3);
		Rectangle right = bar(9, 3);
		Node icon = icon(left, right);
		return icon;
	}

	/**
	 * @return The icon of one step back: a bar and a triangle to the left.
	 */
	static Node back() {
		Rectangle bar = bar(3, 2);
		Polygon triangle = triangle(13, 6);
		Node icon = icon(bar, triangle);
		return icon;
	}

	/**
	 * @return The icon of one step forward: a triangle to the right and a bar.
	 */
	static Node forward() {
		Polygon triangle = triangle(3, 10);
		Rectangle bar = bar(11, 2);
		Node icon = icon(triangle, bar);
		return icon;
	}

	/**
	 * @param base The x of the base.
	 * @param tip  The x of the tip.
	 * @return A triangle that points from the base to the tip.
	 */
	private static Polygon triangle(double base, double tip) {
		Polygon triangle = new Polygon(base, 3, base, 13, tip, 8);
		triangle.setFill(GRAY);
		return triangle;
	}

	/**
	 * @param x     The x of the left side.
	 * @param width The width.
	 * @return A vertical bar.
	 */
	private static Rectangle bar(double x, double width) {
		Rectangle bar = new Rectangle(x, 3, width, 10);
		bar.setFill(GRAY);
		return bar;
	}

	/**
	 * @param shapes The shapes.
	 * @return The icon, of the whole size of the grid whatever its shapes.
	 */
	private static Node icon(Node... shapes) {
		Rectangle grid = new Rectangle(16, 16);
		grid.setFill(Color.TRANSPARENT);
		Group icon = new Group(grid);
		icon.getChildren().addAll(shapes);
		return icon;
	}
}
