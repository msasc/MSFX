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
package msfx.lib.trade.ui.chart.indicators;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.ui.chart.ChartStyle;
import msfx.lib.ui.Forms;

/**
 * The dialog that asks for the parameters of a kind of indicator before it is
 * installed, built from the columns of the parameters: one field per column,
 * with its label and its default value, a text field for a number and a check
 * box for a boolean, the first text field focused with its text selected (see
 * {@link Forms}). A double is written with a decimal point or comma. OK checks
 * the values, their type and the validation of the kind, and keeps the dialog
 * open with the message of a problem; Cancel or Escape gives up. Integers,
 * doubles and booleans only for now; other types come when an indicator needs
 * them. A first stage, until the forms built from metadata take its place.
 *
 * @author Miquel Sas
 */
public class ParameterDialog {
	private ParameterDialog() { }

	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The width of the fields, in pixels.
	 */
	private static final double FIELD_WIDTH = 100;

	/**
	 * The fields of the dialog and the values they give once checked.
	 */
	private static class Form {
		/**
		 * The kind of indicator.
		 */
		private final IndicatorKind kind;
		/**
		 * The columns of the parameters.
		 */
		private final ColumnList columns;
		/**
		 * The text fields, one per column in the order of the columns, null for a
		 * boolean column.
		 */
		private final List<TextField> fields = new ArrayList<>();
		/**
		 * The check boxes, one per column in the order of the columns, null for a
		 * column that is not boolean.
		 */
		private final List<CheckBox> checks = new ArrayList<>();
		/**
		 * The label of the message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * The values once checked, or null.
		 */
		private Record values;

		/**
		 * @param kind    The kind of indicator.
		 * @param columns The columns of the parameters.
		 */
		Form(IndicatorKind kind, ColumnList columns) {
			this.kind = kind;
			this.columns = columns;
		}

		/**
		 * Checks the values when OK is pressed: their type and the validation
		 * of the kind. With a problem, shows its message and consumes the event,
		 * so the dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			Session session = Session.getMaster();
			Value[] read = new Value[columns.size()];
			for (int i = 0; i < columns.size(); i++) {
				Column column = columns.get(i);
				CheckBox check = checks.get(i);
				if (check != null) {
					boolean selected = check.isSelected();
					read[i] = new Value(selected);
					continue;
				}
				Types type = column.getType();
				TextField field = fields.get(i);
				String raw = field.getText();
				String text = raw.trim();
				try {
					if (type == Types.INTEGER) {
						int number = Integer.parseInt(text);
						read[i] = new Value(number);
					} else {
						// A decimal comma, as many languages write it, is taken as the point.
						String decimal = text.replace(',', '.');
						double number = Double.parseDouble(decimal);
						read[i] = new Value(number);
					}
				} catch (NumberFormatException exc) {
					Text requiredText = type == Types.INTEGER ? TradeTexts.Chart.PARAMETER_INTEGER
							: TradeTexts.Chart.PARAMETER_NUMBER;
					String required = session.getString(requiredText);
					String labelText = column.getLabel();
					StringBuilder message = new StringBuilder();
					message.append(labelText);
					message.append(": ");
					message.append(required);
					showProblem(message.toString(), event);
					return;
				}
			}
			Record record = new Record(columns, read);
			Text found = kind.validate(record);
			if (found != null) {
				String message = session.getString(found);
				showProblem(message, event);
				return;
			}
			values = record;
		}

		/**
		 * Shows the message of a problem and keeps the dialog open.
		 *
		 * @param message The message.
		 * @param event   The action of the OK button, consumed.
		 */
		private void showProblem(String message, ActionEvent event) {
			problem.setText(message);
			problem.setVisible(true);
			event.consume();
		}
	}

	/**
	 * Asks for the parameters of a kind of indicator and waits until the dialog
	 * is closed.
	 *
	 * @param owner The window that owns the dialog.
	 * @param kind  The kind of indicator.
	 * @return The values of the parameters, checked, or null if the dialog was
	 *         cancelled.
	 * @throws UnsupportedOperationException If a parameter is not an integer, a
	 *                                       double or a boolean, not implemented
	 *                                       yet.
	 */
	public static Record ask(Window owner, IndicatorKind kind) {
		Session session = Session.getMaster();
		ColumnList columns = kind.getParameters();
		Form form = new Form(kind, columns);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		grid.setPadding(new Insets(16));
		for (int i = 0; i < columns.size(); i++) {
			Column column = columns.get(i);
			Types type = column.getType();
			String labelText = column.getLabel();
			Label label = new Label(labelText);
			Value defaultValue = column.getDefaultValue();
			if (type == Types.BOOLEAN) {
				CheckBox check = new CheckBox();
				boolean selected = defaultValue != null && defaultValue.getBoolean();
				check.setSelected(selected);
				form.fields.add(null);
				form.checks.add(check);
				grid.addRow(i, label, check);
				continue;
			}
			if (type != Types.INTEGER && type != Types.DOUBLE) {
				throw new UnsupportedOperationException("Not implemented yet");
			}
			TextField field = new TextField();
			field.setPrefWidth(FIELD_WIDTH);
			if (defaultValue != null && !defaultValue.isNull()) {
				String text = defaultValue.toString();
				field.setText(text);
			}
			form.fields.add(field);
			form.checks.add(null);
			grid.addRow(i, label, field);
		}
		form.problem.setTextFill(PROBLEM);
		form.problem.setVisible(false);
		grid.add(form.problem, 0, columns.size(), 2, 1);

		Text kindName = kind.getName();
		String title = session.getString(kindName);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(grid);
		String style = ChartStyle.controlStyle();
		pane.setStyle(style);
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		EventHandler<ActionEvent> check = event -> form.check(event);
		ok.addEventFilter(ActionEvent.ACTION, check);
		for (TextField field : form.fields) {
			if (field != null) {
				Forms.focusFirst(dialog, field);
				break;
			}
		}

		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		return form.values;
	}
}
