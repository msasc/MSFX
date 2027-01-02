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
package msfx.app.trx.action.tmp;

import java.sql.SQLException;
import java.util.List;

import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QSaveBatch;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.task.Task;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;

/**
 * Writes the rows of the test server in the reference tables: the server, the
 * eight time frames and the instruments. The rows are saved, inserted or
 * updated, so the upload can run again.
 * <p>
 * The time frames are the closed list of ADR 0020. They are written here until
 * it is settled how the fixed rows of the table are inserted.
 *
 * @author Miquel Sas
 */
class TaskUploadReferences extends Task {

	/**
	 * The codes of the time frames.
	 */
	private static final String[] TIME_FRAME_IDS = { "M01", "M05", "M15", "M30", "H01", "H04", "D01", "W01" };
	/**
	 * The units of the time frames, in the order of the codes.
	 */
	private static final String[] TIME_FRAME_UNITS = {
			CatalogProviderTrade.UNIT_MINUTE, CatalogProviderTrade.UNIT_MINUTE, CatalogProviderTrade.UNIT_MINUTE,
			CatalogProviderTrade.UNIT_MINUTE, CatalogProviderTrade.UNIT_HOUR, CatalogProviderTrade.UNIT_HOUR,
			CatalogProviderTrade.UNIT_DAY, CatalogProviderTrade.UNIT_WEEK };
	/**
	 * The sizes of the time frames, in the order of the codes.
	 */
	private static final int[] TIME_FRAME_SIZES = { 1, 5, 15, 30, 1, 4, 1, 1 };
	/**
	 * The descriptions of the time frames, in the order of the codes.
	 */
	private static final String[] TIME_FRAME_DESCRIPTIONS = {
			"1 minute", "5 minutes", "15 minutes", "30 minutes", "1 hour", "4 hours", "1 day", "1 week" };

	/**
	 * The engine of the application database.
	 */
	private final DBEngine db;
	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * The instruments of the test server.
	 */
	private final List<TestInstrument> instruments;

	/**
	 * @param database    The database of the trading.
	 * @param instruments The instruments of the test server.
	 */
	TaskUploadReferences(TradeDatabase database, List<TestInstrument> instruments) {
		super(true);
		this.database = database;
		this.db = database.getEngine();
		this.instruments = instruments;
	}

	/**
	 * Saves the server, the time frames and the instruments.
	 *
	 * @throws SQLException If a row can not be saved.
	 */
	@Override
	public void execute() throws SQLException {
		saveServer();
		saveTimeFrames();
		saveInstruments();
		StringBuilder msg = new StringBuilder();
		msg.append("Server ");
		msg.append(ActionUploadTestServer.SERVER_ID);
		msg.append(", ");
		msg.append(TIME_FRAME_IDS.length);
		msg.append(" time frames and ");
		msg.append(instruments.size());
		msg.append(" instruments saved");
		System.out.println(msg);
		getLog().info(getClass().getName(), msg.toString());
	}

	/**
	 * Saves the row of the test server.
	 *
	 * @throws SQLException If the row can not be saved.
	 */
	private void saveServer() throws SQLException {
		Table table = database.getTable(CatalogProviderTrade.SERVERS);
		ColumnList columns = table.columns();
		int idIndex = columns.indexOf(CatalogProviderTrade.SERVER_ID);
		int descriptionIndex = columns.indexOf(CatalogProviderTrade.SERVERS_DESCRIPTION);
		Value[] values = new Value[columns.size()];
		values[idIndex] = new Value(ActionUploadTestServer.SERVER_ID);
		values[descriptionIndex] = new Value(ActionUploadTestServer.SERVER_NAME);
		Record record = new Record(columns, values);
		try (QSaveBatch batch = new QSaveBatch(db)) {
			batch.add(record);
		}
	}

	/**
	 * Saves the rows of the eight time frames.
	 *
	 * @throws SQLException If a row can not be saved.
	 */
	private void saveTimeFrames() throws SQLException {
		Table table = database.getTable(CatalogProviderTrade.TIME_FRAMES);
		ColumnList columns = table.columns();
		try (QSaveBatch batch = new QSaveBatch(db)) {
			for (int i = 0; i < TIME_FRAME_IDS.length; i++) {
				Record record = timeFrame(columns, TIME_FRAME_IDS[i], TIME_FRAME_UNITS[i], TIME_FRAME_SIZES[i],
						TIME_FRAME_DESCRIPTIONS[i]);
				batch.add(record);
			}
		}
	}

	/**
	 * Returns the record of a time frame.
	 *
	 * @param columns     The columns of the table of the time frames.
	 * @param id          The code.
	 * @param unit        The unit.
	 * @param size        The number of units.
	 * @param description The description.
	 * @return The record.
	 */
	private static Record timeFrame(ColumnList columns, String id, String unit, int size, String description) {
		int idIndex = columns.indexOf(CatalogProviderTrade.TIME_FRAME_ID);
		int unitIndex = columns.indexOf(CatalogProviderTrade.TIME_FRAMES_UNIT);
		int sizeIndex = columns.indexOf(CatalogProviderTrade.TIME_FRAMES_SIZE);
		int descriptionIndex = columns.indexOf(CatalogProviderTrade.TIME_FRAMES_DESCRIPTION);
		Value[] values = new Value[columns.size()];
		values[idIndex] = new Value(id);
		values[unitIndex] = new Value(unit);
		values[sizeIndex] = new Value(size);
		values[descriptionIndex] = new Value(description);
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * Saves the rows of the instruments of the test server.
	 *
	 * @throws SQLException If a row can not be saved.
	 */
	private void saveInstruments() throws SQLException {
		Table table = database.getTable(CatalogProviderTrade.INSTRUMENTS);
		ColumnList columns = table.columns();
		int serverIndex = columns.indexOf(CatalogProviderTrade.SERVER_ID);
		int idIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENT_ID);
		int serverKeyIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENTS_SERVER_KEY);
		int descriptionIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENTS_DESCRIPTION);
		int typeIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENTS_INSTRUMENT_TYPE);
		int priceDecimalsIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENTS_PRICE_DECIMALS);
		int pipDecimalsIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENTS_PIP_DECIMALS);
		Value server = new Value(ActionUploadTestServer.SERVER_ID);
		try (QSaveBatch batch = new QSaveBatch(db)) {
			for (TestInstrument instrument : instruments) {
				Value[] values = new Value[columns.size()];
				values[serverIndex] = server;
				values[idIndex] = new Value(instrument.id());
				values[serverKeyIndex] = new Value(instrument.serverKey());
				values[descriptionIndex] = new Value(instrument.description());
				values[typeIndex] = new Value(instrument.type());
				values[priceDecimalsIndex] = new Value(instrument.priceDecimals());
				values[pipDecimalsIndex] = new Value(instrument.pipDecimals());
				Record record = new Record(columns, values);
				batch.add(record);
			}
		}
	}
}
