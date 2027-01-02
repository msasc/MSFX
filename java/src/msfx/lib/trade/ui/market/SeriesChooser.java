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
package msfx.lib.trade.ui.market;

import java.util.List;
import java.util.Optional;

import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.ui.chart.TimeAxisMode;
import msfx.lib.ui.Forms;

/**
 * The dialog that chooses a series of quotes to chart: the fields of the series
 * ({@link SeriesFields}) and a check box that removes the empty slots of the
 * time axis, on by default. First stage, until there are utilities to select
 * from tables.
 *
 * @author Miquel Sas
 */
public final class SeriesChooser {

	/**
	 * Private constructor, only static methods.
	 */
	private SeriesChooser() {
	}

	/**
	 * What the dialog chooses: the series and the slots of the time axis.
	 *
	 * @param series The series.
	 * @param mode   The slots of the time axis, all or only those with a bar.
	 */
	public record Choice(Series series, TimeAxisMode mode) {
	}

	/**
	 * Shows the dialog to choose a series and waits until it is closed: the
	 * fields of the series (see {@link SeriesFields}) and a check box that
	 * removes the empty slots of the time axis.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The choice shown when the dialog opens, or null for the
	 *                first series without the empty slots.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public static Choice choose(Stage owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		Series start = (initial != null ? initial.series() : null);
		SeriesFields fields = new SeriesFields(series, start);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(10);
		grid.setPadding(new Insets(20));
		fields.addRows(grid, 0);
		String removeEmptyText = session.getString(TradeTexts.Chart.SERIES_REMOVE_EMPTY);
		CheckBox removeEmpty = new CheckBox(removeEmptyText);
		boolean barSlots = (initial == null || initial.mode() == TimeAxisMode.BAR_SLOTS);
		removeEmpty.setSelected(barSlots);
		grid.add(removeEmpty, 1, 3);

		String title = session.getString(TradeTexts.Chart.SERIES_TITLE);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(grid);
		ComboBox<String> first = fields.getFirst();
		Forms.focusFirst(dialog, first);
		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}
		Series chosen = fields.getSeries();
		if (chosen == null) {
			return null;
		}
		TimeAxisMode mode = removeEmpty.isSelected() ? TimeAxisMode.BAR_SLOTS : TimeAxisMode.ALL_SLOTS;
		Choice choice = new Choice(chosen, mode);
		return choice;
	}
}
