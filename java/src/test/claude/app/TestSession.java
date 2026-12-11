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

import msfx.lib.app.Session;
import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QCreateTable;
import msfx.lib.md.Catalog;
import msfx.lib.md.Table;
import test.claude.Check;
import test.claude.Fixture;

/**
 * Tests {@link Session}: engines by alias, ignoring case, and closing; and the
 * system tables of {@link CatalogProviderSYS}, written but not executed.
 *
 * @author Miquel Sas
 */
public class TestSession {

	/**
	 * Runs the checks.
	 */
	public static void run() {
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
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		summary();
	}
}
