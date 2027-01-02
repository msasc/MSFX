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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.beans.value.ChangeListener;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.util.StringConverter;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Series;

/**
 * The fields that choose a series in a dialog: a combo box for the server, one
 * for its instruments and one for the time frames of the instrument, each
 * showing the code and the description. Changing the server lists its
 * instruments and changing the instrument its time frames, keeping the
 * instrument and the time frame chosen when they are still available. Used by
 * the dialogs that choose a series, the chart and the generation of the
 * training data. First stage, until there are utilities to select from
 * tables.
 *
 * @author Miquel Sas
 */
public class SeriesFields {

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
	 * The series that can be chosen.
	 */
	private final List<Series> series;
	/**
	 * The combo box of the servers.
	 */
	private final ComboBox<String> servers;
	/**
	 * The combo box of the instruments of the server.
	 */
	private final ComboBox<String> instruments;
	/**
	 * The combo box of the time frames of the instrument.
	 */
	private final ComboBox<String> timeFrames;
	/**
	 * The descriptions of the instruments, filled with the instruments of the
	 * server.
	 */
	private final CodeConverter instrumentTexts = new CodeConverter();

	/**
	 * Creates the fields, showing a series.
	 *
	 * @param series  The series that can be chosen, not empty.
	 * @param initial The series shown, or null, or one not in the list, for the
	 *                first series.
	 */
	public SeriesFields(List<Series> series, Series initial) {
		this.series = series;
		CodeConverter serverTexts = new CodeConverter();
		CodeConverter timeFrameTexts = new CodeConverter();
		Set<String> serverIds = new LinkedHashSet<>();
		for (Series one : series) {
			serverIds.add(one.serverId());
			serverTexts.put(one.serverId(), one.serverDescription());
			timeFrameTexts.put(one.timeFrameId(), one.timeFrameDescription());
		}
		servers = createCombo(serverTexts);
		instruments = createCombo(instrumentTexts);
		timeFrames = createCombo(timeFrameTexts);
		ChangeListener<String> serverChanged = (observable, oldId, newId) -> fillInstruments();
		servers.valueProperty().addListener(serverChanged);
		ChangeListener<String> instrumentChanged = (observable, oldId, newId) -> fillTimeFrames();
		instruments.valueProperty().addListener(instrumentChanged);

		// The instrument and the time frame are set first, so that filling the
		// lists of the server keeps them.
		Series start = initial;
		if (start == null || !series.contains(start)) {
			start = series.get(0);
		}
		servers.getItems().setAll(serverIds);
		instruments.setValue(start.instrumentId());
		timeFrames.setValue(start.timeFrameId());
		servers.setValue(start.serverId());
	}

	/**
	 * Lists the instruments of the server, keeping the one chosen if it is
	 * there, and then the time frames. The lists are filled explicitly and not
	 * only from the change events: a combo box set to the value it already has
	 * sends no event.
	 */
	private void fillInstruments() {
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
		fillTimeFrames();
	}

	/**
	 * Lists the time frames of the instrument, keeping the one chosen if it is
	 * there.
	 */
	private void fillTimeFrames() {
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
	}

	/**
	 * Adds the labels and the combo boxes to a grid, one row each.
	 *
	 * @param grid     The grid.
	 * @param firstRow The row of the server, the instrument and the time frame
	 *                 in the next two.
	 */
	public void addRows(GridPane grid, int firstRow) {
		Session session = Session.getMaster();
		String serverLabel = session.getString(TradeTexts.Chart.SERIES_SERVER);
		String instrumentLabel = session.getString(TradeTexts.Chart.SERIES_INSTRUMENT);
		String timeFrameLabel = session.getString(TradeTexts.Chart.SERIES_TIME_FRAME);
		grid.addRow(firstRow, new Label(serverLabel), servers);
		grid.addRow(firstRow + 1, new Label(instrumentLabel), instruments);
		grid.addRow(firstRow + 2, new Label(timeFrameLabel), timeFrames);
	}

	/**
	 * @return The combo box of the servers, the first field, to focus it.
	 */
	public ComboBox<String> getFirst() {
		return servers;
	}

	/**
	 * Runs an action whenever the series chosen changes.
	 *
	 * @param action The action.
	 */
	public void addChangeAction(Runnable action) {
		ChangeListener<String> changed = (observable, oldId, newId) -> action.run();
		servers.valueProperty().addListener(changed);
		instruments.valueProperty().addListener(changed);
		timeFrames.valueProperty().addListener(changed);
	}

	/**
	 * @return The series chosen, or null if the fields do not name one.
	 */
	public Series getSeries() {
		String serverId = servers.getValue();
		String instrumentId = instruments.getValue();
		String timeFrameId = timeFrames.getValue();
		for (Series one : series) {
			boolean chosen = one.serverId().equals(serverId) && one.instrumentId().equals(instrumentId)
					&& one.timeFrameId().equals(timeFrameId);
			if (chosen) {
				return one;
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
