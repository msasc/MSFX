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
 * axes, until colors and configurations are discussed. Public only for what
 * the sub-packages use: the style of the controls of their dialogs, the font,
 * and the colors and opacities of their layers.
 *
 * @author Miquel Sas
 */
public class ChartStyle {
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
	 * The color of the default button of a dialog, a little lighter than the
	 * other buttons instead of the bright default of JavaFX.
	 */
	static final Color DEFAULT_BUTTON = shade(BACKGROUND, 0.24);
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
	 * The color of the background of the labels of the mouse, and of the labels
	 * of the rules drawn.
	 */
	public static final Color CURSOR_BACKGROUND = Color.rgb(60, 60, 72);
	/**
	 * The color of the text of the labels of the mouse, and of the labels of the
	 * rules drawn.
	 */
	public static final Color CURSOR_TEXT = Color.rgb(240, 240, 240);
	/**
	 * The color of the lines of the mouse and of the hint while the ruler is
	 * active, so the change of behaviour is seen.
	 */
	static final Color RULER_CURSOR = Color.rgb(110, 170, 215);
	/**
	 * The color of a measure of the ruler that goes up, and of the change of a
	 * vertical rule drawn that goes up.
	 */
	public static final Color RULER_UP = Color.rgb(70, 165, 155);
	/**
	 * The color of a measure of the ruler that goes down, and of the change of a
	 * vertical rule drawn that goes down.
	 */
	public static final Color RULER_DOWN = Color.rgb(215, 100, 95);
	/**
	 * The color of the drawings, and of the lines of the mouse and the hint while
	 * a drawing is placed: a muted light lavender, apart from the bars, the
	 * forecast and the ruler.
	 */
	public static final Color DRAWING = Color.rgb(200, 195, 230);
	/**
	 * The fill of the rectangles drawn: the color of the drawings, translucent,
	 * so the bars inside still show.
	 */
	public static final Color DRAWING_FILL = Color.rgb(200, 195, 230, 0.10);
	/**
	 * The background of the labels of the rules drawn: the background of the
	 * labels of the mouse, translucent, so the bars and lines under a label
	 * still show.
	 */
	public static final Color DRAWING_LABEL_BACKGROUND = Color.rgb(60, 60, 72, 0.45);
	/**
	 * The color of the selected drawing, and of its handles: brighter than the
	 * others, so the selection is seen at once.
	 */
	public static final Color DRAWING_SELECTED = Color.rgb(240, 236, 255);
	/**
	 * The colors of the indicators, muted, given in turn as they are installed.
	 */
	static final Color[] INDICATOR_COLORS = {
			Color.rgb(200, 170, 90), Color.rgb(90, 170, 170), Color.rgb(160, 130, 200), Color.rgb(200, 120, 150),
			Color.rgb(130, 180, 100), Color.rgb(110, 150, 210) };
	/**
	 * The color of a forecast, and of the lines of the mouse and the hint while
	 * the tool of the forecast is active.
	 */
	public static final Color FORECAST = Color.rgb(225, 150, 80);
	/**
	 * The color of the final curve drawn with a forecast, to compare.
	 */
	public static final Color FORECAST_FINAL = Color.rgb(175, 175, 175);
	/**
	 * The color of the shading of the context of a forecast, the bars the model
	 * sees.
	 */
	public static final Color FORECAST_CONTEXT = Color.rgb(110, 150, 210, 0.08);
	/**
	 * The color of the period whose bars trained a model.
	 */
	public static final Color PERIOD_TRAINING = Color.rgb(200, 110, 100);
	/**
	 * The color of the period that chose the version of a model.
	 */
	public static final Color PERIOD_VALIDATION = Color.rgb(200, 180, 90);
	/**
	 * The color of the period never seen by a model.
	 */
	public static final Color PERIOD_TEST = Color.rgb(100, 180, 120);
	/**
	 * The opacity of the shading of a period, light so the bars stay readable.
	 */
	public static final double PERIOD_OPACITY = 0.07;
	/**
	 * The opacity of the shading of the range of a forecast.
	 */
	public static final double RANGE_OPACITY = 0.14;
	/**
	 * The opacity of what a line draws without firm data under it, so it is seen
	 * fainter than the rest: the provisional values of an indicator, those that
	 * change as new bars come, and the joins across empty slots.
	 */
	public static final double FAINT_OPACITY = 0.4;
	/**
	 * The opacity of the lines of the band of an indicator, so the curve stays
	 * the focus.
	 */
	public static final double BAND_OPACITY = 0.55;
	/**
	 * The font of the labels of the axes and of the chart, small but readable.
	 */
	public static final Font FONT = Font.font(11);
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
	 * Returns the style of a container of controls: the toolbar, the menu, a
	 * dialog. The controls, and the lists they drop down, derive their colors
	 * from the looked-up colors set here, all shades of the background of the
	 * chart, so they keep its low contrast: the base of the controls, the
	 * background of the lists, the item under the mouse, the selected item, the
	 * focus ring, the marks, like the arrow, and the default button.
	 *
	 * @return The CSS style.
	 */
	public static String controlStyle() {
		StringBuilder style = new StringBuilder();
		appendColor(style, "-fx-background-color", TOOLBAR);
		appendColor(style, "-fx-base", CONTROL);
		appendColor(style, "-fx-control-inner-background", LIST);
		appendColor(style, "-fx-cell-hover-color", HOVER);
		appendColor(style, "-fx-accent", SELECTION);
		appendColor(style, "-fx-selection-bar", SELECTION);
		appendColor(style, "-fx-selection-bar-non-focused", SELECTION);
		appendColor(style, "-fx-focus-color", FOCUS);
		appendColor(style, "-fx-mark-color", MARK);
		appendColor(style, "-fx-default-button", DEFAULT_BUTTON);
		style.append("-fx-faint-focus-color: transparent; ");
		style.append("-fx-padding: 2 4 2 4;");
		return style.toString();
	}

	/**
	 * Appends a color property to a CSS style.
	 *
	 * @param style    The style.
	 * @param property The property.
	 * @param color    The color.
	 */
	private static void appendColor(StringBuilder style, String property, Color color) {
		style.append(property);
		style.append(": ");
		style.append(toCSS(color));
		style.append("; ");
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
