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
package msfx.lib.trade.md;

import java.util.Objects;

import msfx.lib.db.DBEngine;
import msfx.lib.md.Table;

/**
 * Where the tables of the trading are: the engine of their database and their
 * schema, which each application has its own way to name. The application
 * creates it once its session is open, and gives it to whatever reads or writes
 * those tables, so the library never knows the names.
 *
 * @author Miquel Sas
 */
public final class TradeDatabase {

	/**
	 * The engine of the database.
	 */
	private final DBEngine db;
	/**
	 * The schema of the tables.
	 */
	private final String schema;

	/**
	 * @param db     The engine of the database, with the provider
	 *               {@link CatalogProviderTrade} of the schema in its catalog.
	 * @param schema The schema of the tables.
	 * @throws NullPointerException If one of them is null.
	 */
	public TradeDatabase(DBEngine db, String schema) {
		this.db = Objects.requireNonNull(db, "Engine can not be null");
		this.schema = Objects.requireNonNull(schema, "Schema can not be null");
	}

	/**
	 * @return The engine of the database.
	 */
	public DBEngine getEngine() {
		return db;
	}

	/**
	 * Returns one of the tables.
	 *
	 * @param name The name, a constant of {@link CatalogProviderTrade}, like
	 *             {@link CatalogProviderTrade#QUOTES}.
	 * @return The table.
	 * @throws IllegalArgumentException If the catalog of the engine has no such
	 *                                  table in the schema.
	 */
	public Table getTable(String name) {
		Table table = db.getCatalog().getTable(schema, name);
		if (table == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("No table ");
			msg.append(name);
			msg.append(" in schema ");
			msg.append(schema);
			throw new IllegalArgumentException(msg.toString());
		}
		return table;
	}
}
