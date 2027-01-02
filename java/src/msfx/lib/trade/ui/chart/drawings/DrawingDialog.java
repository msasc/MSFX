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
package msfx.lib.trade.ui.chart.drawings;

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
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.ui.chart.ChartStyle;
import msfx.lib.trade.ui.chart.Ticks;
import msfx.lib.trade.ui.chart.TimeTicks;
import msfx.lib.ui.Forms;

/**
 * The dialog of the properties of a drawing, opened with a double-click on it:
 * its bars, as the time of each, which a drag changes; its prices, none, one or
 * two by its kind (see {@link DrawingKind#getPriceCount()}), typed with the
 * decimals of the series, a decimal comma taken as the point; and whether it is
 * shown. OK checks that each price is a number greater than zero, and keeps
 * the dialog open with the message of a problem; Cancel or Escape gives up.
 * The first field is focused with its text selected (see {@link Forms}).
 *
 * @author Miquel Sas
 */
public final class DrawingDialog {
	private DrawingDialog() { }

	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(220, 120, 115);
	/**
	 * The width of the fields of the prices, in pixels.
	 */
	private static final double FIELD_WIDTH = 120;
	/**
	 * The width of the message of a problem, wrapped in it, in pixels.
	 */
	private static final double MESSAGE_WIDTH = 240;

	/**
	 * The fields of the dialog and the drawing they give once checked.
	 */
	private static final class Form {
		/**
		 * The drawing.
		 */
		private final Drawing drawing;
		/**
		 * The labels of the prices, in order.
		 */
		private final List<String> labels = new ArrayList<>();
		/**
		 * The fields of the prices, in order.
		 */
		private final List<TextField> prices = new ArrayList<>();
		/**
		 * The check box that shows the drawing.
		 */
		private final CheckBox shown = new CheckBox();
		/**
		 * The message of a problem.
		 */
		private final Label problem = new Label();
		/**
		 * The drawing changed, once checked, or null.
		 */
		private Drawing changed;

		/**
		 * @param drawing The drawing.
		 */
		Form(Drawing drawing) {
			this.drawing = drawing;
		}

		/**
		 * Checks the prices when OK is pressed and builds the drawing changed.
		 * With a problem, shows its message and consumes the event, so the
		 * dialog stays open.
		 *
		 * @param event The action of the OK button.
		 */
		void check(ActionEvent event) {
			Session session = Session.getMaster();
			double[] values = new double[2];
			for (int i = 0; i < prices.size(); i++) {
				String raw = prices.get(i).getText();
				// A decimal comma, as many languages write it, is taken as the point.
				String text = raw.trim().replace(',', '.');
				double value = Double.NaN;
				try {
					value = Double.parseDouble(text);
				} catch (NumberFormatException exc) {
					value = Double.NaN;
				}
				boolean valid = Double.isFinite(value) && value > 0;
				if (!valid) {
					String required = session.getString(TradeTexts.Chart.DRAWING_PRICE_POSITIVE);
					StringBuilder message = new StringBuilder();
					message.append(labels.get(i));
					message.append(": ");
					message.append(required);
					problem.setText(message.toString());
					problem.setVisible(true);
					problem.setManaged(true);
					Window window = problem.getScene().getWindow();
					window.sizeToScene();
					event.consume();
					return;
				}
				values[i] = value;
			}
			boolean isShown = shown.isSelected();
			changed = drawing.withPrices(values[0], values[1], isShown);
		}
	}

	/**
	 * Shows the properties of a drawing and waits until the dialog is closed.
	 *
	 * @param owner    The window that owns the dialog.
	 * @param drawing  The drawing.
	 * @param period   The period of the slots, in milliseconds.
	 * @param decimals The decimals of the prices.
	 * @return The drawing changed, a new one to take its place, or null if the
	 *         dialog was cancelled.
	 */
	public static Drawing edit(Window owner, Drawing drawing, long period, int decimals) {
		Session session = Session.getMaster();
		DrawingKind kind = drawing.getKind();
		Form form = new Form(drawing);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(8);
		grid.setPadding(new Insets(16));
		int row = 0;

		int bars = kind.getBarCount();
		String fromTime = TimeTicks.barTime(drawing.getFromSlot(), period);
		String toTime = TimeTicks.barTime(drawing.getToSlot(), period);
		if (bars == 1) {
			addRow(grid, row, TradeTexts.Chart.DRAWING_BAR, new Label(fromTime));
			row++;
		}
		if (bars == 2) {
			addRow(grid, row, TradeTexts.Chart.DRAWING_FIRST_BAR, new Label(fromTime));
			row++;
			addRow(grid, row, TradeTexts.Chart.DRAWING_SECOND_BAR, new Label(toTime));
			row++;
		}

		int priceCount = kind.getPriceCount();
		Text[] priceTexts = priceCount == 1 ? new Text[] { TradeTexts.Chart.DRAWING_PRICE }
				: new Text[] { TradeTexts.Chart.DRAWING_FIRST_PRICE, TradeTexts.Chart.DRAWING_SECOND_PRICE };
		double[] values = { drawing.getFromPrice(), drawing.getToPrice() };
		for (int i = 0; i < priceCount; i++) {
			TextField field = new TextField();
			field.setPrefWidth(FIELD_WIDTH);
			String text = Ticks.format(values[i], decimals);
			field.setText(text);
			String label = session.getString(priceTexts[i]);
			form.labels.add(label);
			form.prices.add(field);
			grid.addRow(row, new Label(label), field);
			row++;
		}

		String shownText = session.getString(TradeTexts.Chart.DRAWING_SHOWN);
		form.shown.setText(shownText);
		form.shown.setSelected(drawing.isShown());
		grid.add(form.shown, 1, row);
		row++;
		// The message takes room only when there is one, wrapped within its width.
		form.problem.setTextFill(PROBLEM);
		form.problem.setWrapText(true);
		form.problem.setPrefWidth(MESSAGE_WIDTH);
		form.problem.setMinHeight(Region.USE_PREF_SIZE);
		form.problem.setVisible(false);
		form.problem.setManaged(false);
		grid.add(form.problem, 0, row, 2, 1);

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
		if (form.prices.isEmpty()) {
			Forms.focusFirst(dialog, form.shown);
		} else {
			TextField first = form.prices.get(0);
			Forms.focusFirst(dialog, first);
		}

		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		return form.changed;
	}

	/**
	 * Adds a row of a label and a value to the grid.
	 *
	 * @param grid  The grid.
	 * @param row   The row.
	 * @param text  The text of the label.
	 * @param value The node of the value.
	 */
	private static void addRow(GridPane grid, int row, Text text, Label value) {
		Session session = Session.getMaster();
		String label = session.getString(text);
		grid.addRow(row, new Label(label), value);
	}
}
