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
package msfx.lib.trade.market;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;

/**
 * Reads the series that have quotes: those that can be charted, traded, or used
 * to generate the data of a training.
 *
 * @author Miquel Sas
 */
public class SeriesReader {

	/**
	 * The alias of the tables in the selects.
	 */
	private static final String ALIAS = "T";

	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;

	/**
	 * @param database The database of the trading.
	 */
	public SeriesReader(TradeDatabase database) {
		this.database = database;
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
		List<Record> serverRecords = read(CatalogProviderTrade.SERVERS, false, CatalogProviderTrade.SERVER_ID,
				CatalogProviderTrade.SERVERS_DESCRIPTION);
		for (Record record : serverRecords) {
			String id = getString(record, 0);
			String description = getString(record, 1);
			servers.put(id, description);
		}

		Map<String, String> instruments = new HashMap<>();
		List<Record> instrumentRecords = read(CatalogProviderTrade.INSTRUMENTS, false, CatalogProviderTrade.SERVER_ID,
				CatalogProviderTrade.INSTRUMENT_ID, CatalogProviderTrade.INSTRUMENTS_DESCRIPTION);
		for (Record record : instrumentRecords) {
			String serverId = getString(record, 0);
			String instrumentId = getString(record, 1);
			String description = getString(record, 2);
			String key = instrumentKey(serverId, instrumentId);
			instruments.put(key, description);
		}

		Map<String, String> timeFrames = new HashMap<>();
		Map<String, String> units = new HashMap<>();
		Map<String, Integer> ranks = new HashMap<>();
		List<Record> timeFrameRecords = read(CatalogProviderTrade.TIME_FRAMES, false,
				CatalogProviderTrade.TIME_FRAME_ID, CatalogProviderTrade.TIME_FRAMES_UNIT,
				CatalogProviderTrade.TIME_FRAMES_SIZE, CatalogProviderTrade.TIME_FRAMES_DESCRIPTION);
		for (Record record : timeFrameRecords) {
			String id = getString(record, 0);
			String unit = getString(record, 1);
			Value sizeValue = record.getValue(2);
			int size = sizeValue.getInteger();
			String description = getString(record, 3);
			int rank = rank(unit, size);
			timeFrames.put(id, description);
			units.put(id, unit);
			ranks.put(id, rank);
		}

		List<Series> series = new ArrayList<>();
		List<Record> quoteRecords = read(CatalogProviderTrade.QUOTES, true, CatalogProviderTrade.SERVER_ID,
				CatalogProviderTrade.INSTRUMENT_ID, CatalogProviderTrade.TIME_FRAME_ID);
		for (Record record : quoteRecords) {
			String serverId = getString(record, 0);
			String instrumentId = getString(record, 1);
			String timeFrameId = getString(record, 2);
			String key = instrumentKey(serverId, instrumentId);
			String serverDescription = servers.getOrDefault(serverId, "");
			String instrumentDescription = instruments.getOrDefault(key, "");
			String timeFrameDescription = timeFrames.getOrDefault(timeFrameId, "");
			String timeFrameUnit = units.getOrDefault(timeFrameId, "");
			Series one = new Series(serverId, serverDescription, instrumentId, instrumentDescription, timeFrameId,
					timeFrameUnit, timeFrameDescription);
			series.add(one);
		}

		Comparator<Series> byServer = Comparator.comparing(Series::serverId);
		Comparator<Series> byInstrument = byServer.thenComparing(Series::instrumentId);
		Comparator<Series> byTimeFrame = byInstrument.thenComparing(one -> ranks.getOrDefault(one.timeFrameId(), 0));
		series.sort(byTimeFrame);
		return series;
	}

	/**
	 * Reads some columns of a table.
	 *
	 * @param tableName   The name of the table.
	 * @param grouped     True to read the distinct rows of the columns, grouped
	 *                    by all of them.
	 * @param columnNames The names of the columns.
	 * @return The records.
	 * @throws SQLException If the table can not be read.
	 */
	private List<Record> read(String tableName, boolean grouped, String... columnNames) throws SQLException {
		DBEngine db = database.getEngine();
		Table table = database.getTable(tableName);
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
			case CatalogProviderTrade.UNIT_MINUTE:
				yield 0;
			case CatalogProviderTrade.UNIT_HOUR:
				yield 1;
			case CatalogProviderTrade.UNIT_DAY:
				yield 2;
			case CatalogProviderTrade.UNIT_WEEK:
				yield 3;
			default:
				yield 4;
		};
		int rank = unitRank * 100000 + size;
		return rank;
	}
}
