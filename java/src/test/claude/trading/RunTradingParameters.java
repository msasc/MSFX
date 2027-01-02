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
package test.claude.trading;

import java.sql.SQLException;
import java.util.List;

import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.trading.TradingParameters;
import msfx.lib.db.DBEngine;
import msfx.lib.db.DBMetadata;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QAddColumn;
import msfx.lib.db.query.QInsert;
import msfx.lib.db.query.QUpdate;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;

/**
 * Leaves the table of the trading parameters of the local msfx database as it is
 * defined: created if it is missing, as TRX does when it starts, and with the
 * column of the commission added if it was created before it. Then writes the
 * costs of EURUSD of the test server, inserted or updated: a spread of 0.5
 * points, a slippage of 0.5, a swap of 0.5 points a night on both sides and a
 * commission of 0.35 at each execution, estimates from what real brokers publish.
 * Prints the rows before and after, read as TRX reads them. Manual.
 *
 * @author Miquel Sas
 */
public class RunTradingParameters {

	/**
	 * The server of the instrument.
	 */
	private static final String SERVER = "TD";
	/**
	 * The instrument.
	 */
	private static final String INSTRUMENT = "EURUSD";

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 * @throws SQLException If the table can not be created, written or read.
	 */
	public static void main(String[] args) throws SQLException {
		DBEngine db = createEngine();
		try {
			List<Table> created = db.createMissingTables();
			for (Table table : created) {
				StringBuilder msg = new StringBuilder();
				msg.append("Table created: ");
				msg.append(table.getName());
				System.out.println(msg);
			}
			addCommission(db);
			List<TradingParameters> before = TradingParameters.readAll(db);
			print("Before:", before);
			TradingParameters found = TradingParameters.find(before, SERVER, INSTRUMENT);
			write(db, found != null);
			List<TradingParameters> after = TradingParameters.readAll(db);
			print("After:", after);
		} finally {
			db.close();
		}
	}

	/**
	 * @return The engine of the local msfx database, with the catalog of the data
	 *         of TRX.
	 * @throws SQLException If it can not connect.
	 */
	static DBEngine createEngine() throws SQLException {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		return db;
	}

	/**
	 * Adds the column of the commission if the table does not have it: the startup
	 * creates missing tables, and does not change those that exist.
	 *
	 * @param db The engine.
	 * @throws SQLException If the table can not be read or changed.
	 */
	private static void addCommission(DBEngine db) throws SQLException {
		Table table = db.getCatalog().getTable(CatalogProviderTRX.SCHEMA_DAT, CatalogProviderTRX.TRADING_PARAMETERS);
		DBMetadata metadata = new DBMetadata(db);
		List<Record> existing = metadata.getColumns(CatalogProviderTRX.SCHEMA_DAT,
				CatalogProviderTRX.TRADING_PARAMETERS);
		for (Record one : existing) {
			String name = one.getValue(DBMetadata.COLUMN_NAME).getString();
			if (CatalogProviderTRX.TRADING_PARAMETERS_COMMISSION.equalsIgnoreCase(name)) {
				return;
			}
		}
		Column column = table.columns().get(CatalogProviderTRX.TRADING_PARAMETERS_COMMISSION);
		QAddColumn add = new QAddColumn(db, table, column);
		System.out.println(add);
		add.execute();
	}

	/**
	 * Prints the rows of the table.
	 *
	 * @param title The title.
	 * @param rows  The rows.
	 */
	private static void print(String title, List<TradingParameters> rows) {
		System.out.println(title);
		for (TradingParameters row : rows) {
			System.out.println(row);
		}
	}

	/**
	 * Writes the row of EURUSD.
	 *
	 * @param db     The engine.
	 * @param exists Whether the row exists, to update it instead of inserting it.
	 * @throws SQLException If the row can not be written.
	 */
	private static void write(DBEngine db, boolean exists) throws SQLException {
		Table table = db.getCatalog().getTable(CatalogProviderTRX.SCHEMA_DAT, CatalogProviderTRX.TRADING_PARAMETERS);
		ColumnList columns = table.columns();
		Value[] values = new Value[columns.size()];
		values[columns.indexOf(CatalogProviderTRX.SERVER_ID)] = new Value(SERVER);
		values[columns.indexOf(CatalogProviderTRX.INSTRUMENT_ID)] = new Value(INSTRUMENT);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SPREAD)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SLIPPAGE)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SWAP_LONG)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SWAP_SHORT)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_COMMISSION)] = new Value(0.35);
		Record record = new Record(columns, values);
		int written;
		if (exists) {
			QUpdate update = new QUpdate(db);
			written = update.execute(record);
		} else {
			QInsert insert = new QInsert(db);
			written = insert.execute(record);
		}
		StringBuilder msg = new StringBuilder();
		msg.append(exists ? "Rows updated: " : "Rows inserted: ");
		msg.append(written);
		System.out.println(msg);
	}
}
