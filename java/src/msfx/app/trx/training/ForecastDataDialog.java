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
package msfx.app.trx.training;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.Optional;

import javafx.beans.value.ChangeListener;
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
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.util.StringConverter;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesFields;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.md.Record;
import msfx.lib.ui.Forms;
import msfx.lib.ui.chart.indicators.IndicatorKind;

/**
 * The dialog that prepares the generation of a dataset of the forecast
 * schemes: the series, an instrument of a server in a time frame (see
 * {@link SeriesFields}), and what the dataset holds (see
 * {@link DatasetContent}): the prices, for any average, or the trend spine with
 * its period, the field of the period disabled without it; with the name of the
 * dataset they give. OK checks the period, a whole number valid for the spine,
 * and that the dataset does not exist, since a dataset is never rewritten; a
 * problem keeps the dialog open with its message. First stage, until the forms
 * built from metadata.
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
	 * The content proposed.
	 */
	private static final DatasetContent DEFAULT_CONTENT = DatasetContent.PRICES;
	/**
	 * The period of the trend spine proposed, in bars.
	 */
	private static final int DEFAULT_PERIOD = 377;
	/**
	 * The width of the period field, in pixels.
	 */
	private static final double FIELD_WIDTH = 100;
	/**
	 * The width of the message of a problem, wrapped in it, in pixels.
	 */
	private static final double MESSAGE_WIDTH = 340;

	/**
	 * What the dialog prepares: the series and the content of the dataset.
	 *
	 * @param series  The series.
	 * @param content What the dataset holds.
	 * @param period  The period of its curve, validated, the one written before
	 *                or proposed without a curve.
	 */
	public record Choice(Series series, DatasetContent content, int period) {
	}

	/**
	 * The fields of the dialog and the dataset they give once checked.
	 */
	private static final class Form {
		/**
		 * The fields of the series.
		 */
		private final SeriesFields series;
		/**
		 * The combo box of the contents.
		 */
		private final ComboBox<DatasetContent> contents = new ComboBox<>();
		/**
		 * The field of the period.
		 */
		private final TextField period = new TextField();
		/**
		 * The name of the dataset the values give.
		 */
		private final Label name = new Label();
		/**
		 * The message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * The dataset, once checked, or null.
		 */
		private Choice choice;

		/**
		 * @param series The fields of the series.
		 */
		Form(SeriesFields series) {
			this.series = series;
		}

		/**
		 * @return The period written, or -1 if it is not a whole number; the one
		 *         proposed, whatever is written, if the content has no curve.
		 */
		private int readPeriod() {
			DatasetContent content = contents.getValue();
			if (!content.hasCurve()) {
				return DEFAULT_PERIOD;
			}
			String text = period.getText().trim();
			try {
				int value = Integer.parseInt(text);
				return value;
			} catch (NumberFormatException exc) {
				return -1;
			}
		}

		/**
		 * Shows the name of the dataset of the values written, or nothing if the
		 * period is not a whole number, enables the period if the content has a
		 * curve, and removes the problem told of the values before.
		 */
		void showName() {
			Series chosen = series.getSeries();
			DatasetContent content = contents.getValue();
			period.setDisable(!content.hasCurve());
			problem.setText("");
			int value = readPeriod();
			if (chosen == null || value < 0) {
				name.setText("");
				return;
			}
			String dataset = TaskGenerateForecastData.getDatasetName(chosen, content, value);
			name.setText(dataset);
		}

		/**
		 * Checks the values when OK is pressed. With a problem, shows its message
		 * and consumes the event, so the dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			Session session = Session.getMaster();
			Series chosen = series.getSeries();
			DatasetContent content = contents.getValue();
			int value = readPeriod();
			if (value < 0) {
				String label = session.getString(TRXTexts.Training.PERIOD);
				String required = session.getString(TRXTexts.Training.WHOLE_NUMBER);
				StringBuilder message = new StringBuilder();
				message.append(label);
				message.append(": ");
				message.append(required);
				showProblem(message.toString(), event);
				return;
			}
			Record values = TrainingCurves.getParameters(IndicatorKind.TREND_SPINE, value, 1);
			Text found = IndicatorKind.TREND_SPINE.validate(values);
			if (found != null) {
				String message = session.getString(found);
				showProblem(message, event);
				return;
			}
			File folder;
			try {
				folder = TaskGenerateForecastData.getDatasetFolder(chosen, content, value);
			} catch (FileNotFoundException exc) {
				showProblem(exc.getMessage(), event);
				return;
			}
			if (folder.exists()) {
				String exists = session.getString(TRXTexts.Training.DATASET_EXISTS);
				showProblem(exists, event);
				return;
			}
			choice = new Choice(chosen, content, value);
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
	 * Asks for the series and the content of the dataset and waits until the
	 * dialog is closed.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The dataset prepared last, shown again, or null for the
	 *                first series and the content proposed.
	 * @return The dataset, checked, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		Series start = (initial != null ? initial.series() : null);
		SeriesFields fields = new SeriesFields(series, start);
		Form form = new Form(fields);
		StringConverter<DatasetContent> names = new StringConverter<>() {
			@Override
			public String toString(DatasetContent content) {
				if (content == null) {
					return "";
				}
				String text = session.getString(content.getName());
				return text;
			}

			@Override
			public DatasetContent fromString(String text) {
				throw new UnsupportedOperationException("The combo box is not editable");
			}
		};
		DatasetContent content = (initial != null ? initial.content() : DEFAULT_CONTENT);
		int period = (initial != null ? initial.period() : DEFAULT_PERIOD);
		form.contents.setConverter(names);
		form.contents.getItems().setAll(DatasetContent.values());
		form.contents.setValue(content);
		form.period.setPrefWidth(FIELD_WIDTH);
		form.period.setText(String.valueOf(period));
		Runnable showName = () -> form.showName();
		fields.addChangeAction(showName);
		ChangeListener<DatasetContent> contentChanged = (observable, oldContent, newContent) -> form.showName();
		form.contents.valueProperty().addListener(contentChanged);
		ChangeListener<String> periodChanged = (observable, oldText, newText) -> form.showName();
		form.period.textProperty().addListener(periodChanged);
		form.name.setTextFill(MUTED);
		form.showName();
		form.problem.setTextFill(PROBLEM);
		form.problem.setWrapText(true);
		form.problem.setPrefWidth(MESSAGE_WIDTH);
		form.problem.setMinHeight(Region.USE_PREF_SIZE);
		form.problem.setVisible(false);

		String contentText = session.getString(TRXTexts.Training.CONTENT);
		String periodText = session.getString(TRXTexts.Training.PERIOD);
		String datasetText = session.getString(TRXTexts.Training.DATASET);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		grid.setPadding(new Insets(16));
		fields.addRows(grid, 0);
		grid.addRow(3, new Label(contentText), form.contents);
		grid.addRow(4, new Label(periodText), form.period);
		grid.addRow(5, new Label(datasetText), form.name);
		grid.add(form.problem, 0, 6, 2, 1);

		String title = session.getString(TRXTexts.Training.GENERATE_TITLE);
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
