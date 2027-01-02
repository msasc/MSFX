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

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;

import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.position.Side;
import msfx.lib.trade.position.Trade;
import msfx.lib.trade.strategy.PracticeSession;

/**
 * How a session of a person who trades is going, a row of the toolbar of its view:
 * the trade open, with its result and how far the price is from its orders; the
 * trades ended, with their result added up; and both together. Each value keeps
 * its place, so the numbers do not jump while the bars play.
 *
 * @author Miquel Sas
 */
final class PracticeBar extends HBox {

	/**
	 * The color of a gain, a muted green.
	 */
	static final Color GAIN = Color.rgb(50, 120, 65);
	/**
	 * The color of a loss, a muted red.
	 */
	static final Color LOSS = Color.rgb(175, 70, 65);
	/**
	 * The color of the other texts.
	 */
	static final Color TEXT = Color.rgb(60, 60, 60);
	/**
	 * The space between the values.
	 */
	private static final double GAP = 14;
	/**
	 * The space between the name of a value and the value.
	 */
	private static final double NAME_GAP = 5;
	/**
	 * The width of the side, in pixels.
	 */
	private static final double SIDE_WIDTH = 36;
	/**
	 * The width of a number, in pixels.
	 */
	private static final double NUMBER_WIDTH = 34;
	/**
	 * The width of a percentage, in pixels.
	 */
	private static final double PERCENT_WIDTH = 60;

	/**
	 * The side of the trade open, or that it is out.
	 */
	private final Label side = createValue(SIDE_WIDTH);
	/**
	 * The bars of the trade open.
	 */
	private final Label bars = createValue(NUMBER_WIDTH);
	/**
	 * The result of the trade open.
	 */
	private final Label result = createValue(PERCENT_WIDTH);
	/**
	 * The distance to the stop loss.
	 */
	private final Label toStopLoss = createValue(PERCENT_WIDTH);
	/**
	 * The distance to the stop profit.
	 */
	private final Label toStopProfit = createValue(PERCENT_WIDTH);
	/**
	 * The trades ended.
	 */
	private final Label trades = createValue(NUMBER_WIDTH);
	/**
	 * The trades won.
	 */
	private final Label won = createValue(NUMBER_WIDTH);
	/**
	 * The result of the trades ended.
	 */
	private final Label ended = createValue(PERCENT_WIDTH);
	/**
	 * The result of the session.
	 */
	private final Label total = createValue(PERCENT_WIDTH);
	/**
	 * The bars played.
	 */
	private final Label played = createValue(NUMBER_WIDTH);
	/**
	 * The format of the results, always with their sign.
	 */
	private final DecimalFormat resultFormat;
	/**
	 * The format of the distances, without a sign.
	 */
	private final DecimalFormat distanceFormat;
	/**
	 * The format of the numbers of bars and trades.
	 */
	private final NumberFormat numberFormat;

	/**
	 * @param locale The locale of the numbers.
	 */
	PracticeBar(Locale locale) {
		super(GAP);
		resultFormat = createResultFormat(locale);
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(locale);
		distanceFormat = new DecimalFormat("0.00' %'", symbols);
		numberFormat = NumberFormat.getIntegerInstance(locale);
		setAlignment(Pos.CENTER_LEFT);
		Node barsField = createField(TradeTexts.Practice.BARS, bars);
		Node resultField = createField(TradeTexts.Practice.RESULT, result);
		Node lossField = createField(TradeTexts.Practice.TO_STOP_LOSS, toStopLoss);
		Node profitField = createField(TradeTexts.Practice.TO_STOP_PROFIT, toStopProfit);
		Node tradesField = createField(TradeTexts.Practice.TRADES, trades);
		Node wonField = createField(TradeTexts.Practice.WON, won);
		Node endedField = createField(TradeTexts.Practice.RESULT, ended);
		Node totalField = createField(TradeTexts.Practice.TOTAL, total);
		Node playedField = createField(TradeTexts.Practice.PLAYED, played);
		Separator afterOpen = new Separator(Orientation.VERTICAL);
		Separator afterEnded = new Separator(Orientation.VERTICAL);
		getChildren().addAll(side, barsField, resultField, lossField, profitField, afterOpen, tradesField, wonField,
				endedField, afterEnded, totalField, playedField);
	}

	/**
	 * @param locale The locale of the numbers.
	 * @return The format of a result in percentage, always with its sign.
	 */
	static DecimalFormat createResultFormat(Locale locale) {
		DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(locale);
		DecimalFormat format = new DecimalFormat("+0.00' %';-0.00' %'", symbols);
		return format;
	}

	/**
	 * @param width The width of its place, in pixels.
	 * @return A value, empty.
	 */
	private static Label createValue(double width) {
		Label value = new Label();
		value.setMinWidth(width);
		value.setTextFill(TEXT);
		return value;
	}

	/**
	 * @param name  The name of a value.
	 * @param value The value.
	 * @return Both, side by side.
	 */
	private static Node createField(Text name, Label value) {
		Session session = Session.getMaster();
		String nameText = session.getString(name);
		Label label = new Label(nameText);
		label.setTextFill(TEXT);
		HBox field = new HBox(NAME_GAP, label, value);
		return field;
	}

	/**
	 * Shows how the session is going.
	 *
	 * @param session The session.
	 */
	void showSession(PracticeSession session) {
		Trade open = session.getOpenTrade();
		if (open == null) {
			showSide(TradeTexts.Practice.OUT);
			bars.setText("");
			result.setText("");
		} else {
			Side openSide = open.side();
			Text name = switch (openSide) {
			case LONG:
				yield TradeTexts.Practice.LONG;
			case SHORT:
				yield TradeTexts.Practice.SHORT;
			};
			showSide(name);
			bars.setText(numberFormat.format(open.getBars()));
			showResult(result, open.percent());
		}
		trades.setText(numberFormat.format(session.getTrades().size()));
		won.setText(numberFormat.format(session.getWon()));
		showResult(ended, session.getEnded());
		showResult(total, session.getTotal());
		played.setText(numberFormat.format(session.getPlayed()));
	}

	/**
	 * Shows how far the price is from the two orders, of the position or of what is
	 * prepared.
	 *
	 * @param stopLoss   The distance to the stop loss, in percentage.
	 * @param stopProfit The distance to the stop profit, in percentage.
	 */
	void showDistances(double stopLoss, double stopProfit) {
		toStopLoss.setText(distanceFormat.format(stopLoss));
		toStopProfit.setText(distanceFormat.format(stopProfit));
	}

	/**
	 * Leaves the distances empty, without orders.
	 */
	void clearDistances() {
		toStopLoss.setText("");
		toStopProfit.setText("");
	}

	/**
	 * @param name The side, or that it is out.
	 */
	private void showSide(Text name) {
		Session session = Session.getMaster();
		String text = session.getString(name);
		side.setText(text);
	}

	/**
	 * Shows a result with its color.
	 *
	 * @param value   Where it is shown.
	 * @param percent The result, in percentage.
	 */
	private void showResult(Label value, double percent) {
		Color color = TEXT;
		if (percent > 0) {
			color = GAIN;
		} else if (percent < 0) {
			color = LOSS;
		}
		value.setText(resultFormat.format(percent));
		value.setTextFill(color);
	}
}
