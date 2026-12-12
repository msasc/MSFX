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

import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QInsert;
import msfx.lib.log.Level;
import msfx.lib.log.Log;
import msfx.lib.db.query.QSaveBatch;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.util.LazyMap;
import msfx.lib.util.function.Function;

/**
 * The information of a session of the application: the database engines it
 * works with, by alias, the working locale, and the localized strings.
 * <p>
 * A session is self-contained: it shares nothing with other sessions, not
 * even its engines, so two sessions of the same process may work with
 * different databases, like a quality and a production one.
 * <p>
 * <b>Registry.</b> Sessions are registered by identifier with
 * {@link #register(Session)} and found with {@link #get(String)}; closing a
 * session removes it. A desktop application creates its session with the
 * identifier {@link #MASTER}, and its code, the desktop components of the
 * library included, gets it with {@link #getMaster()}. A server would register
 * one session per frontend session. The registry is the only static state of
 * the library: it holds references to sessions, no information of its own.
 * <p>
 * <b>Building.</b> The engines, the system tables and the locale are set at
 * startup, before any other thread uses the session, and are not changed
 * afterwards, so the session can then be read concurrently without locks.
 * This is not validated.
 * <p>
 * <b>Localized strings.</b> The strings live in the system table
 * {@link CatalogProviderSYS#STRINGS}, of the engine and schema given with
 * {@link #setSystemTables(String, String)}, one row per key and language.
 * They are created from the code: {@link #getString(String, String)} defines
 * the English text of a key the first time it runs, and
 * {@link #getString(String)} uses the key itself as an English placeholder
 * until the default is given. The text of the working language is returned,
 * or else the English one. The database owns the texts: a default changed in
 * the code later does not change the stored text. The strings of a key are
 * read when first requested and kept, see {@link LazyMap}.
 * <p>
 * <b>User.</b> The session works for a user of the system table
 * {@link CatalogProviderSYS#USERS}, set with {@link #setUser(String)}, whose
 * language becomes the working locale. The user {@link #ADMIN} is created if
 * it is missing, so a new database can be used; access control will come
 * later.
 * <p>
 * <b>Log.</b> The session has a log, {@link #getLog()}, written to the system
 * table {@link CatalogProviderSYS#LOGS} in the background; its engines and
 * their pools write to it. Before the system tables are set its entries go to
 * the standard error.
 * <p>
 * <b>Closing.</b> When the session ends, {@link #close()} closes the engines
 * and their connection pools, and removes the session from the registry.
 *
 * @author Miquel Sas
 */
public final class Session {

	/**
	 * The language of the default texts, always present.
	 */
	public static final String ENGLISH = "en";
	/**
	 * The identifier of the session of a desktop application.
	 */
	public static final String MASTER = "MASTER";
	/**
	 * The identifier of the administrator, the user created when missing.
	 */
	public static final String ADMIN = "ADMIN";

	/**
	 * The registered sessions, by identifier.
	 */
	private static final Map<String, Session> REGISTRY = new ConcurrentHashMap<>();

	/**
	 * Registers a session under its identifier, so it can be found with
	 * {@link #get(String)}. Identifiers are compared exactly.
	 *
	 * @param session The session.
	 * @throws IllegalArgumentException If the session is null, or a session
	 *                                  with the same identifier is registered.
	 */
	public static void register(Session session) {
		if (session == null) {
			throw new IllegalArgumentException("The session is null");
		}
		Session previous = REGISTRY.putIfAbsent(session.id, session);
		if (previous != null) {
			StringBuilder msg = new StringBuilder();
			msg.append("A session with identifier ");
			msg.append(session.id);
			msg.append(" is already registered");
			throw new IllegalArgumentException(msg.toString());
		}
	}

	/**
	 * @param id The identifier.
	 * @return The registered session.
	 * @throws IllegalArgumentException If no session is registered with the
	 *                                  identifier.
	 */
	public static Session get(String id) {
		Session session = (id == null ? null : REGISTRY.get(id));
		if (session == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("No session registered with identifier ");
			msg.append(id);
			throw new IllegalArgumentException(msg.toString());
		}
		return session;
	}

	/**
	 * @return The session of the desktop application, registered with the
	 *         identifier {@link #MASTER}.
	 * @throws IllegalArgumentException If no master session is registered.
	 */
	public static Session getMaster() {
		return get(MASTER);
	}

	/**
	 * The identifier.
	 */
	private final String id;
	/**
	 * The engines, by alias in upper case, in the order they were added.
	 */
	private final Map<String, DBEngine> engines = new LinkedHashMap<>();
	/**
	 * The texts of each key by language, read when first requested.
	 */
	private final LazyMap<String, Map<String, String>, SQLException> strings;
	/**
	 * The working locale, English by default.
	 */
	private volatile Locale locale = Locale.ENGLISH;
	/**
	 * The engine of the system tables, or null while not set.
	 */
	private volatile DBEngine systemDB;
	/**
	 * The table of the localized strings, or null while not set.
	 */
	private volatile Table stringsTable;
	/**
	 * The table of the users, or null while not set.
	 */
	private volatile Table usersTable;
	/**
	 * The row of the user of the session, or null while not set.
	 */
	private volatile Record user;
	/**
	 * The table of the log entries, or null while not set.
	 */
	private volatile Table logsTable;
	/**
	 * The log of the session.
	 */
	private final SessionLog log;
	/**
	 * The localizer of the catalogs of the engines, for the texts of the
	 * metadata.
	 */
	private final SessionLocalizer localizer;

	/**
	 * Creates an empty session, not registered.
	 *
	 * @param id The identifier, {@link #MASTER} for the session of a desktop
	 *           application.
	 * @throws NullPointerException If the identifier is null.
	 */
	public Session(String id) {
		this.id = Objects.requireNonNull(id, "Identifier can not be null");
		Function.P1<String, Map<String, String>, SQLException> loader = key -> loadTexts(key);
		strings = new LazyMap<>(loader);
		log = new SessionLog(this);
		localizer = new SessionLocalizer(this);
	}

	/**
	 * Returns the log of the session. Its entries go to the system table of
	 * logs once the system tables are set, and to the standard error before.
	 * The engines of the session write to it, and it is the log to pass to the
	 * functionality that might be shared with a server.
	 *
	 * @return The log.
	 */
	public Log getLog() {
		return log;
	}

	/**
	 * @param level The minimum level written to the log, INFO by default.
	 * @throws NullPointerException If the level is null.
	 */
	public void setLogLevel(Level level) {
		log.setLevel(level);
	}

	/**
	 * @return The minimum level written to the log.
	 */
	public Level getLogLevel() {
		return log.getLevel();
	}

	/**
	 * @return The engine of the system tables, or null while not set, for the
	 *         log.
	 */
	DBEngine getSystemDB() {
		return systemDB;
	}

	/**
	 * @return The table of the log entries, or null while not set, for the
	 *         log.
	 */
	Table getLogsTable() {
		return logsTable;
	}

	/**
	 * @return The table of the localized strings, or null while not set, for
	 *         the localizer.
	 */
	Table getStringsTable() {
		return stringsTable;
	}

	/**
	 * @return The identifier.
	 */
	public String getId() {
		return id;
	}

	/**
	 * Sets the working locale. Only its language is used, like es.
	 *
	 * @param locale The locale.
	 * @throws NullPointerException If the locale is null.
	 */
	public void setLocale(Locale locale) {
		this.locale = Objects.requireNonNull(locale, "Locale can not be null");
	}

	/**
	 * @return The working locale, English by default.
	 */
	public Locale getLocale() {
		return locale;
	}

	/**
	 * Sets where the system tables of the library are: an engine of the
	 * session, whose catalog has {@link CatalogProviderSYS} installed for the
	 * schema.
	 *
	 * @param alias  The alias of the engine.
	 * @param schema The schema of the system tables.
	 * @throws IllegalArgumentException If no engine was added with the alias,
	 *                                  or its catalog has no table of strings in
	 *                                  the schema.
	 * @throws NullPointerException     If the schema is null.
	 */
	public void setSystemTables(String alias, String schema) {
		Objects.requireNonNull(schema, "Schema can not be null");
		DBEngine db = getDBEngine(alias);
		Table strings = getSystemTable(db, alias, schema, CatalogProviderSYS.STRINGS);
		Table users = getSystemTable(db, alias, schema, CatalogProviderSYS.USERS);
		Table logs = getSystemTable(db, alias, schema, CatalogProviderSYS.LOGS);
		systemDB = db;
		stringsTable = strings;
		usersTable = users;
		logsTable = logs;
	}

	/**
	 * @param db     The engine.
	 * @param alias  The alias of the engine, for the message.
	 * @param schema The schema of the system tables.
	 * @param name   The name of the system table.
	 * @return The system table, from the catalog of the engine.
	 * @throws IllegalArgumentException If the catalog has no such table in the
	 *                                  schema.
	 */
	private static Table getSystemTable(DBEngine db, String alias, String schema, String name) {
		Table table = db.getCatalog().getTable(schema, name);
		if (table == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("No table ");
			msg.append(name);
			msg.append(" in schema ");
			msg.append(schema);
			msg.append(" of engine ");
			msg.append(alias);
			msg.append(": install CatalogProviderSYS");
			throw new IllegalArgumentException(msg.toString());
		}
		return table;
	}

	/**
	 * Sets the user of the session, read from the system table of users, and
	 * its language as the working locale. The user {@link #ADMIN} is created,
	 * with the language English, if it is missing.
	 *
	 * @param userId The identifier of the user, compared in upper case.
	 * @throws NullPointerException     If the identifier is null.
	 * @throws IllegalStateException    If the system tables are not set.
	 * @throws IllegalArgumentException If the user does not exist and is not
	 *                                  ADMIN.
	 * @throws SQLException             If the user can not be read or created.
	 */
	public void setUser(String userId) throws SQLException {
		Objects.requireNonNull(userId, "User can not be null");
		DBEngine db = systemDB;
		Table table = usersTable;
		if (db == null || table == null) {
			throw new IllegalStateException("The system tables are not set");
		}
		String id = userId.toUpperCase();
		Record record = readUser(db, table, id);
		if (record == null) {
			if (!id.equals(ADMIN)) {
				StringBuilder msg = new StringBuilder();
				msg.append("Unknown user ");
				msg.append(id);
				throw new IllegalArgumentException(msg.toString());
			}
			ColumnList columns = table.columns();
			Value[] values = new Value[columns.size()];
			int idIndex = columns.indexOf(CatalogProviderSYS.USERS_USER_ID);
			values[idIndex] = new Value(ADMIN);
			int nameIndex = columns.indexOf(CatalogProviderSYS.USERS_USER_NAME);
			values[nameIndex] = new Value("Administrator");
			int languageIndex = columns.indexOf(CatalogProviderSYS.USERS_LANGUAGE);
			values[languageIndex] = new Value(ENGLISH);
			record = new Record(columns, values);
			QInsert insert = new QInsert(db);
			insert.execute(record);
		}
		user = record;
		Value languageValue = record.getValue(CatalogProviderSYS.USERS_LANGUAGE);
		String language = languageValue.getString();
		Locale userLocale = (language.isEmpty() ? Locale.ENGLISH : Locale.of(language));
		setLocale(userLocale);
	}

	/**
	 * Reads the row of a user.
	 *
	 * @param db     The engine of the system tables.
	 * @param table  The table of the users.
	 * @param userId The identifier, in upper case.
	 * @return The row, with the columns of the table, or null if the user does
	 *         not exist.
	 * @throws SQLException If the user can not be read.
	 */
	private static Record readUser(DBEngine db, Table table, String userId) throws SQLException {
		QSelect select = new QSelect(db);
		select.from(table, "U");
		for (Column column : table.columns()) {
			StringBuilder expr = new StringBuilder();
			expr.append("U.");
			expr.append(column.getName());
			select.addColumn(expr.toString(), column.getName(), column);
		}
		StringBuilder cond = new StringBuilder();
		cond.append("U.");
		cond.append(CatalogProviderSYS.USERS_USER_ID);
		cond.append(" = ?");
		Value idValue = new Value(userId);
		select.getWhere().cond(cond.toString(), idValue);
		List<Record> records = select.readList();
		if (records.isEmpty()) {
			return null;
		}
		return records.get(0);
	}

	/**
	 * @return The row of the user of the session, with the columns of the table
	 *         of users, or null if not set.
	 */
	public Record getUser() {
		return user;
	}

	/**
	 * @return The identifier of the user of the session, or null if not set.
	 */
	public String getUserId() {
		Record record = user;
		if (record == null) {
			return null;
		}
		Value value = record.getValue(CatalogProviderSYS.USERS_USER_ID);
		return value.getString();
	}

	/**
	 * Returns the text of a key in the working language, or else in English.
	 * If the key has no English text, the key itself is stored as an English
	 * placeholder, until a call with the default defines it.
	 *
	 * @param key The key, like ui.dock.detach_view.
	 * @return The text, or the key if it has no text yet, or if the strings can
	 *         not be read.
	 * @throws NullPointerException If the key is null.
	 */
	public String getString(String key) {
		return getText(key, null);
	}

	/**
	 * Returns the text of a key in the working language, or else in English.
	 * If the key has no English text, the default is stored as its English
	 * text; if its English text is the placeholder, the key itself, it is
	 * replaced by the default. Any other English text is kept.
	 *
	 * @param key The key, like ui.dock.detach_view.
	 * @param def The default English text.
	 * @return The text, or the default if the strings can not be read.
	 * @throws NullPointerException If the key or the default is null.
	 */
	public String getString(String key, String def) {
		Objects.requireNonNull(def, "Default can not be null");
		return getText(key, def);
	}

	/**
	 * Returns the text of a key, defining its English text if needed. Without
	 * system tables, or when the database fails, the default, or the key, is
	 * returned and nothing is kept, so the texts are read once the database is
	 * there; a failure is printed.
	 *
	 * @param key The key.
	 * @param def The default English text, or null.
	 * @return The text.
	 */
	private String getText(String key, String def) {
		Objects.requireNonNull(key, "Key can not be null");
		String fallback = (def != null ? def : key);
		try {
			Map<String, String> texts = strings.get(key);
			if (texts == null) {
				return fallback;
			}
			String english = texts.get(ENGLISH);
			if (english == null || isReplaced(key, def, english)) {
				Function.P1<Map<String, String>, Map<String, String>, SQLException> definer;
				definer = current -> define(key, def, current);
				texts = strings.update(key, definer);
			}
			String language = locale.getLanguage();
			String text = texts.get(language);
			if (text == null) {
				text = texts.get(ENGLISH);
			}
			return text != null ? text : fallback;
		} catch (SQLException exc) {
			StringBuilder msg = new StringBuilder();
			msg.append("The text of key ");
			msg.append(key);
			msg.append(" can not be read or stored");
			log.error(Session.class.getName(), msg.toString(), exc);
			return fallback;
		}
	}

	/**
	 * @param key     The key.
	 * @param def     The default English text, or null.
	 * @param english The current English text.
	 * @return Whether the English text is the placeholder and the default
	 *         replaces it.
	 */
	private static boolean isReplaced(String key, String def, String english) {
		return def != null && english.equals(key) && !def.equals(key);
	}

	/**
	 * Defines the English text of a key, under its lock, if it is still
	 * missing or the placeholder: stores it and returns the new texts.
	 *
	 * @param key     The key.
	 * @param def     The default English text, or null for the placeholder.
	 * @param current The current texts, by language.
	 * @return The new texts, or null if nothing changed.
	 * @throws SQLException If the text can not be stored.
	 */
	private Map<String, String> define(String key, String def, Map<String, String> current) throws SQLException {
		String english = current.get(ENGLISH);
		String text;
		if (english == null) {
			text = (def != null ? def : key);
		} else if (isReplaced(key, def, english)) {
			text = def;
		} else {
			return null;
		}
		save(key, ENGLISH, text);
		Map<String, String> texts = new HashMap<>(current);
		texts.put(ENGLISH, text);
		Map<String, String> copy = Map.copyOf(texts);
		return copy;
	}

	/**
	 * Reads the texts of a key, by language.
	 *
	 * @param key The key.
	 * @return The texts, an immutable map, empty if the key has none, or null if
	 *         the system tables are not set.
	 * @throws SQLException If the texts can not be read.
	 */
	private Map<String, String> loadTexts(String key) throws SQLException {
		DBEngine db = systemDB;
		Table table = stringsTable;
		if (db == null || table == null) {
			return null;
		}
		Column language = table.columns().get(CatalogProviderSYS.STRINGS_LANGUAGE);
		Column text = table.columns().get(CatalogProviderSYS.STRINGS_STRING_TEXT);
		QSelect select = new QSelect(db);
		select.from(table, "S");
		String languageExpr = qualify(CatalogProviderSYS.STRINGS_LANGUAGE);
		select.addColumn(languageExpr, CatalogProviderSYS.STRINGS_LANGUAGE, language);
		String textExpr = qualify(CatalogProviderSYS.STRINGS_STRING_TEXT);
		select.addColumn(textExpr, CatalogProviderSYS.STRINGS_STRING_TEXT, text);
		StringBuilder cond = new StringBuilder();
		cond.append(qualify(CatalogProviderSYS.STRINGS_STRING_KEY));
		cond.append(" = ?");
		Value keyValue = new Value(key);
		select.getWhere().cond(cond.toString(), keyValue);
		List<Record> records = select.readList();
		Map<String, String> texts = new HashMap<>();
		for (Record record : records) {
			String recordLanguage = record.getValue(0).getString();
			String recordText = record.getValue(1).getString();
			texts.put(recordLanguage, recordText);
		}
		Map<String, String> copy = Map.copyOf(texts);
		return copy;
	}

	/**
	 * @param column The name of a column of the table of strings.
	 * @return The column qualified with the alias of the table in the select,
	 *         S.
	 */
	private static String qualify(String column) {
		StringBuilder expr = new StringBuilder();
		expr.append("S.");
		expr.append(column);
		return expr.toString();
	}

	/**
	 * Stores the text of a key in a language, inserted or updated.
	 *
	 * @param key      The key.
	 * @param language The language.
	 * @param text     The text.
	 * @throws SQLException If the text can not be stored.
	 */
	private void save(String key, String language, String text) throws SQLException {
		Table table = stringsTable;
		ColumnList columns = table.columns();
		Value[] values = new Value[columns.size()];
		int keyIndex = columns.indexOf(CatalogProviderSYS.STRINGS_STRING_KEY);
		values[keyIndex] = new Value(key);
		int languageIndex = columns.indexOf(CatalogProviderSYS.STRINGS_LANGUAGE);
		values[languageIndex] = new Value(language);
		int textIndex = columns.indexOf(CatalogProviderSYS.STRINGS_STRING_TEXT);
		values[textIndex] = new Value(text);
		Record record = new Record(columns, values);
		try (QSaveBatch batch = new QSaveBatch(systemDB)) {
			batch.add(record);
		}
	}

	/**
	 * Adds a database engine, under an alias that the application uses to get
	 * it. Aliases are compared ignoring case. The engine gets the log of the
	 * session, and its catalog the localizer of the session, so its domains and
	 * tables get their texts in the working language once the system tables
	 * are set.
	 *
	 * @param alias The alias.
	 * @param db    The engine.
	 * @throws IllegalArgumentException If the alias or the engine is null, or an
	 *                                  engine with the same alias was already
	 *                                  added.
	 * @throws IllegalStateException    If the engine was already added to a
	 *                                  session.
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
		db.setLog(log);
		db.getCatalog().setLocalizer(localizer);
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
	 * Closes the session when it ends: removes it from the registry, if it is
	 * the session registered with its identifier, closes the log, which first
	 * writes the entries waiting, and closes every engine and its connection
	 * pool. Closing a closed session has no effect.
	 */
	public void close() {
		REGISTRY.remove(id, this);
		log.close();
		for (DBEngine db : engines.values()) {
			db.close();
		}
	}
}
