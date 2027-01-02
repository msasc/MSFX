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
package msfx.lib.trade.ui.training;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.Optional;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.training.TaskGenerateForecastData;
import msfx.lib.trade.ui.market.SeriesFields;
import msfx.lib.ui.Forms;

/**
 * The dialog that prepares the generation of a dataset of the forecast: the
 * series, an instrument of a server in a time frame (see {@link SeriesFields}),
 * with the name of the dataset it gives. OK checks that the dataset does not
 * exist, since a dataset is never rewritten; a problem keeps the dialog open
 * with its message. First stage, until the forms built from metadata.
 *
 * @author Miquel Sas
 */
public final class ForecastDataDialog {
	private ForecastDataDialog() { }

	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The color of the name of the dataset, a muted grey.
	 */
	private static final Color MUTED = Color.rgb(120, 120, 120);
	/**
	 * The width of the message of a problem, wrapped in it, in pixels.
	 */
	private static final double MESSAGE_WIDTH = 340;

	/**
	 * The fields of the dialog and the series they give once checked.
	 */
	private static final class Form {
		/**
		 * The fields of the series.
		 */
		private final SeriesFields series;
		/**
		 * The name of the dataset the series gives.
		 */
		private final Label name = new Label();
		/**
		 * The message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * The series, once checked, or null.
		 */
		private Series choice;

		/**
		 * @param series The fields of the series.
		 */
		Form(SeriesFields series) {
			this.series = series;
		}

		/**
		 * Shows the name of the dataset of the series, and removes the problem told
		 * of the one before.
		 */
		void showName() {
			Series chosen = series.getSeries();
			problem.setText("");
			if (chosen == null) {
				name.setText("");
				return;
			}
			String dataset = chosen.getCode();
			name.setText(dataset);
		}

		/**
		 * Checks the series when OK is pressed. With a problem, shows its message
		 * and consumes the event, so the dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			Session session = Session.getMaster();
			Series chosen = series.getSeries();
			File folder;
			try {
				folder = TaskGenerateForecastData.getDatasetFolder(chosen);
			} catch (FileNotFoundException exc) {
				showProblem(exc.getMessage(), event);
				return;
			}
			if (folder.exists()) {
				String exists = session.getString(TradeTexts.Training.DATASET_EXISTS);
				showProblem(exists, event);
				return;
			}
			choice = chosen;
		}

		/**
		 * Shows the message of a problem, the dialog grown to show it whole, and
		 * keeps the dialog open.
		 *
		 * @param message The message.
		 * @param event   The action of the OK button, consumed.
		 */
		private void showProblem(String message, ActionEvent event) {
			problem.setText(message);
			problem.setVisible(true);
			Window window = problem.getScene().getWindow();
			window.sizeToScene();
			event.consume();
		}
	}

	/**
	 * Asks for the series of the dataset and waits until the dialog is closed.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The series chosen last, shown again, or null for the first
	 *                one.
	 * @return The series, whose dataset does not exist, or null if the dialog was
	 *         cancelled.
	 */
	public static Series ask(Window owner, List<Series> series, Series initial) {
		Session session = Session.getMaster();
		SeriesFields fields = new SeriesFields(series, initial);
		Form form = new Form(fields);
		Runnable showName = () -> form.showName();
		fields.addChangeAction(showName);
		form.name.setTextFill(MUTED);
		form.showName();
		form.problem.setTextFill(PROBLEM);
		form.problem.setWrapText(true);
		form.problem.setPrefWidth(MESSAGE_WIDTH);
		form.problem.setMinHeight(Region.USE_PREF_SIZE);
		form.problem.setVisible(false);

		String datasetText = session.getString(TradeTexts.Training.DATASET);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		grid.setPadding(new Insets(16));
		fields.addRows(grid, 0);
		grid.addRow(3, new Label(datasetText), form.name);
		grid.add(form.problem, 0, 4, 2, 1);

		String title = session.getString(TradeTexts.Training.GENERATE_TITLE);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(grid);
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
