/*
 * Copyright (c) 2027 Miquel Sas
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

import msfx.app.trx.TRXApp;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;

/**
 * The tables of the trading in the local msfx database, for the tests that read
 * them.
 *
 * @author Miquel Sas
 */
public final class TradeFixture {

	/**
	 * Private constructor, only static methods.
	 */
	private TradeFixture() {
	}

	/**
	 * Connects to the database, whose engine the caller closes.
	 *
	 * @return The database of the trading, in the schema of TRX.
	 * @throws SQLException If the connection fails.
	 */
	public static TradeDatabase connect() throws SQLException {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(TRXApp.SCHEMA_DAT);
		CatalogProviderTrade provider = new CatalogProviderTrade(TRXApp.SCHEMA_DAT);
		db.getCatalog().addProvider(provider);
		TradeDatabase database = new TradeDatabase(db, TRXApp.SCHEMA_DAT);
		return database;
	}
}
