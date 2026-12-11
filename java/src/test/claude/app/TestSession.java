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

package test.claude.app;

import static test.claude.Check.*;

import java.sql.SQLException;
import java.util.Locale;

import msfx.lib.app.Session;
import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QCreateTable;
import msfx.lib.db.query.QDelete;
import msfx.lib.db.query.QInsert;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Catalog;
import msfx.lib.md.Column;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import test.claude.Check;
import test.claude.Fixture;

/**
 * Tests {@link Session}: engines by alias, ignoring case, and closing; the
 * system tables of {@link CatalogProviderSYS}, written but not executed; and
 * the localized strings, without database and, with it, on the msfx database,
 * with test keys deleted before and after.
 *
 * @author Miquel Sas
 */
public class TestSession {

	/**
	 * Runs the checks.
	 *
	 * @param database True to also run the strings on the msfx database.
	 */
	public static void run(boolean database) {
		Check.start("TestSession");

		section("Engines by alias");
		Session session = new Session();
		DBEngine msfx = new DBEngineSQLServer();
		DBEngine cma = new DBEngineSQLServer();
		session.addDBEngine("MSFX", msfx);
		session.addDBEngine("CMA", cma);
		DBEngine found = session.getDBEngine("MSFX");
		report(found == msfx, "Get by the alias added", String.valueOf(found == msfx), "true");
		found = session.getDBEngine("cma");
		report(found == cma, "Get ignoring case", String.valueOf(found == cma), "true");

		section("Errors");
		error("Duplicate alias, ignoring case", IllegalArgumentException.class,
				() -> session.addDBEngine("msfx", new DBEngineSQLServer()));
		error("Null alias", IllegalArgumentException.class, () -> session.addDBEngine(null, new DBEngineSQLServer()));
		error("Null engine", IllegalArgumentException.class, () -> session.addDBEngine("OTHER", null));
		error("Unknown alias", IllegalArgumentException.class, () -> session.getDBEngine("OTHER"));

		section("Closing");
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		Session closing = new Session();
		closing.addDBEngine("MSFX", db);
		closing.close();
		error("A closed engine gives no connections", IllegalStateException.class, () -> db.getConnection());
		closing.close();
		report(true, "Closing twice has no effect", "no error", "no error");

		section("Session of a desktop application");
		error("None installed", IllegalStateException.class, () -> Session.getSession());
		error("Installing null", IllegalArgumentException.class, () -> Session.install(null));
		Session desktop = new Session();
		Session.install(desktop);
		report(Session.getSession() == desktop, "Installed and got", String.valueOf(Session.getSession() == desktop),
				"true");
		error("Installing a second one", IllegalStateException.class, () -> Session.install(new Session()));

		section("System tables");
		Catalog catalog = new Catalog();
		catalog.addProvider(new CatalogProviderSYS("TRX_SYS"));
		equal("Tables of the system schema", catalog.getAllTableNames("trx_sys").toString(), "[STRINGS]");
		equal("None in another schema", catalog.getAllTableNames("TRX_DAT").toString(), "[]");
		Table strings = catalog.getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
		QCreateTable sqlServer = new QCreateTable(Fixture.SQLSERVER, strings);
		StringBuilder sqlServerDDL = new StringBuilder();
		sqlServerDDL.append("CREATE TABLE [TRX_SYS].[STRINGS] (");
		sqlServerDDL.append("[STRING_KEY] NVARCHAR(100) CONSTRAINT [DF_STRINGS_STRING_KEY] DEFAULT N'' NOT NULL, ");
		sqlServerDDL.append("[LANGUAGE] NVARCHAR(3) CONSTRAINT [DF_STRINGS_LANGUAGE] DEFAULT N'' NOT NULL, ");
		sqlServerDDL.append("[STRING_TEXT] NVARCHAR(2000) CONSTRAINT [DF_STRINGS_STRING_TEXT] DEFAULT N'' NOT NULL);\n");
		sqlServerDDL.append("ALTER TABLE [TRX_SYS].[STRINGS] ADD CONSTRAINT [STRINGS_PK] PRIMARY KEY CLUSTERED ");
		sqlServerDDL.append("([STRING_KEY], [LANGUAGE]);\n");
		equal("Strings table, SQL Server", sqlServer.toString(), sqlServerDDL.toString());
		QCreateTable oracle = new QCreateTable(Fixture.ORACLE, strings);
		StringBuilder oracleDDL = new StringBuilder();
		oracleDDL.append("CREATE TABLE \"TRX_SYS\".\"STRINGS\" (\"STRING_KEY\" NVARCHAR2(100), ");
		oracleDDL.append("\"LANGUAGE\" NVARCHAR2(3), \"STRING_TEXT\" NVARCHAR2(2000));\n");
		oracleDDL.append("ALTER TABLE \"TRX_SYS\".\"STRINGS\" ADD CONSTRAINT \"STRINGS_PK\" PRIMARY KEY ");
		oracleDDL.append("(\"STRING_KEY\", \"LANGUAGE\");\n");
		equal("Strings table, Oracle", oracle.toString(), oracleDDL.toString());

		section("Strings without system tables");
		Session plain = new Session();
		equal("With a default, the default", plain.getString("test.plain", "Plain text"), "Plain text");
		equal("Without a default, the key", plain.getString("test.plain"), "test.plain");
		equal("English by default", plain.getLocale().getLanguage(), "en");
		error("System tables of an unknown alias", IllegalArgumentException.class,
				() -> plain.setSystemTables("MSFX", "TRX_SYS"));
		DBEngine noProvider = new DBEngineSQLServer();
		plain.addDBEngine("MSFX", noProvider);
		error("System tables without the provider", IllegalArgumentException.class,
				() -> plain.setSystemTables("MSFX", "TRX_SYS"));

		if (database) {
			strings();
		}
	}

	/**
	 * Creates a session on the msfx database with its system tables, in a
	 * language.
	 *
	 * @param language The working language.
	 * @return The session.
	 */
	private static Session stringsSession(String language) {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema("TRX_SYS");
		db.getCatalog().addProvider(new CatalogProviderSYS("TRX_SYS"));
		Session session = new Session();
		session.addDBEngine("MSFX", db);
		session.setSystemTables("MSFX", "TRX_SYS");
		session.setLocale(Locale.of(language));
		return session;
	}

	/**
	 * Deletes the strings of the tests, whose keys start with test.
	 *
	 * @param session A session on the msfx database.
	 * @throws SQLException If a database access error occurs.
	 */
	private static void deleteTestStrings(Session session) throws SQLException {
		DBEngine db = session.getDBEngine("MSFX");
		Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
		QDelete delete = new QDelete(db);
		delete.from(table, "S");
		delete.getWhere().cond("S.STRING_KEY LIKE ?", new Value("test.%"));
		delete.execute();
	}

	/**
	 * @param session A session on the msfx database.
	 * @return The strings of the tests stored, key, language and text, ordered.
	 * @throws SQLException If a database access error occurs.
	 */
	private static String storedTestStrings(Session session) throws SQLException {
		DBEngine db = session.getDBEngine("MSFX");
		Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
		QSelect select = new QSelect(db);
		select.from(table, "S");
		for (Column column : table.columns()) {
			StringBuilder expr = new StringBuilder();
			expr.append("S.");
			expr.append(column.getName());
			select.addColumn(expr.toString(), column.getName(), column);
		}
		select.getWhere().cond("S.STRING_KEY LIKE ?", new Value("test.%"));
		select.orderBy(CatalogProviderSYS.STRINGS_STRING_KEY, CatalogProviderSYS.STRINGS_LANGUAGE);
		StringBuilder b = new StringBuilder();
		for (Record record : select.readList()) {
			if (!b.isEmpty()) {
				b.append("; ");
			}
			b.append(record.getValue(0));
			b.append(" ");
			b.append(record.getValue(1));
			b.append(" ");
			b.append(record.getValue(2));
		}
		return b.toString();
	}

	/**
	 * Checks the localized strings on the msfx database, with test keys deleted
	 * before and after: placeholders, defaults, the database owning the text,
	 * and the languages. Each new session starts with an empty cache, so it
	 * reads what the previous ones stored.
	 */
	private static void strings() {
		section("Strings in the database");
		Session english = stringsSession("en");
		try {
			deleteTestStrings(english);

			equal("Without a default: the key, as placeholder", english.getString("test.session.placeholder"),
					"test.session.placeholder");
			equal("The placeholder replaced by a default",
					english.getString("test.session.placeholder", "Placeholder replaced"), "Placeholder replaced");
			equal("A default defines the text", english.getString("test.session.defined", "Defined"), "Defined");
			equal("Another default does not change it", english.getString("test.session.defined", "Other default"),
					"Defined");
			equal("Without a default, the text", english.getString("test.session.defined"), "Defined");

			Session fresh = stringsSession("en");
			equal("Read from the database by a new session", fresh.getString("test.session.defined", "Other default"),
					"Defined");
			fresh.close();

			DBEngine db = english.getDBEngine("MSFX");
			Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
			Value[] values = { new Value("test.session.defined"), new Value("es"), new Value("Definido") };
			Record spanishRecord = new Record(table.columns(), values);
			QInsert insert = new QInsert(db);
			insert.execute(spanishRecord);
			Session spanish = stringsSession("es");
			equal("Spanish text", spanish.getString("test.session.defined"), "Definido");
			equal("No Spanish text: English", spanish.getString("test.session.placeholder"), "Placeholder replaced");
			spanish.close();
			Session french = stringsSession("fr");
			equal("Language without texts: English", french.getString("test.session.defined"), "Defined");
			french.close();

			equal("Stored", storedTestStrings(english),
					"test.session.defined en Defined; test.session.defined es Definido; "
							.concat("test.session.placeholder en Placeholder replaced"));
		} catch (SQLException exc) {
			report(false, "Strings in the database", exc.getMessage(), "no error");
		} finally {
			try {
				deleteTestStrings(english);
			} catch (SQLException exc) {
				report(false, "Test strings deleted", exc.getMessage(), "no error");
			}
			english.close();
		}
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run(true);
		summary();
	}
}
