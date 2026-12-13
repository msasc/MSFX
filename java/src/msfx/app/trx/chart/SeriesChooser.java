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
package msfx.app.trx.chart;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import javafx.util.StringConverter;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.ui.Forms;
import msfx.lib.ui.chart.TimeAxisMode;

/**
 * Chooses a series of quotes to chart: reads the series that have quotes, an
 * instrument of a server in a time frame, and shows a dialog with a combo box
 * for the server, one for its instruments and one for the time frames of the
 * instrument, each showing the code and the description, and a check box that
 * removes the empty slots of the time axis, on by default. First stage, until
 * there are utilities to select from tables.
 *
 * @author Miquel Sas
 */
public class SeriesChooser {

	/**
	 * The alias of the tables in the selects.
	 */
	private static final String ALIAS = "T";
	/**
	 * The width of the combo boxes, in pixels.
	 */
	private static final double COMBO_WIDTH = 320;

	/**
	 * A converter that shows a code with its description, for the combo boxes.
	 */
	private static class CodeConverter extends StringConverter<String> {
		/**
		 * The descriptions by code.
		 */
		private final Map<String, String> descriptions = new HashMap<>();

		/**
		 * Creates the converter, with no descriptions.
		 */
		CodeConverter() {
		}

		/**
		 * @param code        A code.
		 * @param description Its description.
		 */
		void put(String code, String description) {
			descriptions.put(code, description);
		}

		/**
		 * @param code The code.
		 * @return The code followed by its description.
		 */
		@Override
		public String toString(String code) {
			if (code == null) {
				return "";
			}
			StringBuilder text = new StringBuilder();
			text.append(code);
			String description = descriptions.get(code);
			if (description != null && !description.isEmpty()) {
				text.append(" - ");
				text.append(description);
			}
			return text.toString();
		}

		/**
		 * Not used: the combo boxes are not editable.
		 *
		 * @param text The text.
		 * @return Never.
		 */
		@Override
		public String fromString(String text) {
			throw new UnsupportedOperationException("The combo boxes are not editable");
		}
	}

	/**
	 * The engine of the application database.
	 */
	private final DBEngine db;

	/**
	 * @param db The engine of the application database.
	 */
	public SeriesChooser(DBEngine db) {
		this.db = db;
	}

	/**
	 * Reads the series that have quotes, ordered by server, instrument and the
	 * length of the time frame, with the descriptions of the server, the
	 * instrument and the time frame.
	 *
	 * @return The series, empty if there are no quotes.
	 * @throws SQLException If the tables can not be read.
	 */
	public List<Series> readSeries() throws SQLException {
		Map<String, String> servers = new HashMap<>();
		List<Record> serverRecords = read(CatalogProviderTRX.SERVERS, false, CatalogProviderTRX.SERVER_ID,
				CatalogProviderTRX.SERVERS_DESCRIPTION);
		for (Record record : serverRecords) {
			String id = getString(record, 0);
			String description = getString(record, 1);
			servers.put(id, description);
		}

		Map<String, String> instruments = new HashMap<>();
		List<Record> instrumentRecords = read(CatalogProviderTRX.INSTRUMENTS, false, CatalogProviderTRX.SERVER_ID,
				CatalogProviderTRX.INSTRUMENT_ID, CatalogProviderTRX.INSTRUMENTS_DESCRIPTION);
		for (Record record : instrumentRecords) {
			String serverId = getString(record, 0);
			String instrumentId = getString(record, 1);
			String description = getString(record, 2);
			String key = instrumentKey(serverId, instrumentId);
			instruments.put(key, description);
		}

		Map<String, String> timeFrames = new HashMap<>();
		Map<String, Integer> ranks = new HashMap<>();
		List<Record> timeFrameRecords = read(CatalogProviderTRX.TIME_FRAMES, false, CatalogProviderTRX.TIME_FRAME_ID,
				CatalogProviderTRX.TIME_FRAMES_UNIT, CatalogProviderTRX.TIME_FRAMES_SIZE,
				CatalogProviderTRX.TIME_FRAMES_DESCRIPTION);
		for (Record record : timeFrameRecords) {
			String id = getString(record, 0);
			String unit = getString(record, 1);
			Value sizeValue = record.getValue(2);
			int size = sizeValue.getInteger();
			String description = getString(record, 3);
			int rank = rank(unit, size);
			timeFrames.put(id, description);
			ranks.put(id, rank);
		}

		List<Series> series = new ArrayList<>();
		List<Record> quoteRecords = read(CatalogProviderTRX.QUOTES, true, CatalogProviderTRX.SERVER_ID,
				CatalogProviderTRX.INSTRUMENT_ID, CatalogProviderTRX.TIME_FRAME_ID);
		for (Record record : quoteRecords) {
			String serverId = getString(record, 0);
			String instrumentId = getString(record, 1);
			String timeFrameId = getString(record, 2);
			String key = instrumentKey(serverId, instrumentId);
			String serverDescription = servers.getOrDefault(serverId, "");
			String instrumentDescription = instruments.getOrDefault(key, "");
			String timeFrameDescription = timeFrames.getOrDefault(timeFrameId, "");
			Series one = new Series(serverId, serverDescription, instrumentId, instrumentDescription, timeFrameId,
					timeFrameDescription);
			series.add(one);
		}

		Comparator<Series> byServer = Comparator.comparing(Series::serverId);
		Comparator<Series> byInstrument = byServer.thenComparing(Series::instrumentId);
		Comparator<Series> byTimeFrame = byInstrument.thenComparing(one -> ranks.getOrDefault(one.timeFrameId(), 0));
		series.sort(byTimeFrame);
		return series;
	}

	/**
	 * Reads some columns of a table of the data schema.
	 *
	 * @param tableName   The name of the table.
	 * @param grouped     True to read the distinct rows of the columns, grouped
	 *                    by all of them.
	 * @param columnNames The names of the columns.
	 * @return The records.
	 * @throws SQLException If the table can not be read.
	 */
	private List<Record> read(String tableName, boolean grouped, String... columnNames) throws SQLException {
		Table table = db.getCatalog().getTable(CatalogProviderTRX.SCHEMA_DAT, tableName);
		ColumnList columns = table.columns();
		QSelect select = new QSelect(db);
		select.from(table, ALIAS);
		for (String name : columnNames) {
			Column column = columns.get(name);
			StringBuilder expr = new StringBuilder();
			expr.append(ALIAS);
			expr.append(".");
			expr.append(name);
			select.addColumn(expr.toString(), name, column);
		}
		if (grouped) {
			select.groupBy();
		}
		List<Record> records = select.readList();
		return records;
	}

	/**
	 * @param record A record.
	 * @param index  The index of a string value.
	 * @return The string.
	 */
	private static String getString(Record record, int index) {
		Value value = record.getValue(index);
		String string = value.getString();
		return string;
	}

	/**
	 * @param serverId     The code of a server.
	 * @param instrumentId The code of an instrument of the server.
	 * @return The key of the instrument in the map of descriptions.
	 */
	private static String instrumentKey(String serverId, String instrumentId) {
		StringBuilder key = new StringBuilder();
		key.append(serverId);
		key.append("/");
		key.append(instrumentId);
		return key.toString();
	}

	/**
	 * Returns the rank of a time frame by its length, to order the time frames
	 * from the shortest to the longest.
	 *
	 * @param unit The unit.
	 * @param size The number of units.
	 * @return The rank.
	 */
	private static int rank(String unit, int size) {
		int unitRank = switch (unit) {
			case CatalogProviderTRX.UNIT_MINUTE:
				yield 0;
			case CatalogProviderTRX.UNIT_HOUR:
				yield 1;
			case CatalogProviderTRX.UNIT_DAY:
				yield 2;
			case CatalogProviderTRX.UNIT_WEEK:
				yield 3;
			default:
				yield 4;
		};
		int rank = unitRank * 100000 + size;
		return rank;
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
	 * Shows the dialog to choose a series and waits until it is closed. Changing
	 * the server lists its instruments and changing the instrument its time
	 * frames, keeping the instrument and the time frame chosen when they are
	 * still available. A check box removes the empty slots of the time axis.
	 *
	 * @param owner   The window that owns the dialog.
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The choice shown when the dialog opens, or null for the
	 *                first series without the empty slots.
	 * @return The choice, or null if the dialog was cancelled.
	 */
	public Choice choose(Stage owner, List<Series> series, Choice initial) {
		Session session = Session.getMaster();
		CodeConverter serverTexts = new CodeConverter();
		CodeConverter instrumentTexts = new CodeConverter();
		CodeConverter timeFrameTexts = new CodeConverter();
		Set<String> serverIds = new LinkedHashSet<>();
		for (Series one : series) {
			serverIds.add(one.serverId());
			serverTexts.put(one.serverId(), one.serverDescription());
			timeFrameTexts.put(one.timeFrameId(), one.timeFrameDescription());
		}

		ComboBox<String> servers = createCombo(serverTexts);
		ComboBox<String> instruments = createCombo(instrumentTexts);
		ComboBox<String> timeFrames = createCombo(timeFrameTexts);

		// The lists are filled explicitly and not only from the change events: a
		// combo box set to the value it already has sends no event.
		Runnable fillTimeFrames = () -> {
			String keep = timeFrames.getValue();
			String serverId = servers.getValue();
			String instrumentId = instruments.getValue();
			List<String> ids = new ArrayList<>();
			for (Series one : series) {
				boolean ofServer = one.serverId().equals(serverId);
				boolean ofInstrument = ofServer && one.instrumentId().equals(instrumentId);
				if (ofInstrument) {
					ids.add(one.timeFrameId());
				}
			}
			timeFrames.getItems().setAll(ids);
			select(timeFrames, keep);
		};
		Runnable fillInstruments = () -> {
			String keep = instruments.getValue();
			String serverId = servers.getValue();
			List<String> ids = new ArrayList<>();
			for (Series one : series) {
				boolean ofServer = one.serverId().equals(serverId);
				if (ofServer && !ids.contains(one.instrumentId())) {
					ids.add(one.instrumentId());
					instrumentTexts.put(one.instrumentId(), one.instrumentDescription());
				}
			}
			instruments.getItems().setAll(ids);
			select(instruments, keep);
			fillTimeFrames.run();
		};
		ChangeListener<String> serverChanged = (observable, oldId, newId) -> fillInstruments.run();
		servers.valueProperty().addListener(serverChanged);
		ChangeListener<String> instrumentChanged = (observable, oldId, newId) -> fillTimeFrames.run();
		instruments.valueProperty().addListener(instrumentChanged);

		// The instrument and the time frame are set first, so that filling the
		// lists of the server keeps them.
		Series start = (initial != null ? initial.series() : null);
		if (start == null || !series.contains(start)) {
			start = series.get(0);
		}
		servers.getItems().setAll(serverIds);
		instruments.setValue(start.instrumentId());
		timeFrames.setValue(start.timeFrameId());
		servers.setValue(start.serverId());

		String serverLabel = session.getString(TRXTexts.Chart.SERIES_SERVER);
		String instrumentLabel = session.getString(TRXTexts.Chart.SERIES_INSTRUMENT);
		String timeFrameLabel = session.getString(TRXTexts.Chart.SERIES_TIME_FRAME);
		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(10);
		grid.setPadding(new Insets(20));
		grid.addRow(0, new Label(serverLabel), servers);
		grid.addRow(1, new Label(instrumentLabel), instruments);
		grid.addRow(2, new Label(timeFrameLabel), timeFrames);
		String removeEmptyText = session.getString(TRXTexts.Chart.SERIES_REMOVE_EMPTY);
		CheckBox removeEmpty = new CheckBox(removeEmptyText);
		boolean barSlots = (initial == null || initial.mode() == TimeAxisMode.BAR_SLOTS);
		removeEmpty.setSelected(barSlots);
		grid.add(removeEmpty, 1, 3);

		String title = session.getString(TRXTexts.Chart.SERIES_TITLE);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane pane = dialog.getDialogPane();
		pane.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
		pane.setContent(grid);
		Forms.focusFirst(dialog, servers);
		Optional<ButtonType> result = dialog.showAndWait();
		boolean accepted = result.isPresent() && result.get() == ButtonType.OK;
		if (!accepted) {
			return null;
		}

		String serverId = servers.getValue();
		String instrumentId = instruments.getValue();
		String timeFrameId = timeFrames.getValue();
		TimeAxisMode mode = removeEmpty.isSelected() ? TimeAxisMode.BAR_SLOTS : TimeAxisMode.ALL_SLOTS;
		for (Series one : series) {
			boolean chosen = one.serverId().equals(serverId) && one.instrumentId().equals(instrumentId)
					&& one.timeFrameId().equals(timeFrameId);
			if (chosen) {
				Choice choice = new Choice(one, mode);
				return choice;
			}
		}
		return null;
	}

	/**
	 * @param texts The converter that shows the codes with their descriptions.
	 * @return A combo box of codes, not editable.
	 */
	private static ComboBox<String> createCombo(CodeConverter texts) {
		ComboBox<String> combo = new ComboBox<>();
		combo.setConverter(texts);
		combo.setPrefWidth(COMBO_WIDTH);
		return combo;
	}

	/**
	 * Selects a code in a combo box if it is one of its items, otherwise the
	 * first item.
	 *
	 * @param combo The combo box.
	 * @param code  The code to keep, or null.
	 */
	private static void select(ComboBox<String> combo, String code) {
		List<String> items = combo.getItems();
		if (code != null && items.contains(code)) {
			combo.setValue(code);
			return;
		}
		if (items.isEmpty()) {
			combo.setValue(null);
			return;
		}
		String first = items.get(0);
		combo.setValue(first);
	}
}
