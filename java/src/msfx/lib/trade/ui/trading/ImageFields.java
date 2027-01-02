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

import java.math.BigDecimal;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.image.ImageParameters;
import msfx.lib.trade.indicator.averages.TrainingAverage;

/**
 * The fields of the two averages and the bars back of the images, shared by the
 * dialogs of the player, of a person who trades and of the monkey.
 *
 * @author Miquel Sas
 */
final class ImageFields {

	/**
	 * The rows they take in a grid.
	 */
	static final int ROWS = 3;
	/**
	 * The least period of an average.
	 */
	private static final int MINIMUM_PERIOD = 1;
	/**
	 * The least smoothing of an average, none.
	 */
	private static final int MINIMUM_SMOOTH = 1;
	/**
	 * The least bars back.
	 */
	private static final int MINIMUM_BARS = 50;
	/**
	 * The most bars back, and so the most of a period and a smoothing.
	 */
	private static final int MAXIMUM = 2000;
	/**
	 * The width of the fields, in pixels.
	 */
	private static final double FIELD_WIDTH = 70;
	/**
	 * The space between the fields of an average.
	 */
	private static final double GAP = 10;

	/**
	 * The field of the period of the average 1.
	 */
	private final TextField period1 = new TextField();
	/**
	 * The field of the smoothing of the average 1.
	 */
	private final TextField smooth1 = new TextField();
	/**
	 * The field of the period of the average 2.
	 */
	private final TextField period2 = new TextField();
	/**
	 * The field of the smoothing of the average 2.
	 */
	private final TextField smooth2 = new TextField();
	/**
	 * The field of the bars back.
	 */
	private final TextField bars = new TextField();

	/**
	 * @param initial The values shown at first.
	 */
	ImageFields(ImageParameters initial) {
		prepare(period1, initial.average1().period());
		prepare(smooth1, initial.average1().smoothing());
		prepare(period2, initial.average2().period());
		prepare(smooth2, initial.average2().smoothing());
		prepare(bars, initial.bars());
	}

	/**
	 * @param field The field.
	 * @param value Its value at first.
	 */
	private static void prepare(TextField field, int value) {
		field.setText(String.valueOf(value));
		field.setMinWidth(FIELD_WIDTH);
		field.setMaxWidth(FIELD_WIDTH);
	}

	/**
	 * Adds the fields to a grid, a row for each average and another for the bars
	 * back.
	 *
	 * @param grid     The grid, of two columns.
	 * @param firstRow The index of the first row.
	 */
	void addRows(GridPane grid, int firstRow) {
		Session session = Session.getMaster();
		String periodText1 = session.getString(TradeTexts.Player.PERIOD_1);
		String periodText2 = session.getString(TradeTexts.Player.PERIOD_2);
		String barsText = session.getString(TradeTexts.Player.BARS);
		grid.addRow(firstRow, new Label(periodText1), createPair(period1, smooth1));
		grid.addRow(firstRow + 1, new Label(periodText2), createPair(period2, smooth2));
		grid.addRow(firstRow + 2, new Label(barsText), bars);
	}

	/**
	 * @param period The field of a period.
	 * @param smooth The field of its smoothing.
	 * @return Both in a row, with the label of the second.
	 */
	private static HBox createPair(TextField period, TextField smooth) {
		Session session = Session.getMaster();
		String smoothText = session.getString(TradeTexts.Player.SMOOTH);
		HBox pair = new HBox(GAP, period, new Label(smoothText), smooth);
		pair.setAlignment(Pos.CENTER_LEFT);
		return pair;
	}

	/**
	 * Checks the values.
	 *
	 * @return What the first field with a problem requires, or null if there is
	 *         none.
	 */
	String findProblem() {
		if (readNumber(period1, MINIMUM_PERIOD, MAXIMUM) < 0) {
			return describe(TradeTexts.Player.PERIOD_1, TradeTexts.Player.PERIOD_RANGE);
		}
		if (readNumber(smooth1, MINIMUM_SMOOTH, MAXIMUM) < 0) {
			return describe(TradeTexts.Player.SMOOTH_1, TradeTexts.Player.SMOOTH_RANGE);
		}
		if (readNumber(period2, MINIMUM_PERIOD, MAXIMUM) < 0) {
			return describe(TradeTexts.Player.PERIOD_2, TradeTexts.Player.PERIOD_RANGE);
		}
		if (readNumber(smooth2, MINIMUM_SMOOTH, MAXIMUM) < 0) {
			return describe(TradeTexts.Player.SMOOTH_2, TradeTexts.Player.SMOOTH_RANGE);
		}
		if (readNumber(bars, MINIMUM_BARS, MAXIMUM) < 0) {
			return describe(TradeTexts.Player.BARS, TradeTexts.Player.BARS_RANGE);
		}
		ImageParameters read = read(BigDecimal.ONE);
		if (read.bars() < read.getLongest()) {
			return describe(TradeTexts.Player.BARS, TradeTexts.Player.BARS_LONGEST);
		}
		return null;
	}

	/**
	 * Reads the values, that must have no problem.
	 *
	 * @param interval The interval between the lines of the grid, in percentage,
	 *                 which is not in these fields.
	 * @return The parameters of the images.
	 */
	ImageParameters read(BigDecimal interval) {
		int periodValue1 = readNumber(period1, MINIMUM_PERIOD, MAXIMUM);
		int smoothValue1 = readNumber(smooth1, MINIMUM_SMOOTH, MAXIMUM);
		int periodValue2 = readNumber(period2, MINIMUM_PERIOD, MAXIMUM);
		int smoothValue2 = readNumber(smooth2, MINIMUM_SMOOTH, MAXIMUM);
		int barsValue = readNumber(bars, MINIMUM_BARS, MAXIMUM);
		TrainingAverage average1 = ImageParameters.createAverage(periodValue1, smoothValue1);
		TrainingAverage average2 = ImageParameters.createAverage(periodValue2, smoothValue2);
		ImageParameters parameters = new ImageParameters(barsValue, interval, average1, average2);
		return parameters;
	}

	/**
	 * Reads a whole number.
	 *
	 * @param field   Its field.
	 * @param minimum The least it can be, zero or more.
	 * @param maximum The most it can be.
	 * @return The number, or -1 if it is not one or it is out of its range.
	 */
	static int readNumber(TextField field, int minimum, int maximum) {
		String text = field.getText().trim();
		int value;
		try {
			value = Integer.parseInt(text);
		} catch (NumberFormatException exc) {
			return -1;
		}
		if (value < minimum || value > maximum) {
			return -1;
		}
		return value;
	}

	/**
	 * @param label    The label of a field.
	 * @param required What its value must be.
	 * @return The message of its problem.
	 */
	static String describe(Text label, Text required) {
		Session session = Session.getMaster();
		String labelText = session.getString(label);
		String requiredText = session.getString(required);
		StringBuilder message = new StringBuilder();
		message.append(labelText);
		message.append(": ");
		message.append(requiredText);
		return message.toString();
	}
}
