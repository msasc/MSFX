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
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesFields;
import msfx.lib.app.Session;
import msfx.lib.ui.Forms;

/**
 * The dialog that opens the player of the images: the series, any with quotes (see
 * {@link SeriesFields}), and the bars back of an image. OK checks them, and a
 * problem keeps the dialog open with its message. First stage, until the forms
 * built from metadata.
 *
 * @author Miquel Sas
 */
public final class PlayerDialog {
	private PlayerDialog() { }

	/**
	 * The bars back proposed.
	 */
	private static final int BARS = 610;
	/**
	 * The least bars back.
	 */
	private static final int MINIMUM = 50;
	/**
	 * The most bars back.
	 */
	private static final int MAXIMUM = 2000;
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
	 * @param series The series.
	 * @param bars   The bars back of an image.
	 */
	public record Choice(Series series, int bars) {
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
		 * The field of the bars back.
		 */
		private final TextField bars = new TextField();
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
		 * Reads the bars back.
		 *
		 * @return The number, or -1 if it is not one or it is out of its range.
		 */
		private int readBars() {
			String text = bars.getText().trim();
			int value;
			try {
				value = Integer.parseInt(text);
			} catch (NumberFormatException exc) {
				return -1;
			}
			if (value < MINIMUM || value > MAXIMUM) {
				return -1;
			}
			return value;
		}

		/**
		 * Shows what the bars back require.
		 */
		private void showRequired() {
			Session session = Session.getMaster();
			String labelText = session.getString(TRXTexts.Player.BARS);
			String requiredText = session.getString(TRXTexts.Player.BARS_RANGE);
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
		 * Checks the bars back when OK is pressed. With a problem, shows its message and
		 * consumes the event, so the dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			int barsValue = readBars();
			if (barsValue < 0) {
				showRequired();
				event.consume();
				return;
			}
			choice = new Choice(series.getSeries(), barsValue);
		}
	}

	/**
	 * Shows the dialog and waits until it is closed.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The choice shown when it opens, or null for the first series
	 *                and the bars proposed.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		Series start = initial != null ? initial.series() : null;
		SeriesFields fields = new SeriesFields(series, start);
		Form form = new Form(fields);
		int bars = initial != null ? initial.bars() : BARS;
		form.bars.setText(String.valueOf(bars));
		form.bars.setMaxWidth(FIELD_WIDTH);
		form.problem.setTextFill(PROBLEM);
		form.problem.setVisible(false);
		form.problem.setManaged(false);

		String barsText = session.getString(TRXTexts.Player.BARS);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		fields.addRows(grid, 0);
		grid.addRow(3, new Label(barsText), form.bars);
		VBox content = new VBox(12, grid, form.problem);
		content.setPadding(new Insets(16));

		String title = session.getString(TRXTexts.Player.TITLE);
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
