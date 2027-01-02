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

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QCreateTable;
import msfx.lib.db.query.QDelete;
import msfx.lib.db.query.QInsert;
import msfx.lib.db.query.QSelect;
import msfx.lib.log.Level;
import msfx.lib.log.Log;
import msfx.lib.md.Catalog;
import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Column;
import msfx.lib.md.Domain;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.trade.md.CatalogProviderTrade;
import test.claude.Check;
import test.claude.Fixture;

/**
 * Tests {@link Session}: engines by alias, ignoring case, and closing; the
 * system tables of {@link CatalogProviderSYS} and the tables of
 * {@link CatalogProviderTrade}, written but not executed; and
 * the localized strings, the users and the log, without database and, with
 * it, on the msfx database, with the test rows deleted before and after.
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
		Session session = new Session("test.engines");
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
		Session closing = new Session("test.closing");
		closing.addDBEngine("MSFX", db);
		Session.register(closing);
		closing.close();
		error("A closed engine gives no connections", IllegalStateException.class, () -> db.getConnection());
		error("A closed session is no longer registered", IllegalArgumentException.class,
				() -> Session.get("test.closing"));
		closing.close();
		report(true, "Closing twice has no effect", "no error", "no error");

		section("Registry of sessions");
		error("No master registered", IllegalArgumentException.class, () -> Session.getMaster());
		error("Registering null", IllegalArgumentException.class, () -> Session.register(null));
		error("Null identifier", NullPointerException.class, () -> new Session(null));
		Session master = new Session(Session.MASTER);
		Session.register(master);
		report(Session.getMaster() == master, "The master session", String.valueOf(Session.getMaster() == master),
				"true");
		Session quality = new Session("test.quality");
		Session.register(quality);
		report(Session.get("test.quality") == quality, "Another session by its identifier",
				String.valueOf(Session.get("test.quality") == quality), "true");
		error("A second session with the same identifier", IllegalArgumentException.class,
				() -> Session.register(new Session("test.quality")));
		error("Unknown identifier", IllegalArgumentException.class, () -> Session.get("test.unknown"));
		Session unregistered = new Session("test.quality");
		unregistered.close();
		report(Session.get("test.quality") == quality, "Closing another instance with the same identifier",
				"still registered", "still registered");
		quality.close();
		master.close();
		error("Closed: the master is no longer registered", IllegalArgumentException.class,
				() -> Session.getMaster());

		section("System tables");
		Catalog catalog = new Catalog();
		catalog.addProvider(new CatalogProviderSYS("TRX_SYS"));
		equal("Tables of the system schema", catalog.getAllTableNames("trx_sys").toString(), "[STRINGS, USERS, LOGS]");
		equal("None in another schema", catalog.getAllTableNames("TRX_DAT").toString(), "[]");
		Table strings = catalog.getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
		QCreateTable sqlServer = new QCreateTable(Fixture.SQLSERVER, strings);
		StringBuilder sqlServerDDL = new StringBuilder();
		sqlServerDDL.append("CREATE TABLE [TRX_SYS].[STRINGS] (");
		sqlServerDDL.append("[STRING_KEY] NVARCHAR(1024) CONSTRAINT [DF_STRINGS_STRING_KEY] DEFAULT N'' NOT NULL, ");
		sqlServerDDL.append("[LANGUAGE] NVARCHAR(3) CONSTRAINT [DF_STRINGS_LANGUAGE] DEFAULT N'' NOT NULL, ");
		sqlServerDDL.append("[STRING_TEXT] NVARCHAR(MAX) CONSTRAINT [DF_STRINGS_STRING_TEXT] DEFAULT N'' NOT NULL);\n");
		sqlServerDDL.append("ALTER TABLE [TRX_SYS].[STRINGS] ADD CONSTRAINT [STRINGS_PK] PRIMARY KEY CLUSTERED ");
		sqlServerDDL.append("([STRING_KEY], [LANGUAGE]);\n");
		equal("Strings table, SQL Server", sqlServer.toString(), sqlServerDDL.toString());
		QCreateTable oracle = new QCreateTable(Fixture.ORACLE, strings);
		StringBuilder oracleDDL = new StringBuilder();
		oracleDDL.append("CREATE TABLE \"TRX_SYS\".\"STRINGS\" (\"STRING_KEY\" NVARCHAR2(1024), ");
		oracleDDL.append("\"LANGUAGE\" NVARCHAR2(3), \"STRING_TEXT\" CLOB);\n");
		oracleDDL.append("ALTER TABLE \"TRX_SYS\".\"STRINGS\" ADD CONSTRAINT \"STRINGS_PK\" PRIMARY KEY ");
		oracleDDL.append("(\"STRING_KEY\", \"LANGUAGE\");\n");
		equal("Strings table, Oracle", oracle.toString(), oracleDDL.toString());

		section("TRX tables");
		Catalog trx = new Catalog();
		trx.addProvider(new CatalogProviderTrade("TRX_DAT"));
		equal("Tables of the data schema", trx.getAllTableNames("TRX_DAT").toString(),
				"[SERVERS, INSTRUMENTS, TIME_FRAMES, QUOTES, TRADING_PARAMETERS]");
		equal("None in the system schema", trx.getAllTableNames("TRX_SYS").toString(), "[]");
		Table quotes = trx.getTable("TRX_DAT", CatalogProviderTrade.QUOTES);
		QCreateTable quotesSQLServer = new QCreateTable(Fixture.SQLSERVER, quotes);
		StringBuilder quotesSQLServerDDL = new StringBuilder();
		quotesSQLServerDDL.append("CREATE TABLE [TRX_DAT].[QUOTES] (");
		quotesSQLServerDDL.append("[SERVER_ID] NVARCHAR(20) CONSTRAINT [DF_QUOTES_SERVER_ID] DEFAULT N'' NOT NULL, ");
		quotesSQLServerDDL.append("[INSTRUMENT_ID] NVARCHAR(40) CONSTRAINT [DF_QUOTES_INSTRUMENT_ID] DEFAULT N'' NOT NULL, ");
		quotesSQLServerDDL.append("[TIME_FRAME_ID] NVARCHAR(3) CONSTRAINT [DF_QUOTES_TIME_FRAME_ID] DEFAULT N'' NOT NULL, ");
		quotesSQLServerDDL.append("[BAR_TIME] DATETIME2(7) NOT NULL, ");
		quotesSQLServerDDL.append("[OPEN] FLOAT(53) CONSTRAINT [DF_QUOTES_OPEN] DEFAULT 0.0 NOT NULL, ");
		quotesSQLServerDDL.append("[HIGH] FLOAT(53) CONSTRAINT [DF_QUOTES_HIGH] DEFAULT 0.0 NOT NULL, ");
		quotesSQLServerDDL.append("[LOW] FLOAT(53) CONSTRAINT [DF_QUOTES_LOW] DEFAULT 0.0 NOT NULL, ");
		quotesSQLServerDDL.append("[CLOSE] FLOAT(53) CONSTRAINT [DF_QUOTES_CLOSE] DEFAULT 0.0 NOT NULL);\n");
		quotesSQLServerDDL.append("ALTER TABLE [TRX_DAT].[QUOTES] ADD CONSTRAINT [QUOTES_PK] PRIMARY KEY CLUSTERED ");
		quotesSQLServerDDL.append("([SERVER_ID], [INSTRUMENT_ID], [TIME_FRAME_ID], [BAR_TIME]);\n");
		equal("Quotes table, SQL Server", quotesSQLServer.toString(), quotesSQLServerDDL.toString());
		QCreateTable quotesOracle = new QCreateTable(Fixture.ORACLE, quotes);
		StringBuilder quotesOracleDDL = new StringBuilder();
		quotesOracleDDL.append("CREATE TABLE \"TRX_DAT\".\"QUOTES\" (\"SERVER_ID\" NVARCHAR2(20), ");
		quotesOracleDDL.append("\"INSTRUMENT_ID\" NVARCHAR2(40), \"TIME_FRAME_ID\" NVARCHAR2(3), ");
		quotesOracleDDL.append("\"BAR_TIME\" TIMESTAMP(7) NOT NULL, \"OPEN\" BINARY_DOUBLE DEFAULT 0.0 NOT NULL, ");
		quotesOracleDDL.append("\"HIGH\" BINARY_DOUBLE DEFAULT 0.0 NOT NULL, \"LOW\" BINARY_DOUBLE DEFAULT 0.0 NOT NULL, ");
		quotesOracleDDL.append("\"CLOSE\" BINARY_DOUBLE DEFAULT 0.0 NOT NULL);\n");
		quotesOracleDDL.append("ALTER TABLE \"TRX_DAT\".\"QUOTES\" ADD CONSTRAINT \"QUOTES_PK\" PRIMARY KEY ");
		quotesOracleDDL.append("(\"SERVER_ID\", \"INSTRUMENT_ID\", \"TIME_FRAME_ID\", \"BAR_TIME\");\n");
		equal("Quotes table, Oracle", quotesOracle.toString(), quotesOracleDDL.toString());
		Table parameters = trx.getTable("TRX_DAT", CatalogProviderTrade.TRADING_PARAMETERS);
		QCreateTable parametersSQLServer = new QCreateTable(Fixture.SQLSERVER, parameters);
		StringBuilder parametersDDL = new StringBuilder();
		parametersDDL.append("CREATE TABLE [TRX_DAT].[TRADING_PARAMETERS] (");
		parametersDDL.append("[SERVER_ID] NVARCHAR(20) CONSTRAINT [DF_TRADING_PARAMETERS_SERVER_ID] ");
		parametersDDL.append("DEFAULT N'' NOT NULL, ");
		parametersDDL.append("[INSTRUMENT_ID] NVARCHAR(40) CONSTRAINT [DF_TRADING_PARAMETERS_INSTRUMENT_ID] ");
		parametersDDL.append("DEFAULT N'' NOT NULL, ");
		parametersDDL.append("[SPREAD] FLOAT(53) CONSTRAINT [DF_TRADING_PARAMETERS_SPREAD] DEFAULT 0.0 NOT NULL, ");
		parametersDDL.append("[SLIPPAGE] FLOAT(53) CONSTRAINT [DF_TRADING_PARAMETERS_SLIPPAGE] ");
		parametersDDL.append("DEFAULT 0.0 NOT NULL, ");
		parametersDDL.append("[SWAP_LONG] FLOAT(53) CONSTRAINT [DF_TRADING_PARAMETERS_SWAP_LONG] ");
		parametersDDL.append("DEFAULT 0.0 NOT NULL, ");
		parametersDDL.append("[SWAP_SHORT] FLOAT(53) CONSTRAINT [DF_TRADING_PARAMETERS_SWAP_SHORT] ");
		parametersDDL.append("DEFAULT 0.0 NOT NULL, ");
		parametersDDL.append("[COMMISSION] FLOAT(53) CONSTRAINT [DF_TRADING_PARAMETERS_COMMISSION] ");
		parametersDDL.append("DEFAULT 0.0 NOT NULL);\n");
		parametersDDL.append("ALTER TABLE [TRX_DAT].[TRADING_PARAMETERS] ADD CONSTRAINT [TRADING_PARAMETERS_PK] ");
		parametersDDL.append("PRIMARY KEY CLUSTERED ([SERVER_ID], [INSTRUMENT_ID]);\n");
		equal("Trading parameters table, SQL Server", parametersSQLServer.toString(), parametersDDL.toString());
		Table timeFrames = trx.getTable("TRX_DAT", CatalogProviderTrade.TIME_FRAMES);
		Column unit = timeFrames.columns().get(CatalogProviderTrade.TIME_FRAMES_UNIT);
		equal("Units of the time frames", unit.getPossibleValues().keySet().toString(), "[M, H, D, W]");

		section("Strings without system tables");
		Session plain = new Session("test.plain");
		equal("The English text", plain.getString(new Text("test.plain", "Plain text")), "Plain text");
		equal("English by default", plain.getLocale().getLanguage(), "en");
		error("System tables of an unknown alias", IllegalArgumentException.class,
				() -> plain.setSystemTables("MSFX", "TRX_SYS"));
		DBEngine noProvider = new DBEngineSQLServer();
		plain.addDBEngine("MSFX", noProvider);
		error("System tables without the provider", IllegalArgumentException.class,
				() -> plain.setSystemTables("MSFX", "TRX_SYS"));

		error("A user without system tables", IllegalStateException.class, () -> plain.setUser(Session.ADMIN));

		section("Log without system tables");
		report(noProvider.getLog() == plain.getLog(), "An engine added gets the log of the session",
				String.valueOf(noProvider.getLog() == plain.getLog()), "true");
		plain.getLog().info(TestSession.class.getName(), "Written to the standard error by the test, not a failure");
		report(true, "Before the system tables, the log writes to the standard error", "no error", "no error");
		equal("INFO by default", plain.getLogLevel().name(), "INFO");

		if (database) {
			users();
			strings();
			metadataTexts();
			logs();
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
		StringBuilder id = new StringBuilder();
		id.append("test.strings.");
		id.append(language);
		Session session = new Session(id.toString());
		session.addDBEngine("MSFX", db);
		session.setSystemTables("MSFX", "TRX_SYS");
		session.setLocale(Locale.of(language));
		return session;
	}

	/**
	 * Deletes the strings of the tests, whose keys start with test., the texts
	 * of the metadata of namespace test included, test.md.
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
		String text = storedTestStrings(session, "test.%");
		return text;
	}

	/**
	 * @param session A session on the msfx database.
	 * @param pattern The LIKE pattern of the keys.
	 * @return The strings stored whose keys match the pattern, key, language
	 *         and text, ordered.
	 * @throws SQLException If a database access error occurs.
	 */
	private static String storedTestStrings(Session session, String pattern) throws SQLException {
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
		select.getWhere().cond("S.STRING_KEY LIKE ?", new Value(pattern));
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
	 * Checks the users on the msfx database: ADMIN found or created, another
	 * user with its language as the working locale, and an unknown user
	 * rejected. The test user is deleted before and after.
	 */
	private static void users() {
		section("Users in the database");
		Session session = stringsSession("en");
		DBEngine db = session.getDBEngine("MSFX");
		Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.USERS);
		try {
			deleteTestUser(db, table);
			session.setUser("admin");
			equal("ADMIN, given in lower case, found or created", session.getUserId(), "ADMIN");
			equal("Its name", session.getUser().getValue(CatalogProviderSYS.USERS_USER_NAME).getString(), "Administrator");
			equal("Its language as the working locale", session.getLocale().getLanguage(), "en");

			Value[] values = { new Value("TEST_USER"), new Value("Test user"), new Value("es") };
			Record record = new Record(table.columns(), values);
			QInsert insert = new QInsert(db);
			insert.execute(record);
			session.setUser("test_user");
			StringBuilder result = new StringBuilder();
			result.append(session.getUserId());
			result.append(" ");
			result.append(session.getLocale().getLanguage());
			equal("Another user, with its language", result.toString(), "TEST_USER es");
			error("Unknown user", IllegalArgumentException.class, () -> session.setUser("TEST_UNKNOWN"));
		} catch (SQLException exc) {
			report(false, "Users in the database", exc.getMessage(), "no error");
		} finally {
			try {
				deleteTestUser(db, table);
			} catch (SQLException exc) {
				report(false, "Test user deleted", exc.getMessage(), "no error");
			}
			session.close();
		}
	}

	/**
	 * Checks the log on the msfx database: the entries of a session written in
	 * the background and flushed when it closes, with their user, thread, a
	 * message cut to its column and a stack trace; an entry below the minimum
	 * level is not written. The entries of the test sessions are deleted
	 * before and after.
	 */
	private static void logs() {
		section("Log in the database");
		Session cleaner = stringsSession("xx");
		DBEngine db = cleaner.getDBEngine("MSFX");
		Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.LOGS);
		try {
			deleteTestLogs(db, table);
			Session session = stringsSession("en");
			session.setUser(Session.ADMIN);
			Log log = session.getLog();
			String source = TestSession.class.getName();
			log.info(source, "First entry");
			log.debug(source, "Below the minimum level");
			session.setLogLevel(Level.DEBUG);
			log.debug(source, "Debug entry");
			log.error(source, "Failed entry", new IOException("Boom"));
			log.warning(source, "x".repeat(2500));
			session.close();

			QSelect select = new QSelect(db);
			select.from(table, "L");
			for (Column column : table.columns()) {
				StringBuilder expr = new StringBuilder();
				expr.append("L.");
				expr.append(column.getName());
				select.addColumn(expr.toString(), column.getName(), column);
			}
			select.getWhere().cond("L.SESSION_ID = ?", new Value(session.getId()));
			List<String> entries = new ArrayList<>();
			for (Record record : select.readList()) {
				StringBuilder entry = new StringBuilder();
				entry.append(record.getValue(CatalogProviderSYS.LOGS_LOG_LEVEL));
				entry.append(" ");
				entry.append(record.getValue(CatalogProviderSYS.LOGS_USER_ID));
				entry.append(" ");
				entry.append(record.getValue(CatalogProviderSYS.LOGS_THREAD_NAME));
				entry.append(" ");
				String message = record.getValue(CatalogProviderSYS.LOGS_MESSAGE).getString();
				if (message.length() > 100) {
					entry.append("message of ");
					entry.append(message.length());
				} else {
					entry.append(message);
				}
				String trace = record.getValue(CatalogProviderSYS.LOGS_EXCEPTION).getString();
				if (!trace.isEmpty()) {
					entry.append(" / ");
					entry.append(trace.lines().findFirst().orElse(""));
				}
				boolean host = !record.getValue(CatalogProviderSYS.LOGS_HOST_NAME).getString().isEmpty();
				boolean id = record.getValue(CatalogProviderSYS.LOGS_LOG_ID).getString().length() == 36;
				if (!host || !id) {
					entry.append(" (host or id missing)");
				}
				entries.add(entry.toString());
			}
			Collections.sort(entries);
			equal("Entries written, in order of level and text", String.join("\n", entries),
					String.join("\n", "DEBUG ADMIN main Debug entry",
							"ERROR ADMIN main Failed entry / java.io.IOException: Boom", "INFO ADMIN main First entry",
							"WARNING ADMIN main message of 2000"));
		} catch (SQLException exc) {
			report(false, "Log in the database", exc.getMessage(), "no error");
		} finally {
			try {
				deleteTestLogs(db, table);
			} catch (SQLException exc) {
				report(false, "Test log entries deleted", exc.getMessage(), "no error");
			}
			cleaner.close();
		}
	}

	/**
	 * Deletes the log entries of the test sessions, whose identifiers start with
	 * test.
	 *
	 * @param db    The engine of the msfx database.
	 * @param table The table of the log entries.
	 * @throws SQLException If a database access error occurs.
	 */
	private static void deleteTestLogs(DBEngine db, Table table) throws SQLException {
		QDelete delete = new QDelete(db);
		delete.from(table, "L");
		delete.getWhere().cond("L.SESSION_ID LIKE ?", new Value("test.%"));
		delete.execute();
	}

	/**
	 * Deletes the test user, TEST_USER.
	 *
	 * @param db    The engine of the msfx database.
	 * @param table The table of the users.
	 * @throws SQLException If a database access error occurs.
	 */
	private static void deleteTestUser(DBEngine db, Table table) throws SQLException {
		QDelete delete = new QDelete(db);
		delete.from(table, "U");
		delete.getWhere().cond("U.USER_ID = ?", new Value("TEST_USER"));
		delete.execute();
	}

	/**
	 * Checks the localized strings on the msfx database, with test keys deleted
	 * before and after: the English text stored, the code owning it, and the
	 * languages. Each new session starts with an empty cache, so it reads what
	 * the previous ones stored.
	 */
	private static void strings() {
		section("Strings in the database");
		Session english = stringsSession("en");
		try {
			deleteTestStrings(english);

			Text defined = new Text("test.session.defined", "Defined");
			Text other = new Text("test.session.other", "Other");
			equal("The English text stored and returned", english.getString(defined), "Defined");
			equal("Again, from the cache", english.getString(defined), "Defined");
			equal("Another key", english.getString(other), "Other");

			Session fresh = stringsSession("en");
			equal("Read from the database by a new session", fresh.getString(defined), "Defined");
			Text changed = new Text("test.session.defined", "Defined again");
			equal("The code owns the English text: a changed one replaces it", fresh.getString(changed),
					"Defined again");
			fresh.close();

			DBEngine db = english.getDBEngine("MSFX");
			Table table = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
			Value[] values = { new Value("test.session.defined"), new Value("es"), new Value("Definido") };
			Record spanishRecord = new Record(table.columns(), values);
			QInsert insert = new QInsert(db);
			insert.execute(spanishRecord);
			Session spanish = stringsSession("es");
			equal("Spanish text", spanish.getString(changed), "Definido");
			equal("No Spanish text: English", spanish.getString(other), "Other");
			spanish.close();
			Session french = stringsSession("fr");
			equal("Language without texts: English", french.getString(changed), "Defined again");
			french.close();

			equal("Stored: the changed English text, the translation kept", storedTestStrings(english),
					"test.session.defined en Defined again; test.session.defined es Definido; "
							.concat("test.session.other en Other"));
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
	 * @param title The English title of the table.
	 * @return A provider of the tests, namespace test: a domain CTEST with a
	 *         label, and a table T_A with the title whose column CTEST takes its
	 *         label from the domain and has its own header.
	 */
	private static CatalogProvider textsProvider(String title) {
		Domain domain = new Domain("CTEST", Types.STRING, 10, -1);
		domain.setLabelDefault("Test code");
		Table table = new Table("T_A");
		table.setTitleDefault(title);
		Column column = new Column(domain);
		column.setHeaderDefault("Code");
		table.columns().add(column);
		CatalogProvider provider = new CatalogProvider() {
			@Override
			public String getNamespace() {
				return "test";
			}
			@Override
			public Domain getDomain(String name) {
				return "CTEST".equals(name) ? domain : null;
			}
			@Override
			public Table getTable(String schema, String name) {
				return "T_A".equals(name) ? table : null;
			}
			@Override
			public List<String> getAllDomainNames() {
				return List.of("CTEST");
			}
			@Override
			public List<String> getAllTableNames(String schema) {
				return List.of("T_A");
			}
		};
		return provider;
	}

	/**
	 * @param session A session on the msfx database.
	 * @return The texts of table T_A of the test provider: title, header and
	 *         label of its column.
	 */
	private static String textsOfTable(Session session) {
		Table table = session.getDBEngine("MSFX").getCatalog().getTable("TRX_TMP", "T_A");
		Column column = table.columns().get("CTEST");
		StringBuilder b = new StringBuilder();
		b.append(table.getTitle());
		b.append(", ");
		b.append(column.getHeader());
		b.append(", ");
		b.append(column.getLabel());
		return b.toString();
	}

	/**
	 * Checks the texts of the metadata on the msfx database, with the keys of
	 * namespace test deleted before and after: the English defaults stored with
	 * the owner first in their keys, a translation read, a change of language,
	 * and a default changed in the code replacing the stored English text.
	 */
	private static void metadataTexts() {
		section("Metadata texts in the database");
		Session english = stringsSession("en");
		english.getDBEngine("MSFX").getCatalog().addProvider(textsProvider("Table A"));
		try {
			deleteTestStrings(english);
			equal("English texts", textsOfTable(english), "Table A, Code, Test code");
			equal("English defaults stored, the label with the key of the domain",
					storedTestStrings(english, "test.md.%"),
					"test.md.domain.CTEST.label en Test code; test.md.table.T_A.column.CTEST.header en Code; "
							.concat("test.md.table.T_A.title en Table A"));

			DBEngine db = english.getDBEngine("MSFX");
			Table strings = db.getCatalog().getTable("TRX_SYS", CatalogProviderSYS.STRINGS);
			QInsert insert = new QInsert(db);
			Value[] title = { new Value("test.md.table.T_A.title"), new Value("es"), new Value("Tabla A") };
			insert.execute(new Record(strings.columns(), title));
			Value[] label = { new Value("test.md.domain.CTEST.label"), new Value("es"), new Value("Código") };
			insert.execute(new Record(strings.columns(), label));

			Session spanish = stringsSession("es");
			spanish.getDBEngine("MSFX").getCatalog().addProvider(textsProvider("Table A"));
			equal("Spanish texts, English where there is none", textsOfTable(spanish), "Tabla A, Code, Código");
			spanish.close();

			english.setLocale(Locale.of("es"));
			equal("The language changed: resolved again", textsOfTable(english), "Tabla A, Code, Código");

			Session changed = stringsSession("en");
			changed.getDBEngine("MSFX").getCatalog().addProvider(textsProvider("Table A, renamed"));
			equal("A default changed in the code", textsOfTable(changed), "Table A, renamed, Code, Test code");
			changed.close();
			equal("The English title replaced, the translation kept",
					storedTestStrings(english, "test.md.table.T_A.title"),
					"test.md.table.T_A.title en Table A, renamed; test.md.table.T_A.title es Tabla A");
		} catch (SQLException exc) {
			report(false, "Metadata texts in the database", exc.getMessage(), "no error");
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
