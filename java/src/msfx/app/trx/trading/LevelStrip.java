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
package msfx.app.trx.trading;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javafx.geometry.Bounds;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import msfx.app.trx.trading.image.Level;
import msfx.lib.trade.ui.chart.ChartStyle;

/**
 * The strip at the right of the image of the player, like the price axis of a
 * chart: the change of each level from the last close, in percentage, at its
 * height. Out of the image, only for the person: the agent does not see it.
 * <p>
 * Its width is fixed, so the image does not change of size while it plays. When
 * the levels are too close, those that come first keep their number.
 *
 * @author Miquel Sas
 */
class LevelStrip extends Pane {

	/**
	 * The widest label that always fits.
	 */
	private static final String WIDEST = "+00.00 %";
	/**
	 * The decimals of the percentages.
	 */
	private static final int DECIMALS = 2;

	/**
	 * The style of the strip, the background of the charts.
	 */
	private static final String STYLE = "-fx-background-color: rgb(24, 24, 28);";
	/**
	 * The color of the numbers and the ticks, that of the axes of the charts.
	 */
	private static final Color TEXT = Color.rgb(180, 180, 180);
	/**
	 * The color of the line that separates the strip from the image.
	 */
	private static final Color BORDER = Color.rgb(70, 70, 70);
	/**
	 * The length of the ticks, in pixels.
	 */
	private static final double TICK = 4;
	/**
	 * The space at the sides of the numbers, in pixels.
	 */
	private static final double PADDING = 4;

	/**
	 * The canvas, of the size of the strip and not laid out by it.
	 */
	private final Canvas canvas = new Canvas();
	/**
	 * The format of the percentages.
	 */
	private final NumberFormat format;
	/**
	 * The height of a label.
	 */
	private final double labelHeight;

	/**
	 * @param locale The locale of the numbers.
	 */
	LevelStrip(Locale locale) {
		format = NumberFormat.getNumberInstance(locale);
		format.setMinimumFractionDigits(DECIMALS);
		format.setMaximumFractionDigits(DECIMALS);
		Text measure = new Text(WIDEST);
		measure.setFont(ChartStyle.FONT);
		Bounds bounds = measure.getLayoutBounds();
		labelHeight = bounds.getHeight();
		double width = Math.ceil(TICK + 2 * PADDING + bounds.getWidth());
		setMinSize(width, 0);
		setPrefWidth(width);
		setMaxWidth(width);
		setStyle(STYLE);
		canvas.setManaged(false);
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		getChildren().add(canvas);
	}

	/**
	 * Draws the number of each level, with a short tick.
	 *
	 * @param levels The levels, the most important first.
	 * @param screen The pixels of the screen, those of the rows, in a unit of
	 *               JavaFX.
	 */
	void draw(List<Level> levels, double screen) {
		double width = getWidth();
		double height = getHeight();
		GraphicsContext gc = canvas.getGraphicsContext2D();
		gc.clearRect(0, 0, width, height);
		gc.setLineWidth(1);
		gc.setStroke(BORDER);
		gc.strokeLine(0.5, 0, 0.5, height);
		gc.setStroke(TEXT);
		gc.setFill(TEXT);
		gc.setFont(ChartStyle.FONT);
		gc.setTextAlign(TextAlignment.LEFT);
		gc.setTextBaseline(VPos.CENTER);
		List<Double> written = new ArrayList<>();
		for (Level level : levels) {
			double y = (level.row() + 0.5) / screen;
			boolean fits = y >= labelHeight / 2 && y <= height - labelHeight / 2;
			for (double other : written) {
				fits &= Math.abs(other - y) >= labelHeight;
			}
			if (!fits) {
				continue;
			}
			written.add(y);
			String label = createLabel(level);
			gc.strokeLine(0, y, TICK, y);
			gc.fillText(label, TICK + PADDING, y);
		}
	}

	/**
	 * @param level A level.
	 * @return Its change in percentage, with its sign.
	 */
	private String createLabel(Level level) {
		double change = level.change();
		String number = format.format(change * 100);
		StringBuilder label = new StringBuilder();
		label.append(change > 0 ? "+" : "");
		label.append(number);
		label.append(" %");
		return label.toString();
	}
}
