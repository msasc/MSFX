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
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.image.ImageParameters;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.strategy.MonkeyTrader;
import msfx.lib.trade.strategy.PracticeSession;
import msfx.lib.trade.ui.market.SeriesFields;
import msfx.lib.ui.Forms;

/**
 * The dialog that starts the monkey: the series (see {@link SeriesFields}), the
 * averages and the bars back of its images (see {@link ImageFields}), the
 * distances of its two orders, in units, its longest wait after a trade and the
 * seed of its random numbers. OK checks them, and a problem keeps the dialog open
 * with its message. First stage, until the forms built from metadata.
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
	 * The least factor of the longest wait, never to wait.
	 */
	private static final BigDecimal MINIMUM_WAIT = BigDecimal.ZERO;
	/**
	 * The most factor of the longest wait.
	 */
	private static final BigDecimal MAXIMUM_WAIT = BigDecimal.TEN;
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
	 * @param images     How the images are.
	 * @param stopLoss   The distance of the stop loss, in units.
	 * @param stopProfit The distance of the stop profit, in units.
	 * @param waitFactor The longest wait after a trade, in times the bars of the
	 *                   trade.
	 * @param seed       The seed of the random numbers.
	 */
	public record Choice(Series series, ImageParameters images, BigDecimal stopLoss, BigDecimal stopProfit,
			BigDecimal waitFactor, long seed) {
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
		 * The fields of the averages and the bars back.
		 */
		private final ImageFields images;
		/**
		 * The field of the distance of the stop loss.
		 */
		private final TextField stopLoss = new TextField();
		/**
		 * The field of the distance of the stop profit.
		 */
		private final TextField stopProfit = new TextField();
		/**
		 * The field of the longest wait.
		 */
		private final TextField waitFactor = new TextField();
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
		 * @param images The fields of the averages and the bars back.
		 */
		Form(SeriesFields series, ImageFields images) {
			this.series = series;
			this.images = images;
		}

		/**
		 * Reads a number with decimals.
		 *
		 * @param field   Its field.
		 * @param minimum The least it can be.
		 * @param maximum The most it can be.
		 * @return The number, or null if it is not one or it is out of its range.
		 */
		private static BigDecimal readDecimal(TextField field, BigDecimal minimum, BigDecimal maximum) {
			// A decimal comma, as many languages write it, is taken as the point.
			String text = field.getText().trim().replace(',', '.');
			BigDecimal value;
			try {
				value = new BigDecimal(text);
			} catch (NumberFormatException exc) {
				return null;
			}
			if (value.compareTo(minimum) < 0 || value.compareTo(maximum) > 0) {
				return null;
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
			String message = ImageFields.describe(label, required);
			showProblem(event, message);
		}

		/**
		 * Shows a problem, and keeps the dialog open.
		 *
		 * @param event   The action of the OK button.
		 * @param message What a field requires.
		 */
		private void showProblem(ActionEvent event, String message) {
			event.consume();
			problem.setText(message);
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
			String imagesProblem = images.findProblem();
			if (imagesProblem != null) {
				showProblem(event, imagesProblem);
				return;
			}
			BigDecimal lossValue = readDecimal(stopLoss, MINIMUM_STOP, MAXIMUM_STOP);
			if (lossValue == null) {
				showRequired(event, TradeTexts.Monkey.STOP_LOSS, TradeTexts.Monkey.STOP_RANGE);
				return;
			}
			BigDecimal profitValue = readDecimal(stopProfit, MINIMUM_STOP, MAXIMUM_STOP);
			if (profitValue == null) {
				showRequired(event, TradeTexts.Monkey.STOP_PROFIT, TradeTexts.Monkey.STOP_RANGE);
				return;
			}
			BigDecimal waitValue = readDecimal(waitFactor, MINIMUM_WAIT, MAXIMUM_WAIT);
			if (waitValue == null) {
				showRequired(event, TradeTexts.Monkey.WAIT_FACTOR, TradeTexts.Monkey.WAIT_RANGE);
				return;
			}
			int seedValue = ImageFields.readNumber(seed, 0, SEEDS - 1);
			if (seedValue < 0) {
				showRequired(event, TradeTexts.Monkey.SEED, TradeTexts.Monkey.SEED_RANGE);
				return;
			}
			ImageParameters parameters = images.read(ImageParameters.PROPOSED.interval());
			choice = new Choice(series.getSeries(), parameters, lossValue, profitValue, waitValue, seedValue);
		}
	}

	/**
	 * Shows the dialog and waits until it is closed. It opens with another seed each
	 * time, so each monkey is a new one; a seed written repeats it.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The choice whose values, but the seed, are shown when it opens,
	 *                or null for the first series and the values proposed.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		Series start = null;
		ImageParameters parameters = ImageParameters.PROPOSED;
		BigDecimal stopLoss = BigDecimal.valueOf(PracticeSession.STOP_LOSS);
		BigDecimal stopProfit = BigDecimal.valueOf(PracticeSession.STOP_PROFIT);
		BigDecimal waitFactor = BigDecimal.valueOf(MonkeyTrader.WAIT_FACTOR);
		if (initial != null) {
			start = initial.series();
			parameters = initial.images();
			stopLoss = initial.stopLoss();
			stopProfit = initial.stopProfit();
			waitFactor = initial.waitFactor();
		}
		int seed = new Random().nextInt(SEEDS);
		SeriesFields fields = new SeriesFields(series, start);
		ImageFields images = new ImageFields(parameters);
		Form form = new Form(fields, images);
		form.stopLoss.setText(stopLoss.toPlainString());
		form.stopLoss.setMaxWidth(FIELD_WIDTH);
		form.stopProfit.setText(stopProfit.toPlainString());
		form.stopProfit.setMaxWidth(FIELD_WIDTH);
		form.waitFactor.setText(waitFactor.toPlainString());
		form.waitFactor.setMaxWidth(FIELD_WIDTH);
		form.seed.setText(String.valueOf(seed));
		form.seed.setMaxWidth(FIELD_WIDTH);
		form.problem.setTextFill(PROBLEM);
		form.problem.setVisible(false);
		form.problem.setManaged(false);

		String lossText = session.getString(TradeTexts.Monkey.STOP_LOSS);
		String profitText = session.getString(TradeTexts.Monkey.STOP_PROFIT);
		String waitText = session.getString(TradeTexts.Monkey.WAIT_FACTOR);
		String seedText = session.getString(TradeTexts.Monkey.SEED);
		String unitText = session.getString(TradeTexts.Monkey.UNIT);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		fields.addRows(grid, 0);
		images.addRows(grid, 3);
		int row = 3 + ImageFields.ROWS;
		grid.addRow(row, new Label(lossText), form.stopLoss);
		grid.addRow(row + 1, new Label(profitText), form.stopProfit);
		grid.addRow(row + 2, new Label(waitText), form.waitFactor);
		grid.addRow(row + 3, new Label(seedText), form.seed);
		VBox content = new VBox(12, grid, new Label(unitText), form.problem);
		content.setPadding(new Insets(16));

		String title = session.getString(TradeTexts.Monkey.TITLE);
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
