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
package msfx.lib.app.md;

import java.util.List;
import java.util.Objects;

import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Column;
import msfx.lib.md.Domain;
import msfx.lib.md.Index;
import msfx.lib.md.Table;
import msfx.lib.md.Types;

/**
 * Catalog provider of the system tables of the library, shared by every
 * application built on it. The library does not know the schemas of each
 * application, so the provider defines its tables only in the schema given
 * when it is created.
 * <p>
 * Tables:
 * <ul>
 * <li>{@link #STRINGS}: the localized strings, by key and language.</li>
 * <li>{@link #USERS}: the users of the applications.</li>
 * </ul>
 *
 * @author Miquel Sas
 */
public class CatalogProviderSYS implements CatalogProvider {

	/**
	 * Table of the localized strings: one row per key and language, the
	 * languages at the first level only, like en or es.
	 */
	public static final String STRINGS = "STRINGS";
	/**
	 * Column of {@link #STRINGS}: the key, like ui.dock.detach_view.
	 */
	public static final String STRINGS_STRING_KEY = "STRING_KEY";
	/**
	 * Column of {@link #STRINGS}: the language code in lower case, like en.
	 */
	public static final String STRINGS_LANGUAGE = "LANGUAGE";
	/**
	 * Column of {@link #STRINGS}: the text.
	 */
	public static final String STRINGS_STRING_TEXT = "STRING_TEXT";

	/**
	 * Table of the users of the applications: one row per user.
	 */
	public static final String USERS = "USERS";
	/**
	 * Column of {@link #USERS}: the login code in upper case, like ADMIN.
	 */
	public static final String USERS_USER_ID = "USER_ID";
	/**
	 * Column of {@link #USERS}: the full name, for display.
	 */
	public static final String USERS_USER_NAME = "USER_NAME";
	/**
	 * Column of {@link #USERS}: the language of the user, like en, the working
	 * language of its sessions.
	 */
	public static final String USERS_LANGUAGE = "LANGUAGE";

	/**
	 * The schema of the system tables in the application database.
	 */
	private final String schema;
	/**
	 * The design of the table of the localized strings.
	 */
	private final Table strings;
	/**
	 * The design of the table of the users.
	 */
	private final Table users;

	/**
	 * Creates the provider.
	 *
	 * @param schema The schema of the system tables in the application
	 *               database.
	 * @throws NullPointerException If the schema is null.
	 */
	public CatalogProviderSYS(String schema) {
		this.schema = Objects.requireNonNull(schema, "Schema can not be null");
		strings = createStrings();
		users = createUsers();
	}

	/**
	 * @return The design of the table of the localized strings.
	 */
	private static Table createStrings() {
		Table table = new Table(STRINGS);
		table.columns().add(new Column(STRINGS_STRING_KEY, Types.STRING, 100, -1));
		table.columns().add(new Column(STRINGS_LANGUAGE, Types.STRING, 3, -1));
		table.columns().add(new Column(STRINGS_STRING_TEXT, Types.STRING, 2000, -1));
		Index primaryKey = new Index(table);
		primaryKey.addColumns(STRINGS_STRING_KEY, STRINGS_LANGUAGE);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @return The design of the table of the users.
	 */
	private static Table createUsers() {
		Table table = new Table(USERS);
		table.columns().add(new Column(USERS_USER_ID, Types.STRING, 30, -1));
		table.columns().add(new Column(USERS_USER_NAME, Types.STRING, 100, -1));
		table.columns().add(new Column(USERS_LANGUAGE, Types.STRING, 3, -1));
		Index primaryKey = new Index(table);
		primaryKey.addColumns(USERS_USER_ID);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @param name The domain name.
	 * @return Null: no domains are defined yet.
	 */
	@Override
	public Domain getDomain(String name) {
		return null;
	}

	/**
	 * @param schema The schema.
	 * @param name   The table name.
	 * @return The design of the table, or null if it is not a system table or
	 *         the schema is not the one of the provider.
	 */
	@Override
	public Table getTable(String schema, String name) {
		if (!this.schema.equalsIgnoreCase(schema)) {
			return null;
		}
		if (STRINGS.equalsIgnoreCase(name)) {
			return strings;
		}
		if (USERS.equalsIgnoreCase(name)) {
			return users;
		}
		return null;
	}

	/**
	 * @return An empty list: no domains are defined yet.
	 */
	@Override
	public List<String> getAllDomainNames() {
		return List.of();
	}

	/**
	 * @param schema The schema.
	 * @return The names of the system tables if the schema is the one of the
	 *         provider, otherwise an empty list.
	 */
	@Override
	public List<String> getAllTableNames(String schema) {
		if (!this.schema.equalsIgnoreCase(schema)) {
			return List.of();
		}
		return List.of(STRINGS, USERS);
	}

	/**
	 * @return The schema of the system tables, for debugging.
	 */
	@Override
	public String toString() {
		StringBuilder b = new StringBuilder();
		b.append("CatalogProviderSYS(");
		b.append(schema);
		b.append(")");
		return b.toString();
	}
}
