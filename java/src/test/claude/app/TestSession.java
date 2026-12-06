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
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import test.claude.Check;

/**
 * Tests {@link Session}: engines by alias, ignoring case, and closing.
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
