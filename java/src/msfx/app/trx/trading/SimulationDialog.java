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

import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.Node;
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
import javafx.util.StringConverter;
import msfx.app.trx.TRXTexts;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.ui.Forms;

/**
 * The dialog that prepares a simulation of the trading rules: the dataset, one
 * of prices, with the costs its instrument has in the table of the trading
 * parameters, shown and not changed here; the distances of the stop loss and of
 * the stop profit, in units; and the multiplier of the costs. An instrument
 * without costs says so, and OK is disabled. OK checks the numbers, and a
 * problem keeps the dialog open with its message. First stage, until the forms
 * built from metadata.
 *
 * @author Miquel Sas
 */
public final class SimulationDialog {
	private SimulationDialog() { }

	/**
	 * The distance of the stop loss proposed, in units.
	 */
	private static final BigDecimal STOP_LOSS = BigDecimal.valueOf(2);
	/**
	 * The distance of the stop profit proposed, in units.
	 */
	private static final BigDecimal STOP_PROFIT = BigDecimal.valueOf(4);
	/**
	 * The multiplier of the costs proposed.
	 */
	private static final BigDecimal MULTIPLIER = BigDecimal.ONE;
	/**
	 * The text of a cost not known.
	 */
	private static final String NO_VALUE = "—";
	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The color of the descriptions, a muted grey.
	 */
	private static final Color MUTED = Color.rgb(120, 120, 120);
	/**
	 * The width of the combo box of the datasets, in pixels.
	 */
	private static final double COMBO_WIDTH = 240;
	/**
	 * The width of the fields, in pixels.
	 */
	private static final double FIELD_WIDTH = 120;
	/**
	 * The width of the messages, wrapped beyond it, in pixels.
	 */
	private static final double MESSAGE_WIDTH = 380;

	/**
	 * What the dialog prepares.
	 *
	 * @param dataset    The dataset.
	 * @param parameters The costs of its instrument.
	 * @param stopLoss   The distance of the stop loss, in units.
	 * @param stopProfit The distance of the stop profit, in units.
	 * @param multiplier What the costs are multiplied by.
	 */
	public record Choice(PriceDataset dataset, TradingParameters parameters, BigDecimal stopLoss, BigDecimal stopProfit,
			BigDecimal multiplier) {
	}

	/**
	 * The fields of the dialog and the simulation they give once checked.
	 */
	private static final class Form {
		/**
		 * The parameters of every instrument that has them.
		 */
		private final List<TradingParameters> parameters;
		/**
		 * The button that accepts.
		 */
		private final Button ok;
		/**
		 * The combo box of the datasets.
		 */
		private final ComboBox<PriceDataset> datasets = new ComboBox<>();
		/**
		 * The description of the dataset chosen.
		 */
		private final Label description = new Label();
		/**
		 * The spread of its instrument.
		 */
		private final Label spread = new Label();
		/**
		 * The slippage of its instrument.
		 */
		private final Label slippage = new Label();
		/**
		 * The swap of a long position of its instrument.
		 */
		private final Label swapLong = new Label();
		/**
		 * The swap of a short position of its instrument.
		 */
		private final Label swapShort = new Label();
		/**
		 * The commission of each execution of its instrument.
		 */
		private final Label commission = new Label();
		/**
		 * The field of the distance of the stop loss.
		 */
		private final TextField stopLoss = new TextField();
		/**
		 * The field of the distance of the stop profit.
		 */
		private final TextField stopProfit = new TextField();
		/**
		 * The field of the multiplier of the costs.
		 */
		private final TextField multiplier = new TextField();
		/**
		 * The message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * The simulation, once checked, or null.
		 */
		private Choice choice;

		/**
		 * @param parameters The parameters of every instrument that has them.
		 * @param ok         The button that accepts.
		 */
		Form(List<TradingParameters> parameters, Button ok) {
			this.parameters = parameters;
			this.ok = ok;
		}

		/**
		 * @return The costs of the instrument of the dataset chosen, or null if it
		 *         has none.
		 */
		private TradingParameters findParameters() {
			PriceDataset dataset = datasets.getValue();
			TradingParameters found = TradingParameters.find(parameters, dataset.serverId(), dataset.instrumentId());
			return found;
		}

		/**
		 * Shows the dataset chosen: its description and the costs of its
		 * instrument, or that it has none.
		 */
		void showDataset() {
			PriceDataset dataset = datasets.getValue();
			description.setText(dataset.description());
			TradingParameters found = findParameters();
			ok.setDisable(found == null);
			if (found == null) {
				spread.setText(NO_VALUE);
				slippage.setText(NO_VALUE);
				swapLong.setText(NO_VALUE);
				swapShort.setText(NO_VALUE);
				commission.setText(NO_VALUE);
				Session session = Session.getMaster();
				String message = session.getString(TRXTexts.Trading.NO_PARAMETERS);
				showProblem(message);
				return;
			}
			spread.setText(format(found.spread()));
			slippage.setText(format(found.slippage()));
			swapLong.setText(format(found.swapLong()));
			swapShort.setText(format(found.swapShort()));
			commission.setText(format(found.commission()));
			showProblem("");
		}

		/**
		 * @param cost A cost, in points.
		 * @return Its text, without decimals that say nothing.
		 */
		private static String format(double cost) {
			BigDecimal value = BigDecimal.valueOf(cost).stripTrailingZeros();
			String text = value.toPlainString();
			return text;
		}

		/**
		 * Shows the message of a problem, the dialog fitted to it.
		 *
		 * @param message The message, empty for none.
		 */
		private void showProblem(String message) {
			problem.setText(message);
			boolean shown = !message.isEmpty();
			problem.setVisible(shown);
			problem.setManaged(shown);
			if (problem.getScene() == null) {
				return;
			}
			Window window = problem.getScene().getWindow();
			if (window != null && window.isShowing()) {
				window.sizeToScene();
			}
		}

		/**
		 * Reads a number.
		 *
		 * @param field   The field.
		 * @param minimum The least sign the number can have: one for a number above
		 *                zero, zero for zero or more.
		 * @return The number, or null if it is not one or its sign is not valid.
		 */
		private static BigDecimal read(TextField field, int minimum) {
			// A decimal comma, as many languages write it, is taken as the point.
			String text = field.getText().trim().replace(',', '.');
			BigDecimal value;
			try {
				value = new BigDecimal(text);
			} catch (NumberFormatException exc) {
				return null;
			}
			if (value.signum() < minimum) {
				return null;
			}
			return value;
		}

		/**
		 * Shows what a field requires.
		 *
		 * @param label    The label of the field.
		 * @param required What its value must be.
		 */
		private void showRequired(Text label, Text required) {
			Session session = Session.getMaster();
			String labelText = session.getString(label);
			String requiredText = session.getString(required);
			StringBuilder message = new StringBuilder();
			message.append(labelText);
			message.append(": ");
			message.append(requiredText);
			showProblem(message.toString());
		}

		/**
		 * Checks the numbers when OK is pressed. With a problem, shows its message
		 * and consumes the event, so the dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			BigDecimal stopLossValue = read(stopLoss, 1);
			if (stopLossValue == null) {
				showRequired(TRXTexts.Trading.STOP_LOSS, TRXTexts.Trading.POSITIVE);
				event.consume();
				return;
			}
			BigDecimal stopProfitValue = read(stopProfit, 1);
			if (stopProfitValue == null) {
				showRequired(TRXTexts.Trading.STOP_PROFIT, TRXTexts.Trading.POSITIVE);
				event.consume();
				return;
			}
			BigDecimal multiplierValue = read(multiplier, 0);
			if (multiplierValue == null) {
				showRequired(TRXTexts.Trading.MULTIPLIER, TRXTexts.Trading.NOT_NEGATIVE);
				event.consume();
				return;
			}
			TradingParameters found = findParameters();
			choice = new Choice(datasets.getValue(), found, stopLossValue, stopProfitValue, multiplierValue);
		}
	}

	/**
	 * Adds a row with a localized label.
	 *
	 * @param grid  The grid.
	 * @param row   The row.
	 * @param label The text of the label.
	 * @param value The value or the field.
	 */
	private static void addRow(GridPane grid, int row, Text label, Node value) {
		Session session = Session.getMaster();
		String text = session.getString(label);
		grid.addRow(row, new Label(text), value);
	}

	/**
	 * Shows the dialog to prepare a simulation and waits until it is closed.
	 *
	 * @param owner      The window that owns the dialog.
	 * @param datasets   The datasets of prices, not empty.
	 * @param parameters The parameters of every instrument that has them.
	 * @param initial    The simulation prepared last, shown again, or null for
	 *                   the first dataset whose instrument has costs, with the
	 *                   values proposed.
	 * @return The simulation, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<PriceDataset> datasets, List<TradingParameters> parameters,
			Choice initial) {
		Session session = Session.getMaster();
		Dialog<ButtonType> dialog = new Dialog<>();
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		Form form = new Form(parameters, ok);

		StringConverter<PriceDataset> names = PriceDataset.createConverter();
		form.datasets.setConverter(names);
		form.datasets.setPrefWidth(COMBO_WIDTH);
		form.datasets.getItems().setAll(datasets);
		form.description.setTextFill(MUTED);
		form.problem.setTextFill(PROBLEM);
		form.problem.setWrapText(true);
		form.problem.setMaxWidth(MESSAGE_WIDTH);
		BigDecimal stopLoss = initial != null ? initial.stopLoss() : STOP_LOSS;
		BigDecimal stopProfit = initial != null ? initial.stopProfit() : STOP_PROFIT;
		BigDecimal multiplier = initial != null ? initial.multiplier() : MULTIPLIER;
		form.stopLoss.setText(stopLoss.toPlainString());
		form.stopProfit.setText(stopProfit.toPlainString());
		form.multiplier.setText(multiplier.toPlainString());
		for (TextField field : List.of(form.stopLoss, form.stopProfit, form.multiplier)) {
			field.setPrefWidth(FIELD_WIDTH);
			field.setMaxWidth(FIELD_WIDTH);
		}
		ChangeListener<PriceDataset> changed = (observable, oldDataset, newDataset) -> form.showDataset();
		form.datasets.valueProperty().addListener(changed);
		PriceDataset first = findInitial(datasets, parameters, initial);
		form.datasets.setValue(first);

		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		addRow(grid, 0, TRXTexts.Training.DATASET, form.datasets);
		grid.add(form.description, 1, 1);
		addRow(grid, 2, TRXTexts.Trading.SPREAD, form.spread);
		addRow(grid, 3, TRXTexts.Trading.SLIPPAGE, form.slippage);
		addRow(grid, 4, TRXTexts.Trading.SWAP_LONG, form.swapLong);
		addRow(grid, 5, TRXTexts.Trading.SWAP_SHORT, form.swapShort);
		addRow(grid, 6, TRXTexts.Trading.COMMISSION, form.commission);
		addRow(grid, 7, TRXTexts.Trading.STOP_LOSS, form.stopLoss);
		addRow(grid, 8, TRXTexts.Trading.STOP_PROFIT, form.stopProfit);
		addRow(grid, 9, TRXTexts.Trading.MULTIPLIER, form.multiplier);
		String unitText = session.getString(TRXTexts.Trading.UNIT);
		Label unit = new Label(unitText);
		unit.setTextFill(MUTED);
		unit.setWrapText(true);
		unit.setMaxWidth(MESSAGE_WIDTH);
		VBox content = new VBox(12, grid, unit, form.problem);
		content.setPadding(new Insets(16));

		String title = session.getString(TRXTexts.Trading.SIMULATE_TITLE);
		dialog.initOwner(owner);
		dialog.setTitle(title);
		pane.setContent(content);
		EventHandler<ActionEvent> check = event -> form.check(event);
		ok.addEventFilter(ActionEvent.ACTION, check);
		Forms.focusFirst(dialog, form.datasets);

		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		return form.choice;
	}

	/**
	 * @param datasets   The datasets, not empty.
	 * @param parameters The parameters of every instrument that has them.
	 * @param initial    The simulation prepared last, or null.
	 * @return The dataset of the last simulation if it is still listed, otherwise
	 *         the first whose instrument has costs, otherwise the first.
	 */
	private static PriceDataset findInitial(List<PriceDataset> datasets, List<TradingParameters> parameters, Choice initial) {
		if (initial != null) {
			String last = initial.dataset().name();
			for (PriceDataset dataset : datasets) {
				if (dataset.name().equals(last)) {
					return dataset;
				}
			}
		}
		for (PriceDataset dataset : datasets) {
			TradingParameters found = TradingParameters.find(parameters, dataset.serverId(), dataset.instrumentId());
			if (found != null) {
				return dataset;
			}
		}
		PriceDataset first = datasets.get(0);
		return first;
	}
}
