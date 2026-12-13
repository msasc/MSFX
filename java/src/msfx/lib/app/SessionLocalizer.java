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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.query.Logical;
import msfx.lib.db.query.QSaveBatch;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Localizer;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;

/**
 * The localizer of the catalogs of a session: reads the texts of the metadata
 * from its system table of strings, in English and in the working language,
 * and stores the English defaults of the keys that have no text or whose text
 * differs from the default: the code owns the English texts.
 * <p>
 * The texts of one table are read in one pass by the prefix of their keys.
 * The condition combines a LIKE, so the database seeks the primary key up to
 * the first wildcard, with a comparison of the start of the key, which makes
 * it exact although the names have underscores, a wildcard of LIKE. The keys of
 * several domains are read by the exact keys, in groups of
 * {@link #KEYS_PER_SELECT}.
 * <p>
 * The missing or changed English texts are stored in one batch, in the same
 * call: once per key and change in a database. A failure to store them is logged, and the defaults
 * are returned anyway; a failure to read returns null, so the catalog asks
 * again on the next request.
 *
 * @author Miquel Sas
 */
final class SessionLocalizer implements Localizer {

	/**
	 * The maximum number of keys of an IN list, the limit of Oracle.
	 */
	private static final int KEYS_PER_SELECT = 1000;

	/**
	 * The session.
	 */
	private final Session session;

	/**
	 * @param session The session.
	 */
	SessionLocalizer(Session session) {
		this.session = session;
	}

	/**
	 * @return The language of the working locale, or null while the session
	 *         has no system tables.
	 */
	@Override
	public String getLanguage() {
		if (session.getSystemDB() == null || session.getStringsTable() == null) {
			return null;
		}
		String language = session.getLocale().getLanguage();
		return language;
	}

	/**
	 * Returns the texts of the keys of one table or one domain, read in one pass
	 * by their prefix.
	 *
	 * @param language The language.
	 * @param prefix   The prefix shared by all the keys, ending with a dot.
	 * @param defaults The English defaults by key.
	 * @return The texts by key, or null if they can not be read; the failure is
	 *         logged.
	 */
	@Override
	public Map<String, String> localize(String language, String prefix, Map<String, String> defaults) {
		DBEngine db = session.getSystemDB();
		Table table = session.getStringsTable();
		try {
			QSelect select = select(db, table, language);
			StringBuilder like = new StringBuilder();
			like.append(prefix);
			like.append("%");
			select.getWhere().cond(Logical.AND, "S.STRING_KEY LIKE ?", new Value(like.toString()));
			StringBuilder left = new StringBuilder();
			left.append("LEFT(S.STRING_KEY, ");
			left.append(prefix.length());
			left.append(") = ?");
			select.getWhere().cond(Logical.AND, left.toString(), new Value(prefix));
			Map<String, Map<String, String>> stored = new HashMap<>();
			read(select, stored);
			Map<String, String> texts = resolve(db, table, language, defaults, stored);
			return texts;
		} catch (SQLException exc) {
			StringBuilder msg = new StringBuilder();
			msg.append("The texts of the keys ");
			msg.append(prefix);
			msg.append("* can not be read");
			session.getLog().error(SessionLocalizer.class.getName(), msg.toString(), exc);
			return null;
		}
	}

	/**
	 * Returns the texts of keys without a common prefix, read by the exact keys.
	 *
	 * @param language The language.
	 * @param defaults The English defaults by key.
	 * @return The texts by key, or null if they can not be read; the failure is
	 *         logged.
	 */
	@Override
	public Map<String, String> localize(String language, Map<String, String> defaults) {
		DBEngine db = session.getSystemDB();
		Table table = session.getStringsTable();
		try {
			Map<String, Map<String, String>> stored = new HashMap<>();
			List<String> keys = new ArrayList<>(defaults.keySet());
			for (int from = 0; from < keys.size(); from += KEYS_PER_SELECT) {
				int to = Math.min(from + KEYS_PER_SELECT, keys.size());
				List<String> group = keys.subList(from, to);
				Value[] values = new Value[group.size()];
				for (int i = 0; i < values.length; i++) {
					values[i] = new Value(group.get(i));
				}
				QSelect select = select(db, table, language);
				select.getWhere().in(Logical.AND, "S.STRING_KEY", values);
				read(select, stored);
			}
			Map<String, String> texts = resolve(db, table, language, defaults, stored);
			return texts;
		} catch (SQLException exc) {
			StringBuilder msg = new StringBuilder();
			msg.append("The texts of ");
			msg.append(defaults.size());
			msg.append(" keys can not be read");
			session.getLog().error(SessionLocalizer.class.getName(), msg.toString(), exc);
			return null;
		}
	}

	/**
	 * Returns a select of the key, language and text of the strings in English
	 * and in the language, to complete with the condition on the keys.
	 *
	 * @param db       The engine of the system tables.
	 * @param table    The table of strings.
	 * @param language The language.
	 * @return The select.
	 */
	private static QSelect select(DBEngine db, Table table, String language) {
		QSelect select = new QSelect(db);
		select.from(table, "S");
		ColumnList columns = table.columns();
		Column key = columns.get(CatalogProviderSYS.STRINGS_STRING_KEY);
		select.addColumn("S.STRING_KEY", CatalogProviderSYS.STRINGS_STRING_KEY, key);
		Column languageColumn = columns.get(CatalogProviderSYS.STRINGS_LANGUAGE);
		select.addColumn("S.LANGUAGE", CatalogProviderSYS.STRINGS_LANGUAGE, languageColumn);
		Column text = columns.get(CatalogProviderSYS.STRINGS_STRING_TEXT);
		select.addColumn("S.STRING_TEXT", CatalogProviderSYS.STRINGS_STRING_TEXT, text);
		Value english = new Value(Session.ENGLISH);
		if (language.equals(Session.ENGLISH)) {
			select.getWhere().in("S.LANGUAGE", english);
		} else {
			select.getWhere().in("S.LANGUAGE", english, new Value(language));
		}
		return select;
	}

	/**
	 * Reads the strings of a select into the stored texts.
	 *
	 * @param select The select of key, language and text.
	 * @param stored The texts stored, by key and language.
	 * @throws SQLException If the strings can not be read.
	 */
	private static void read(QSelect select, Map<String, Map<String, String>> stored) throws SQLException {
		List<Record> records = select.readList();
		for (Record record : records) {
			String key = record.getValue(0).getString();
			String language = record.getValue(1).getString();
			String text = record.getValue(2).getString();
			Map<String, String> texts = stored.computeIfAbsent(key, k -> new HashMap<>());
			texts.put(language, text);
		}
	}

	/**
	 * Resolves the text of each key: in the language, else in English. The code
	 * owns the English texts: a key without one, or whose stored one differs
	 * from its default, gets its default, stored in one batch; a changed one is
	 * logged, since its translations may no longer match it.
	 *
	 * @param db       The engine of the system tables.
	 * @param table    The table of strings.
	 * @param language The language.
	 * @param defaults The English defaults by key.
	 * @param stored   The texts stored, by key and language.
	 * @return The texts by key.
	 */
	private Map<String, String> resolve(DBEngine db, Table table, String language, Map<String, String> defaults,
			Map<String, Map<String, String>> stored) {
		Map<String, String> texts = new HashMap<>();
		List<Record> missing = new ArrayList<>();
		for (Map.Entry<String, String> entry : defaults.entrySet()) {
			String key = entry.getKey();
			String def = entry.getValue();
			Map<String, String> languages = stored.getOrDefault(key, Map.of());
			String english = languages.get(Session.ENGLISH);
			if (!def.equals(english)) {
				if (english != null) {
					Session.logChanged(session.getLog(), key, english, def);
				}
				english = def;
				Record record = record(table, key, english);
				missing.add(record);
			}
			String text = languages.get(language);
			if (text == null || language.equals(Session.ENGLISH)) {
				text = english;
			}
			texts.put(key, text);
		}
		save(db, missing);
		return texts;
	}

	/**
	 * @param table The table of strings.
	 * @param key   The key.
	 * @param text  The English text.
	 * @return The record of the English text of the key.
	 */
	private static Record record(Table table, String key, String text) {
		ColumnList columns = table.columns();
		Value[] values = new Value[columns.size()];
		int keyIndex = columns.indexOf(CatalogProviderSYS.STRINGS_STRING_KEY);
		values[keyIndex] = new Value(key);
		int languageIndex = columns.indexOf(CatalogProviderSYS.STRINGS_LANGUAGE);
		values[languageIndex] = new Value(Session.ENGLISH);
		int textIndex = columns.indexOf(CatalogProviderSYS.STRINGS_STRING_TEXT);
		values[textIndex] = new Value(text);
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * Stores the missing English texts in one batch. A failure is logged: the
	 * texts are stored again by the next read that misses them.
	 *
	 * @param db      The engine of the system tables.
	 * @param missing The records of the missing English texts.
	 */
	private void save(DBEngine db, List<Record> missing) {
		if (missing.isEmpty()) {
			return;
		}
		try (QSaveBatch batch = new QSaveBatch(db)) {
			for (Record record : missing) {
				batch.add(record);
			}
		} catch (SQLException exc) {
			StringBuilder msg = new StringBuilder();
			msg.append(missing.size());
			msg.append(" English texts can not be stored");
			session.getLog().error(SessionLocalizer.class.getName(), msg.toString(), exc);
		}
	}
}
