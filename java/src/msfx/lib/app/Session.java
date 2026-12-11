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
package msfx.lib.app;

import java.util.LinkedHashMap;
import java.util.Map;

import msfx.lib.db.DBEngine;

/**
 * The information of a session of the application: for now, the database
 * engines it works with, by alias.
 * <p>
 * A desktop application has a single session: it creates it and installs it
 * once, when it starts, with {@link #install(Session)}, and the desktop
 * components of the library get it with {@link #getSession()}. A web
 * application would keep one per connection, in the session of the web
 * server, and install none.
 * <p>
 * <b>Building.</b> The engines are added at startup, before any other thread
 * uses the session, and are not changed afterwards, so the session can then
 * be read concurrently without locks. This is not validated.
 * <p>
 * <b>Closing.</b> When the application ends, {@link #close()} closes the
 * engines and their connection pools.
 *
 * @author Miquel Sas
 */
public class Session {

	/**
	 * The session of the desktop application, installed once when it starts,
	 * or null.
	 */
	private static volatile Session session;

	/**
	 * Installs the single session of a desktop application, once, when it
	 * starts.
	 *
	 * @param session The session.
	 * @throws IllegalArgumentException If the session is null.
	 * @throws IllegalStateException    If a session is already installed.
	 */
	public static synchronized void install(Session session) {
		if (session == null) {
			throw new IllegalArgumentException("The session is null");
		}
		if (Session.session != null) {
			throw new IllegalStateException("A session is already installed");
		}
		Session.session = session;
	}

	/**
	 * @return The session installed by the desktop application.
	 * @throws IllegalStateException If no session is installed.
	 */
	public static Session getSession() {
		Session installed = session;
		if (installed == null) {
			throw new IllegalStateException("No session installed");
		}
		return installed;
	}

	/**
	 * The engines, by alias in upper case, in the order they were added.
	 */
	private final Map<String, DBEngine> engines = new LinkedHashMap<>();

	/**
	 * Creates an empty session.
	 */
	public Session() {
	}

	/**
	 * Adds a database engine, under an alias that the application uses to get
	 * it. Aliases are compared ignoring case.
	 *
	 * @param alias The alias.
	 * @param db    The engine.
	 * @throws IllegalArgumentException If the alias or the engine is null, or an
	 *                                  engine with the same alias was already
	 *                                  added.
	 */
	public void addDBEngine(String alias, DBEngine db) {
		if (alias == null) {
			throw new IllegalArgumentException("The alias of the engine is null");
		}
		if (db == null) {
			throw new IllegalArgumentException("The engine is null");
		}
		String key = alias.toUpperCase();
		if (engines.containsKey(key)) {
			StringBuilder msg = new StringBuilder();
			msg.append("Duplicate engine alias ");
			msg.append(alias);
			throw new IllegalArgumentException(msg.toString());
		}
		engines.put(key, db);
	}

	/**
	 * Returns the engine of an alias, compared ignoring case.
	 *
	 * @param alias The alias.
	 * @return The engine.
	 * @throws IllegalArgumentException If no engine was added with the alias.
	 */
	public DBEngine getDBEngine(String alias) {
		String key = alias.toUpperCase();
		DBEngine db = engines.get(key);
		if (db == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("No engine with alias ");
			msg.append(alias);
			throw new IllegalArgumentException(msg.toString());
		}
		return db;
	}

	/**
	 * Closes the session when the application ends: closes every engine and its
	 * connection pool. Closing a closed session has no effect.
	 */
	public void close() {
		for (DBEngine db : engines.values()) {
			db.close();
		}
	}
}
