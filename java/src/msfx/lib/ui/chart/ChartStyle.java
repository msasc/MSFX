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
package msfx.lib.ui.chart;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

/**
 * The colors, the font and the sizes shared by the panes of a chart and its
 * axes, until colors and configurations are discussed.
 *
 * @author Miquel Sas
 */
class ChartStyle {
	private ChartStyle() { }

	/**
	 * The color of the background.
	 */
	static final Color BACKGROUND = Color.rgb(24, 24, 28);
	/**
	 * The color of the toolbar: a shade of the background, a bit lighter on a
	 * dark chart and a bit darker on a light one.
	 */
	static final Color TOOLBAR = shade(BACKGROUND, 0.06);
	/**
	 * The base color of the controls of the toolbar, a further shade of the
	 * background, from which JavaFX derives their colors and their text.
	 */
	static final Color CONTROL = shade(BACKGROUND, 0.14);
	/**
	 * The background of the lists of the controls of the toolbar, like the
	 * drop-down of a combo box.
	 */
	static final Color LIST = shade(BACKGROUND, 0.08);
	/**
	 * The background of an item of a list under the mouse.
	 */
	static final Color HOVER = shade(BACKGROUND, 0.18);
	/**
	 * The background of the selected item of a list.
	 */
	static final Color SELECTION = shade(BACKGROUND, 0.26);
	/**
	 * The ring of the control that has the focus.
	 */
	static final Color FOCUS = shade(BACKGROUND, 0.40);
	/**
	 * The color of the marks of the controls, like the arrow of a combo box.
	 */
	static final Color MARK = shade(BACKGROUND, 0.60);
	/**
	 * The color of the thumb of a scroll bar, with a little more contrast than
	 * the other controls so it is seen at a glance.
	 */
	static final Color THUMB = shade(BACKGROUND, 0.30);
	/**
	 * The color of the thumb of a scroll bar under the mouse.
	 */
	static final Color THUMB_HOVER = shade(BACKGROUND, 0.38);
	/**
	 * The color of the labels and the ticks of the axes.
	 */
	static final Color TEXT = Color.rgb(180, 180, 180);
	/**
	 * The color of the lines that separate the axes from the chart.
	 */
	static final Color BORDER = Color.rgb(70, 70, 70);
	/**
	 * The color of the background of the labels of the mouse.
	 */
	static final Color CURSOR_BACKGROUND = Color.rgb(60, 60, 72);
	/**
	 * The color of the text of the labels of the mouse.
	 */
	static final Color CURSOR_TEXT = Color.rgb(240, 240, 240);
	/**
	 * The font of the labels of the axes, small but readable.
	 */
	static final Font FONT = Font.font(11);
	/**
	 * The length of a tick of an axis, in pixels.
	 */
	static final double TICK = 4;
	/**
	 * The space around the labels of an axis, in pixels.
	 */
	static final double PADDING = 4;
	/**
	 * The padding inside a label of the mouse, in pixels.
	 */
	static final double CURSOR_PADDING = 3;
	/**
	 * The width of the border of a label of the mouse, in pixels.
	 */
	static final double CURSOR_BORDER = 1;

	/**
	 * Returns a shade of a color: lighter if the color is dark, darker if it is
	 * light.
	 *
	 * @param color  The color.
	 * @param amount The amount, from 0 (the color) to 1 (white or black).
	 * @return The shade.
	 */
	static Color shade(Color color, double amount) {
		boolean dark = color.getBrightness() < 0.5;
		Color target = dark ? Color.WHITE : Color.BLACK;
		Color shade = color.interpolate(target, amount);
		return shade;
	}

	/**
	 * Writes a color for a CSS style, as rgb(r, g, b).
	 *
	 * @param color The color.
	 * @return The CSS color.
	 */
	static String toCSS(Color color) {
		long red = Math.round(color.getRed() * 255);
		long green = Math.round(color.getGreen() * 255);
		long blue = Math.round(color.getBlue() * 255);
		StringBuilder css = new StringBuilder();
		css.append("rgb(");
		css.append(red);
		css.append(", ");
		css.append(green);
		css.append(", ");
		css.append(blue);
		css.append(")");
		return css.toString();
	}

	/**
	 * @return The background of the panes and the axes.
	 */
	static Background background() {
		BackgroundFill fill = new BackgroundFill(BACKGROUND, null, null);
		Background background = new Background(fill);
		return background;
	}

	/**
	 * Creates a label of the mouse for an axis: a box with a border, not laid
	 * out, transparent to the mouse and hidden until the mouse moves over the
	 * pane.
	 *
	 * @return The label.
	 */
	static Label createCursorLabel() {
		BackgroundFill fill = new BackgroundFill(CURSOR_BACKGROUND, null, null);
		BorderWidths widths = new BorderWidths(CURSOR_BORDER);
		BorderStroke stroke = new BorderStroke(TEXT, BorderStrokeStyle.SOLID, null, widths);
		Label label = new Label();
		label.setBackground(new Background(fill));
		label.setBorder(new Border(stroke));
		label.setFont(FONT);
		label.setTextFill(CURSOR_TEXT);
		label.setPadding(new Insets(1, CURSOR_PADDING, 1, CURSOR_PADDING));
		label.setManaged(false);
		label.setMouseTransparent(true);
		label.setVisible(false);
		return label;
	}
}
