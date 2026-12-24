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
package msfx.lib.ui.chart.forecast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import javafx.util.StringConverter;
import msfx.lib.app.LibTexts;
import msfx.lib.app.Session;
import msfx.lib.ui.Forms;
import msfx.lib.ui.chart.ChartStyle;

/**
 * The dialog that chooses the model of a forecast among those trained on the
 * series of the chart: a drop-down of the models, the newest first, and under
 * it what the chosen one is: its context and horizon, the dates of its
 * periods, and its measures on the test period, a dash for those it does not
 * have. A check box shades the periods on
 * the chart, on by default.
 *
 * @author Miquel Sas
 */
public final class ForecastDialog {
	private ForecastDialog() { }

	/**
	 * The width of the drop-down of the models, in pixels.
	 */
	private static final double COMBO_WIDTH = 360;

	/**
	 * What the dialog chooses.
	 *
	 * @param model        The model.
	 * @param shadePeriods Whether the periods of the training are shaded.
	 */
	public record Choice(ForecastModel model, boolean shadePeriods) {
	}

	/**
	 * Shows the dialog and waits until it is closed.
	 *
	 * @param owner  The window that owns the dialog.
	 * @param models The models, not empty, the newest first.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public static Choice ask(Window owner, List<ForecastModel> models) {
		Session session = Session.getMaster();
		ComboBox<ForecastModel> combo = new ComboBox<>();
		StringConverter<ForecastModel> names = new StringConverter<>() {
			@Override
			public String toString(ForecastModel model) {
				return model == null ? "" : model.name();
			}

			@Override
			public ForecastModel fromString(String text) {
				throw new UnsupportedOperationException("The drop-down is not editable");
			}
		};
		combo.setConverter(names);
		combo.setPrefWidth(COMBO_WIDTH);
		combo.getItems().setAll(models);

		Label shape = new Label();
		Label periods = new Label();
		Label skill = new Label();
		Label priceHeld = new Label();
		Label range = new Label();
		ChangeListener<ForecastModel> chosen = (observable, oldModel, newModel) -> {
			shape.setText(describeShape(newModel));
			periods.setText(describePeriods(newModel));
			ForecastModel.Measures test = newModel.test();
			String future = skill(test.future());
			String provisional = skill(test.provisional());
			skill.setText(describePair(future, provisional));
			priceHeld.setText(skill(test.priceHeld()));
			String coverage = share(test.coverage());
			String gain = skill(test.rangeGain());
			range.setText(describePair(coverage, gain));
		};
		combo.valueProperty().addListener(chosen);
		ForecastModel first = models.get(0);
		combo.setValue(first);

		String shadeText = session.getString(LibTexts.Chart.FORECAST_SHADE);
		CheckBox shade = new CheckBox(shadeText);
		shade.setSelected(true);

		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(10);
		grid.setPadding(new Insets(16));
		String modelText = session.getString(LibTexts.Chart.FORECAST_MODEL);
		grid.addRow(0, new Label(modelText), combo);
		String shapeText = session.getString(LibTexts.Chart.FORECAST_SHAPE);
		grid.addRow(1, new Label(shapeText), shape);
		grid.add(periods, 1, 2);
		String skillText = session.getString(LibTexts.Chart.FORECAST_SKILL);
		grid.addRow(3, new Label(skillText), skill);
		String priceHeldText = session.getString(LibTexts.Chart.FORECAST_PRICE_HELD);
		grid.addRow(4, new Label(priceHeldText), priceHeld);
		String rangeText = session.getString(LibTexts.Chart.FORECAST_RANGE);
		grid.addRow(5, new Label(rangeText), range);
		grid.add(shade, 1, 6);

		String title = session.getString(LibTexts.Chart.TOOL_FORECAST);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(grid);
		String style = ChartStyle.controlStyle();
		pane.setStyle(style);
		Forms.focusFirst(dialog, combo);
		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		ForecastModel model = combo.getValue();
		boolean shadePeriods = shade.isSelected();
		Choice choice = new Choice(model, shadePeriods);
		return choice;
	}

	/**
	 * @param model A model.
	 * @return Its context and horizon, in bars.
	 */
	private static String describeShape(ForecastModel model) {
		StringBuilder text = new StringBuilder();
		text.append(model.context());
		text.append(" / ");
		text.append(model.horizon());
		return text.toString();
	}

	/**
	 * @param model A model.
	 * @return Its periods, one per line, with the days of their first and last
	 *         bars.
	 */
	private static String describePeriods(ForecastModel model) {
		Session session = Session.getMaster();
		StringBuilder text = new StringBuilder();
		for (ForecastModel.Period range : model.periods()) {
			if (!text.isEmpty()) {
				text.append("\n");
			}
			String name = session.getString(range.period().getName());
			text.append(name);
			text.append(": ");
			text.append(day(range.firstTime()));
			text.append(" - ");
			text.append(day(range.lastTime()));
		}
		return text.toString();
	}

	/**
	 * @param first  A measure written.
	 * @param second Another one.
	 * @return Both, separated by a slash.
	 */
	private static String describePair(String first, String second) {
		StringBuilder text = new StringBuilder();
		text.append(first);
		text.append(" / ");
		text.append(second);
		return text.toString();
	}

	/**
	 * @param millis A time, UTC milliseconds.
	 * @return Its day, in UTC.
	 */
	private static String day(long millis) {
		Instant instant = Instant.ofEpochMilli(millis);
		LocalDate date = LocalDate.ofInstant(instant, ZoneOffset.UTC);
		String text = date.toString();
		return text;
	}

	/**
	 * @param value A share, or NaN if the model does not have it.
	 * @return The share as a percentage, or a dash.
	 */
	private static String share(double value) {
		if (Double.isNaN(value)) {
			return "-";
		}
		String text = String.format(Locale.ROOT, "%.0f%%", value * 100);
		return text;
	}

	/**
	 * @param value A skill, or NaN if the model does not have it.
	 * @return The skill with its sign and three decimals, or a dash.
	 */
	private static String skill(double value) {
		if (Double.isNaN(value)) {
			return "-";
		}
		String text = String.format(Locale.ROOT, "%+.3f", value);
		return text;
	}
}
