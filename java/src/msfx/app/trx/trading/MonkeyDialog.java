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

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesFields;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.ui.Forms;

/**
 * The dialog that starts the monkey: the series (see {@link SeriesFields}), the
 * distances of its two orders, in units, and the seed of its random numbers. OK
 * checks them, and a problem keeps the dialog open with its message. First stage,
 * until the forms built from metadata.
 *
 * @author Miquel Sas
 */
public final class MonkeyDialog {
	private MonkeyDialog() { }

	/**
	 * The least distance of an order, in units.
	 */
	private static final BigDecimal MINIMUM_STOP = new BigDecimal("0.1");
	/**
	 * The most distance of an order, in units.
	 */
	private static final BigDecimal MAXIMUM_STOP = BigDecimal.TEN;
	/**
	 * The seeds, from zero to this one, not included.
	 */
	private static final int SEEDS = 1000000;
	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The width of the fields, in pixels.
	 */
	private static final double FIELD_WIDTH = 120;

	/**
	 * What the dialog prepares.
	 *
	 * @param series     The series.
	 * @param stopLoss   The distance of the stop loss, in units.
	 * @param stopProfit The distance of the stop profit, in units.
	 * @param seed       The seed of the random numbers.
	 */
	public record Choice(Series series, BigDecimal stopLoss, BigDecimal stopProfit, long seed) {
	}

	/**
	 * The fields of the dialog and what they give once checked.
	 */
	private static final class Form {
		/**
		 * The fields of the series.
		 */
		private final SeriesFields series;
		/**
		 * The field of the distance of the stop loss.
		 */
		private final TextField stopLoss = new TextField();
		/**
		 * The field of the distance of the stop profit.
		 */
		private final TextField stopProfit = new TextField();
		/**
		 * The field of the seed.
		 */
		private final TextField seed = new TextField();
		/**
		 * The message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * What the dialog prepares, once checked, or null.
		 */
		private Choice choice;

		/**
		 * @param series The fields of the series.
		 */
		Form(SeriesFields series) {
			this.series = series;
		}

		/**
		 * Reads the distance of an order.
		 *
		 * @param field Its field.
		 * @return The number, or null if it is not one or it is out of its range.
		 */
		private static BigDecimal readStop(TextField field) {
			// A decimal comma, as many languages write it, is taken as the point.
			String text = field.getText().trim().replace(',', '.');
			BigDecimal value;
			try {
				value = new BigDecimal(text);
			} catch (NumberFormatException exc) {
				return null;
			}
			if (value.compareTo(MINIMUM_STOP) < 0 || value.compareTo(MAXIMUM_STOP) > 0) {
				return null;
			}
			return value;
		}

		/**
		 * Reads the seed.
		 *
		 * @return The number, or -1 if it is not one or it is out of its range.
		 */
		private int readSeed() {
			String text = seed.getText().trim();
			int value;
			try {
				value = Integer.parseInt(text);
			} catch (NumberFormatException exc) {
				return -1;
			}
			if (value < 0 || value >= SEEDS) {
				return -1;
			}
			return value;
		}

		/**
		 * Shows what a field requires, and keeps the dialog open.
		 *
		 * @param event    The action of the OK button.
		 * @param label    The label of the field.
		 * @param required What its value must be.
		 */
		private void showRequired(ActionEvent event, Text label, Text required) {
			event.consume();
			Session session = Session.getMaster();
			String labelText = session.getString(label);
			String requiredText = session.getString(required);
			StringBuilder message = new StringBuilder();
			message.append(labelText);
			message.append(": ");
			message.append(requiredText);
			problem.setText(message.toString());
			problem.setVisible(true);
			problem.setManaged(true);
			Window window = problem.getScene().getWindow();
			window.sizeToScene();
		}

		/**
		 * Checks the fields when OK is pressed.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			BigDecimal lossValue = readStop(stopLoss);
			if (lossValue == null) {
				showRequired(event, TRXTexts.Monkey.STOP_LOSS, TRXTexts.Monkey.STOP_RANGE);
				return;
			}
			BigDecimal profitValue = readStop(stopProfit);
			if (profitValue == null) {
				showRequired(event, TRXTexts.Monkey.STOP_PROFIT, TRXTexts.Monkey.STOP_RANGE);
				return;
			}
			int seedValue = readSeed();
			if (seedValue < 0) {
				showRequired(event, TRXTexts.Monkey.SEED, TRXTexts.Monkey.SEED_RANGE);
				return;
			}
			choice = new Choice(series.getSeries(), lossValue, profitValue, seedValue);
		}
	}

	/**
	 * Shows the dialog and waits until it is closed. It opens with another seed each
	 * time, so each monkey is a new one; a seed written repeats it.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The choice whose series and distances are shown when it opens,
	 *                or null for the first series and the usual distances.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		Series start = null;
		BigDecimal stopLoss = BigDecimal.valueOf(PracticeSession.STOP_LOSS);
		BigDecimal stopProfit = BigDecimal.valueOf(PracticeSession.STOP_PROFIT);
		if (initial != null) {
			start = initial.series();
			stopLoss = initial.stopLoss();
			stopProfit = initial.stopProfit();
		}
		int seed = new Random().nextInt(SEEDS);
		SeriesFields fields = new SeriesFields(series, start);
		Form form = new Form(fields);
		form.stopLoss.setText(stopLoss.toPlainString());
		form.stopLoss.setMaxWidth(FIELD_WIDTH);
		form.stopProfit.setText(stopProfit.toPlainString());
		form.stopProfit.setMaxWidth(FIELD_WIDTH);
		form.seed.setText(String.valueOf(seed));
		form.seed.setMaxWidth(FIELD_WIDTH);
		form.problem.setTextFill(PROBLEM);
		form.problem.setVisible(false);
		form.problem.setManaged(false);

		String lossText = session.getString(TRXTexts.Monkey.STOP_LOSS);
		String profitText = session.getString(TRXTexts.Monkey.STOP_PROFIT);
		String seedText = session.getString(TRXTexts.Monkey.SEED);
		String unitText = session.getString(TRXTexts.Monkey.UNIT);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		fields.addRows(grid, 0);
		grid.addRow(3, new Label(lossText), form.stopLoss);
		grid.addRow(4, new Label(profitText), form.stopProfit);
		grid.addRow(5, new Label(seedText), form.seed);
		VBox content = new VBox(12, grid, new Label(unitText), form.problem);
		content.setPadding(new Insets(16));

		String title = session.getString(TRXTexts.Monkey.TITLE);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(content);
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		EventHandler<ActionEvent> check = event -> form.check(event);
		ok.addEventFilter(ActionEvent.ACTION, check);
		ComboBox<String> first = fields.getFirst();
		Forms.focusFirst(dialog, first);

		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		return form.choice;
	}
}
