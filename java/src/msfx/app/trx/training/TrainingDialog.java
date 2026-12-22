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

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.application.Platform;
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
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import javafx.util.StringConverter;
import msfx.app.trx.TRXTexts;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.ui.Forms;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * The dialog that prepares a training run: the dataset, chosen among those the
 * launcher lists, and the settings its scheme proposes, one field per setting
 * with its label, its description as a tip, and its value. A dataset that can
 * not be trained shows why, and OK does nothing. OK first checks the type of
 * each value, a whole number or a number, then asks the launcher to validate
 * the settings, in the background, with the buttons disabled: the problems
 * keep the dialog open; valid, the dialog closes with the settings and the
 * total work of the run. The texts of the settings are those the scheme gives,
 * in English. First stage, until the forms built from metadata.
 *
 * @author Miquel Sas
 */
public final class TrainingDialog {
	private TrainingDialog() { }

	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The color of the description of the dataset, a muted grey.
	 */
	private static final Color MUTED = Color.rgb(120, 120, 120);
	/**
	 * The width of the combo box of the datasets, in pixels.
	 */
	private static final double COMBO_WIDTH = 360;
	/**
	 * The width of the fields, in pixels.
	 */
	private static final double FIELD_WIDTH = 120;
	/**
	 * The width of the messages, wrapped beyond it, in pixels.
	 */
	private static final double MESSAGE_WIDTH = 460;
	/**
	 * The type of a setting that is a whole number.
	 */
	private static final String INTEGER = "integer";
	/**
	 * The name of the thread of the validation.
	 */
	private static final String VALIDATION_THREAD = "TRAINING-VALIDATION";

	/**
	 * A setting of a run, as the scheme proposes it.
	 *
	 * @param name        The name, the key of its value.
	 * @param type        The type, integer or number.
	 * @param label       The label of its field.
	 * @param description What it means.
	 * @param value       The value proposed.
	 */
	public record Setting(String name, String type, String label, String description, BigDecimal value) {
	}

	/**
	 * A dataset, as the launcher lists it.
	 *
	 * @param name        The name, its folder.
	 * @param kind        The kind, the folder of its kind.
	 * @param description What it holds, in a few words.
	 * @param scheme      The scheme that trains on it, or null.
	 * @param problem     Why nothing can be trained on it, or null.
	 * @param settings    The settings proposed, empty without a scheme.
	 */
	public record Dataset(String name, String kind, String description, String scheme, String problem,
			List<Setting> settings) {
	}

	/**
	 * What the dialog prepares: a run whose settings are valid.
	 *
	 * @param dataset  The dataset.
	 * @param settings The values of the settings by name.
	 * @param work     The total work of the run, from the validation.
	 */
	public record Choice(Dataset dataset, JSONObject settings, long work) {
	}

	/**
	 * Reads the datasets the launcher lists.
	 *
	 * @param listed The datasets, as the launcher describes them.
	 * @return The datasets.
	 */
	public static List<Dataset> readDatasets(JSONArray listed) {
		List<Dataset> datasets = new ArrayList<>();
		for (JSONEntry entry : listed) {
			JSONObject object = entry.getObject();
			List<Setting> settings = new ArrayList<>();
			JSONArray settingArray = object.get("settings").getArray();
			for (JSONEntry settingEntry : settingArray) {
				JSONObject setting = settingEntry.getObject();
				String name = setting.get("name").getString();
				String type = setting.get("type").getString();
				String label = setting.get("label").getString();
				String description = setting.get("description").getString();
				BigDecimal value = setting.get("value").getNumber();
				settings.add(new Setting(name, type, label, description, value));
			}
			String name = object.get("name").getString();
			String kind = object.get("kind").getString();
			String description = object.get("description").getString();
			String scheme = getNullableString(object, "scheme");
			String problem = getNullableString(object, "problem");
			datasets.add(new Dataset(name, kind, description, scheme, problem, settings));
		}
		return datasets;
	}

	/**
	 * @param object An object.
	 * @param key    The key of a string or a null.
	 * @return The string, or null.
	 */
	private static String getNullableString(JSONObject object, String key) {
		if (!object.contains(key)) {
			return null;
		}
		JSONEntry entry = object.get(key);
		if (!entry.isString()) {
			return null;
		}
		String string = entry.getString();
		return string;
	}

	/**
	 * The fields of the dialog, rebuilt when the dataset changes, and the
	 * outcome of the validation.
	 */
	private static final class Form {
		/**
		 * The launcher, to validate.
		 */
		private final PythonLauncher launcher;
		/**
		 * The dialog.
		 */
		private final Dialog<ButtonType> dialog;
		/**
		 * The combo box of the datasets.
		 */
		private final ComboBox<Dataset> datasets = new ComboBox<>();
		/**
		 * The description of the dataset chosen, or why it can not be trained.
		 */
		private final Label description = new Label();
		/**
		 * The grid of the fields of the settings.
		 */
		private final GridPane fields = new GridPane();
		/**
		 * The message of the problems, or of the validation running.
		 */
		private final Label problem = new Label();
		/**
		 * The text fields of the settings of the dataset chosen, in order.
		 */
		private final List<TextField> texts = new ArrayList<>();
		/**
		 * The values given at the opening, by dataset name, or null.
		 */
		private final Choice initial;
		/**
		 * The run prepared, once valid.
		 */
		private Choice choice;

		/**
		 * @param launcher The launcher.
		 * @param dialog   The dialog.
		 * @param initial  The run prepared last, whose values are shown again for
		 *                 its dataset, or null.
		 */
		Form(PythonLauncher launcher, Dialog<ButtonType> dialog, Choice initial) {
			this.launcher = launcher;
			this.dialog = dialog;
			this.initial = initial;
		}

		/**
		 * Shows the dataset chosen: its description and the fields of its
		 * settings, with the values prepared last for it or those proposed.
		 */
		void showDataset() {
			texts.clear();
			fields.getChildren().clear();
			problem.setText("");
			Dataset dataset = datasets.getValue();
			if (dataset == null) {
				return;
			}
			String problemText = dataset.problem();
			if (problemText != null) {
				description.setText(problemText);
				description.setTextFill(PROBLEM);
			} else {
				description.setText(dataset.description());
				description.setTextFill(MUTED);
			}
			List<Setting> settings = dataset.settings();
			for (int i = 0; i < settings.size(); i++) {
				Setting setting = settings.get(i);
				Label label = new Label(setting.label());
				TextField field = new TextField();
				field.setPrefWidth(FIELD_WIDTH);
				String value = getInitialValue(dataset, setting);
				field.setText(value);
				Tooltip tip = new Tooltip(setting.description());
				label.setTooltip(tip);
				field.setTooltip(tip);
				texts.add(field);
				fields.addRow(i, label, field);
			}
			Window window = dialog.getDialogPane().getScene().getWindow();
			if (window != null && window.isShowing()) {
				window.sizeToScene();
			}
		}

		/**
		 * @param dataset A dataset.
		 * @param setting A setting of it.
		 * @return The text of its value prepared last, if the last run was of the
		 *         dataset, otherwise the one proposed.
		 */
		private String getInitialValue(Dataset dataset, Setting setting) {
			BigDecimal value = setting.value();
			if (initial != null && initial.dataset().name().equals(dataset.name())) {
				JSONObject last = initial.settings();
				if (last.contains(setting.name())) {
					value = last.get(setting.name()).getNumber();
				}
			}
			String text = value.toPlainString();
			return text;
		}

		/**
		 * Checks the values when OK is pressed, and starts the validation. The
		 * event is always consumed: the dialog closes when the validation says
		 * the settings are valid.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			event.consume();
			Session session = Session.getMaster();
			Dataset dataset = datasets.getValue();
			if (dataset == null || dataset.scheme() == null) {
				return;
			}
			List<Setting> settings = dataset.settings();
			JSONObject values = new JSONObject();
			for (int i = 0; i < settings.size(); i++) {
				Setting setting = settings.get(i);
				TextField field = texts.get(i);
				String raw = field.getText();
				// A decimal comma, as many languages write it, is taken as the point.
				String text = raw.trim().replace(',', '.');
				boolean whole = INTEGER.equals(setting.type());
				BigDecimal value;
				try {
					value = new BigDecimal(text);
					if (whole) {
						long number = value.longValueExact();
						value = BigDecimal.valueOf(number);
					}
				} catch (NumberFormatException | ArithmeticException exc) {
					Text requiredText = whole ? TRXTexts.Training.WHOLE_NUMBER : TRXTexts.Training.NUMBER;
					String required = session.getString(requiredText);
					StringBuilder message = new StringBuilder();
					message.append(setting.label());
					message.append(": ");
					message.append(required);
					showProblem(message.toString());
					return;
				}
				values.put(setting.name(), value);
			}
			String validating = session.getString(TRXTexts.Training.VALIDATING);
			problem.setText(validating);
			problem.setTextFill(MUTED);
			setButtonsDisabled(true);
			Runnable validation = () -> validate(dataset, values);
			Thread thread = new Thread(validation, VALIDATION_THREAD);
			thread.setDaemon(true);
			thread.start();
		}

		/**
		 * Validates the settings with the launcher, in the thread of the
		 * validation, and shows the outcome in the JavaFX thread.
		 *
		 * @param dataset The dataset.
		 * @param values  The values of the settings by name.
		 */
		private void validate(Dataset dataset, JSONObject values) {
			JSONObject validation = null;
			IOException failure = null;
			try {
				validation = launcher.validate(dataset.kind(), dataset.name(), values);
			} catch (IOException exc) {
				failure = exc;
			}
			JSONObject answer = validation;
			IOException error = failure;
			Runnable show = () -> showValidation(dataset, values, answer, error);
			Platform.runLater(show);
		}

		/**
		 * Shows the outcome of the validation: closes the dialog with the run
		 * prepared if the settings are valid, otherwise shows the problems.
		 *
		 * @param dataset    The dataset.
		 * @param values     The values of the settings by name.
		 * @param validation The validation, or null if it failed.
		 * @param failure    The failure of the launcher, or null.
		 */
		private void showValidation(Dataset dataset, JSONObject values, JSONObject validation, IOException failure) {
			if (!dialog.isShowing()) {
				return;
			}
			setButtonsDisabled(false);
			if (failure != null) {
				showProblem(failure.getMessage());
				return;
			}
			JSONArray problems = validation.get("problems").getArray();
			if (problems.size() > 0) {
				StringBuilder message = new StringBuilder();
				for (JSONEntry entry : problems) {
					if (!message.isEmpty()) {
						message.append("\n");
					}
					message.append(entry.getString());
				}
				showProblem(message.toString());
				return;
			}
			long work = validation.get("work").getNumber().longValue();
			choice = new Choice(dataset, values, work);
			dialog.setResult(ButtonType.OK);
		}

		/**
		 * @param message The message of a problem, shown in its color.
		 */
		private void showProblem(String message) {
			problem.setText(message);
			problem.setTextFill(PROBLEM);
		}

		/**
		 * @param disabled True to disable the buttons and the choice of the
		 *                 dataset while the validation runs.
		 */
		private void setButtonsDisabled(boolean disabled) {
			DialogPane pane = dialog.getDialogPane();
			pane.lookupButton(ButtonType.OK).setDisable(disabled);
			datasets.setDisable(disabled);
		}
	}

	/**
	 * Shows the dialog to prepare a run and waits until it is closed.
	 *
	 * @param owner    The window that owns the dialog.
	 * @param launcher The launcher, to validate.
	 * @param datasets The datasets, not empty.
	 * @param initial  The run prepared last, whose dataset is chosen and whose
	 *                 values are shown again, or null for the first dataset
	 *                 that can be trained, with the values proposed.
	 * @return The run prepared, valid, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, PythonLauncher launcher, List<Dataset> datasets, Choice initial) {
		Session session = Session.getMaster();
		Dialog<ButtonType> dialog = new Dialog<>();
		Form form = new Form(launcher, dialog, initial);

		StringConverter<Dataset> names = new StringConverter<>() {
			@Override
			public String toString(Dataset dataset) {
				if (dataset == null) {
					return "";
				}
				StringBuilder text = new StringBuilder();
				text.append(dataset.name());
				text.append(" (");
				text.append(dataset.kind());
				text.append(")");
				return text.toString();
			}

			@Override
			public Dataset fromString(String text) {
				throw new UnsupportedOperationException("The combo box is not editable");
			}
		};
		form.datasets.setConverter(names);
		form.datasets.setPrefWidth(COMBO_WIDTH);
		form.datasets.getItems().setAll(datasets);
		form.description.setWrapText(true);
		form.description.setMaxWidth(MESSAGE_WIDTH);
		form.problem.setWrapText(true);
		form.problem.setMaxWidth(MESSAGE_WIDTH);
		form.fields.setHgap(10);
		form.fields.setVgap(8);
		ChangeListener<Dataset> changed = (observable, oldDataset, newDataset) -> form.showDataset();
		form.datasets.valueProperty().addListener(changed);
		Dataset first = findInitial(datasets, initial);
		form.datasets.setValue(first);

		String datasetLabel = session.getString(TRXTexts.Training.DATASET);
		GridPane top = new GridPane();
		top.setHgap(10);
		top.addRow(0, new Label(datasetLabel), form.datasets);
		VBox content = new VBox(12, top, form.description, form.fields, form.problem);
		content.setPadding(new Insets(16));

		String title = session.getString(TRXTexts.Training.TRAIN_TITLE);
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(content);
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		EventHandler<ActionEvent> check = event -> form.check(event);
		ok.addEventFilter(ActionEvent.ACTION, check);
		if (!form.texts.isEmpty()) {
			TextField firstField = form.texts.get(0);
			Forms.focusFirst(dialog, firstField);
		} else {
			Forms.focusFirst(dialog, form.datasets);
		}

		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		return form.choice;
	}

	/**
	 * @param datasets The datasets, not empty.
	 * @param initial  The run prepared last, or null.
	 * @return The dataset of the last run if it is still listed, otherwise the
	 *         first that can be trained, otherwise the first.
	 */
	private static Dataset findInitial(List<Dataset> datasets, Choice initial) {
		if (initial != null) {
			for (Dataset dataset : datasets) {
				if (dataset.name().equals(initial.dataset().name()) && dataset.kind().equals(initial.dataset().kind())) {
					return dataset;
				}
			}
		}
		for (Dataset dataset : datasets) {
			if (dataset.scheme() != null) {
				return dataset;
			}
		}
		Dataset first = datasets.get(0);
		return first;
	}
}
