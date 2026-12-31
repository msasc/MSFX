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
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QInsert;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;

/**
 * Creates the table of the trading parameters in the local msfx database if it
 * is missing, as TRX does when it starts, and inserts the costs of EURUSD of the
 * test server if it has none: a spread of 1 point, a slippage of 0.5 and a swap
 * of 0.5 points a night on both sides, estimates until there is a broker. Then
 * prints every row, read as TRX reads them. A row already there is left as it
 * is. Manual, run once.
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
			List<TradingParameters> all = TradingParameters.readAll(db);
			TradingParameters found = TradingParameters.find(all, SERVER, INSTRUMENT);
			if (found == null) {
				insert(db);
				all = TradingParameters.readAll(db);
			}
			for (TradingParameters one : all) {
				System.out.println(one);
			}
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
	 * Inserts the row of EURUSD.
	 *
	 * @param db The engine.
	 * @throws SQLException If the row can not be inserted.
	 */
	private static void insert(DBEngine db) throws SQLException {
		Table table = db.getCatalog().getTable(CatalogProviderTRX.SCHEMA_DAT, CatalogProviderTRX.TRADING_PARAMETERS);
		ColumnList columns = table.columns();
		Value[] values = new Value[columns.size()];
		values[columns.indexOf(CatalogProviderTRX.SERVER_ID)] = new Value(SERVER);
		values[columns.indexOf(CatalogProviderTRX.INSTRUMENT_ID)] = new Value(INSTRUMENT);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SPREAD)] = new Value(1.0);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SLIPPAGE)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SWAP_LONG)] = new Value(0.5);
		values[columns.indexOf(CatalogProviderTRX.TRADING_PARAMETERS_SWAP_SHORT)] = new Value(0.5);
		Record record = new Record(columns, values);
		QInsert insert = new QInsert(db);
		int inserted = insert.execute(record);
		StringBuilder msg = new StringBuilder();
		msg.append("Rows inserted: ");
		msg.append(inserted);
		System.out.println(msg);
	}
}
