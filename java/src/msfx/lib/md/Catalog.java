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
package msfx.lib.md;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Catalog of the domains and tables available to an application, organized by
 * schema.
 * <p>
 * The catalog searches first in its internal maps and, if not found, in a list
 * of metadata providers, which may define the metadata in code, in database
 * tables or in text files. The definition found is kept, and the providers
 * are not asked again for it.
 * <p>
 * For a domain, the first definition returned by a provider is kept. A table
 * of a schema must be defined by only one provider: a table defined by more
 * than one is a configuration error.
 * <p>
 * Domains are global, they do not belong to a schema.
 * <p>
 * The catalog returns copies of the definitions of the providers. With a
 * {@link Localizer}, the copies get their texts in the language of the session:
 * resolved lazily, when a domain or a table is requested and its texts are not
 * in the current language, with one read per table, which also resolves the
 * domains its columns take texts from. A copy already returned is never
 * changed: a new language gives a new copy, and whoever holds the old one keeps
 * a valid definition in the previous language. Without a localizer, or before
 * it can resolve texts, the copies keep the English texts of the definitions.
 * <p>
 * The catalog may be used concurrently. Each internal map has its own lock, and
 * the providers and the localizer are asked outside the locks, so a slow
 * provider does not block the access to the definitions already kept.
 *
 * @author Miquel Sas
 */
public class Catalog {
	/**
	 * Key of a table kept in the catalog.
	 *
	 * @param schema The schema.
	 * @param name   The table name.
	 */
	private record TableKey(String schema, String name) {
	}

	/**
	 * Definition of a domain or a table by a provider.
	 *
	 * @param <T>       The type, domain or table.
	 * @param design    The definition returned by the provider, never changed.
	 * @param namespace The namespace of the provider, for the keys of the texts.
	 */
	private record Source<T>(T design, String namespace) {
	}

	/**
	 * A domain or a table kept in the catalog.
	 *
	 * @param <T>      The type, domain or table.
	 * @param source   The definition it was copied from.
	 * @param object   The copy returned by the catalog.
	 * @param language The language of its texts, or null if not resolved.
	 */
	private record Kept<T>(Source<T> source, T object, String language) {
	}

	/**
	 * Domains already returned, by name.
	 */
	private final Map<String, Kept<Domain>> domains = new HashMap<>();
	/**
	 * Lock that guards the domains.
	 */
	private final ReentrantLock lockDomains = new ReentrantLock();
	/**
	 * Tables already returned, by schema and name.
	 */
	private final Map<TableKey, Kept<Table>> tables = new HashMap<>();
	/**
	 * Lock that guards the tables.
	 */
	private final ReentrantLock lockTables = new ReentrantLock();
	/**
	 * Providers, in the order they are asked.
	 */
	private final List<CatalogProvider> providers = new ArrayList<>();
	/**
	 * Lock that guards the providers.
	 */
	private final ReentrantLock lockProviders = new ReentrantLock();
	/**
	 * Key of the database of the engine that owns the catalog, set to the
	 * tables it returns, or null for a catalog without engine.
	 */
	private volatile String databaseKey;
	/**
	 * Source of the localized texts, or null for a catalog without session.
	 */
	private volatile Localizer localizer;

	/**
	 * Constructor.
	 */
	public Catalog() {
	}

	/**
	 * Sets the key of the database of the engine that owns the catalog, once,
	 * when the engine is connected. The tables returned afterwards get it.
	 *
	 * @param databaseKey The key.
	 * @throws NullPointerException  If the key is null.
	 * @throws IllegalStateException If the key is already set.
	 */
	public void setDatabaseKey(String databaseKey) {
		Objects.requireNonNull(databaseKey, "Database key can not be null");
		if (this.databaseKey != null) {
			throw new IllegalStateException("The database key is already set");
		}
		this.databaseKey = databaseKey;
	}

	/**
	 * @return The key of the database of the engine that owns the catalog, or
	 *         null if not set.
	 */
	public String getDatabaseKey() {
		return databaseKey;
	}

	/**
	 * Sets the source of the localized texts, once, when the engine of the
	 * catalog is added to a session.
	 *
	 * @param localizer The localizer.
	 * @throws NullPointerException  If the localizer is null.
	 * @throws IllegalStateException If the localizer is already set.
	 */
	public void setLocalizer(Localizer localizer) {
		Objects.requireNonNull(localizer, "Localizer can not be null");
		if (this.localizer != null) {
			throw new IllegalStateException("The localizer is already set");
		}
		this.localizer = localizer;
	}

	/**
	 * Adds a provider, asked after the ones already added.
	 *
	 * @param provider The provider.
	 * @throws NullPointerException If the provider is null.
	 */
	public void addProvider(CatalogProvider provider) {
		Objects.requireNonNull(provider, "Provider can not be null");
		lockProviders.lock();
		try {
			providers.add(provider);
		} finally {
			lockProviders.unlock();
		}
	}

	/**
	 * Returns a domain. The definition of the first provider that defines it is
	 * copied, the copy gets its texts in the language of the session, if there
	 * is a localizer, and is kept, and the providers are not asked again for it.
	 * <p>
	 * If two threads ask at the same time for a domain not yet kept, both may
	 * ask the providers, but only the first copy kept is returned to both.
	 *
	 * @param name The domain name.
	 * @return The domain, or null if no provider defines it.
	 * @throws NullPointerException If the name is null.
	 */
	public Domain getDomain(String name) {
		Objects.requireNonNull(name, "Domain name can not be null");
		String language = getLanguage();
		Kept<Domain> kept = getKeptDomain(name);
		if (kept != null && isCurrent(kept.language(), language)) {
			return kept.object();
		}
		/* Ask and copy outside the lock, a provider may take a round trip to the database. */
		Source<Domain> source = (kept != null ? kept.source() : findDomain(name));
		if (source == null) {
			return null;
		}
		Domain domain = source.design().copy();
		String resolved = null;
		if (language != null) {
			String prefix = domainPrefix(source.namespace(), name);
			Map<String, String> defaults = new LinkedHashMap<>();
			putDomainDefaults(defaults, prefix, domain);
			Map<String, String> texts = read(language, prefix, defaults);
			if (texts != null) {
				setDomainTexts(domain, prefix, texts);
				resolved = language;
			}
		}
		Kept<Domain> candidate = new Kept<>(source, domain, resolved);
		Domain result = keep(domains, lockDomains, name, candidate);
		return result;
	}

	/**
	 * Returns a table of a schema. The definition returned by a provider is
	 * copied, the copy gets the schema, the database key, if the catalog has
	 * one, and its texts in the language of the session, if there is a
	 * localizer, and is kept, and the providers are not asked again for it.
	 * <p>
	 * The first time a table is requested, all the providers are asked, to check
	 * that only one of them defines it.
	 * <p>
	 * If two threads ask at the same time for a table not yet kept, both may ask
	 * the providers, but only the first copy kept is returned to both.
	 * <p>
	 * The foreign tables of the foreign keys are not resolved in the catalog:
	 * they remain those of the provider's design, except a foreign key to the
	 * table itself, which refers to the copy.
	 *
	 * @param schema The schema.
	 * @param name   The table name.
	 * @return The table, or null if no provider defines it.
	 * @throws NullPointerException  If the schema or the name is null.
	 * @throws IllegalStateException If more than one provider defines the table.
	 */
	public Table getTable(String schema, String name) {
		Objects.requireNonNull(schema, "Schema can not be null");
		Objects.requireNonNull(name, "Table name can not be null");
		TableKey key = new TableKey(schema, name);
		String language = getLanguage();
		Kept<Table> kept = getKeptTable(key);
		if (kept != null && isCurrent(kept.language(), language)) {
			return kept.object();
		}
		/* Ask, copy and localize outside the lock, a provider may take a round trip to the database. */
		Source<Table> source = (kept != null ? kept.source() : findTable(schema, name));
		if (source == null) {
			return null;
		}
		/* Copy, so the provider's design is not changed and each schema has its own table. */
		Table table = source.design().copy();
		table.setSchema(schema);
		String dbKey = databaseKey;
		if (dbKey != null) {
			table.setDatabaseKey(dbKey);
		}
		String resolved = null;
		if (language != null && localizeTable(table, source.namespace(), language)) {
			resolved = language;
		}
		Kept<Table> candidate = new Kept<>(source, table, resolved);
		Table result = keep(tables, lockTables, key, candidate);
		return result;
	}

	/**
	 * Returns the names of all the domains defined by the providers, in the order
	 * of the providers and without duplicates. The providers are asked on every
	 * call, since the names are not kept.
	 *
	 * @return The domain names, an unmodifiable list.
	 */
	public List<String> getAllDomainNames() {
		Set<String> names = new LinkedHashSet<>();
		for (CatalogProvider provider : getProviders()) {
			names.addAll(provider.getAllDomainNames());
		}
		return List.copyOf(names);
	}

	/**
	 * Returns the names of all the tables of a schema defined by the providers,
	 * in the order of the providers. The providers are asked on every call,
	 * since the names are not kept.
	 *
	 * @param schema The schema.
	 * @return The table names, an unmodifiable list.
	 * @throws NullPointerException  If the schema is null.
	 * @throws IllegalStateException If more than one provider defines a table.
	 */
	public List<String> getAllTableNames(String schema) {
		Objects.requireNonNull(schema, "Schema can not be null");
		Set<String> names = new LinkedHashSet<>();
		for (CatalogProvider provider : getProviders()) {
			/* A name repeated by the same provider is not a conflict. */
			for (String name : new LinkedHashSet<>(provider.getAllTableNames(schema))) {
				if (!names.add(name)) {
					StringBuilder msg = new StringBuilder();
					msg.append("Table ");
					msg.append(name);
					msg.append(" of schema ");
					msg.append(schema);
					msg.append(" is defined by more than one provider");
					throw new IllegalStateException(msg.toString());
				}
			}
		}
		return List.copyOf(names);
	}

	/**
	 * @return A copy of the providers, to ask them outside the lock.
	 */
	private List<CatalogProvider> getProviders() {
		lockProviders.lock();
		try {
			return new ArrayList<>(providers);
		} finally {
			lockProviders.unlock();
		}
	}

	/**
	 * @return The language of the session, or null if there is no localizer or
	 *         it can not resolve texts yet.
	 */
	private String getLanguage() {
		Localizer current = localizer;
		if (current == null) {
			return null;
		}
		String language = current.getLanguage();
		return language;
	}

	/**
	 * @param keptLanguage The language of the texts of a kept domain or table,
	 *                     or null if not resolved.
	 * @param language     The language of the session, or null if texts can not
	 *                     be resolved.
	 * @return Whether the kept one can be returned as it is.
	 */
	private static boolean isCurrent(String keptLanguage, String language) {
		return language == null || language.equals(keptLanguage);
	}

	/**
	 * @param name The domain name.
	 * @return The domain kept, or null.
	 */
	private Kept<Domain> getKeptDomain(String name) {
		lockDomains.lock();
		try {
			return domains.get(name);
		} finally {
			lockDomains.unlock();
		}
	}

	/**
	 * @param key The key of the table.
	 * @return The table kept, or null.
	 */
	private Kept<Table> getKeptTable(TableKey key) {
		lockTables.lock();
		try {
			return tables.get(key);
		} finally {
			lockTables.unlock();
		}
	}

	/**
	 * @param name The domain name.
	 * @return The definition of the first provider that defines the domain, or
	 *         null if none does.
	 */
	private Source<Domain> findDomain(String name) {
		for (CatalogProvider provider : getProviders()) {
			Domain design = provider.getDomain(name);
			if (design != null) {
				Source<Domain> source = new Source<>(design, provider.getNamespace());
				return source;
			}
		}
		return null;
	}

	/**
	 * @param schema The schema.
	 * @param name   The table name.
	 * @return The definition of the provider that defines the table, or null if
	 *         none does.
	 * @throws IllegalStateException If more than one provider defines the table.
	 */
	private Source<Table> findTable(String schema, String name) {
		Table design = null;
		CatalogProvider owner = null;
		for (CatalogProvider provider : getProviders()) {
			Table found = provider.getTable(schema, name);
			if (found != null) {
				if (design != null) {
					StringBuilder msg = new StringBuilder();
					msg.append("Table ");
					msg.append(name);
					msg.append(" of schema ");
					msg.append(schema);
					msg.append(" is defined by more than one provider: ");
					msg.append(owner.getClass().getName());
					msg.append(", ");
					msg.append(provider.getClass().getName());
					throw new IllegalStateException(msg.toString());
				}
				design = found;
				owner = provider;
			}
		}
		if (design == null) {
			return null;
		}
		Source<Table> source = new Source<>(design, owner.getNamespace());
		return source;
	}

	/**
	 * Keeps a domain or a table, unless another thread kept it meanwhile in the
	 * same language, or this one could not be resolved and one is already kept.
	 *
	 * @param <K>       The type of the key.
	 * @param <T>       The type, domain or table.
	 * @param map       The map of the kept ones.
	 * @param lock      The lock that guards the map.
	 * @param key       The key.
	 * @param candidate The one to keep.
	 * @return The one kept, to return.
	 */
	private static <K, T> T keep(Map<K, Kept<T>> map, ReentrantLock lock, K key, Kept<T> candidate) {
		lock.lock();
		try {
			Kept<T> current = map.get(key);
			if (current != null) {
				boolean unresolved = candidate.language() == null;
				boolean sameLanguage = Objects.equals(current.language(), candidate.language());
				if (unresolved || sameLanguage) {
					return current.object();
				}
			}
			map.put(key, candidate);
			return candidate.object();
		} finally {
			lock.unlock();
		}
	}

	/**
	 * Sets the texts of a copy of a table in the language: its own texts, read
	 * in one pass by the prefix of the table, and the texts its columns take
	 * from domains, from the domains already resolved or, for the others, read
	 * together by their keys and kept resolved.
	 *
	 * @param table     The copy of the table.
	 * @param namespace The namespace of its provider.
	 * @param language  The language.
	 * @return Whether the texts were resolved.
	 */
	private boolean localizeTable(Table table, String namespace, String language) {
		/* The domains the columns take texts from: already resolved, or to resolve now. */
		Map<String, Domain> resolvedDomains = new HashMap<>();
		Map<String, Source<Domain>> pendingDomains = new LinkedHashMap<>();
		for (Column column : table.columns()) {
			String domainName = column.getDomainName();
			if (domainName == null || !isAnyFromDomain(column)) {
				continue;
			}
			if (resolvedDomains.containsKey(domainName) || pendingDomains.containsKey(domainName)) {
				continue;
			}
			Kept<Domain> kept = getKeptDomain(domainName);
			if (kept != null && language.equals(kept.language())) {
				resolvedDomains.put(domainName, kept.object());
				continue;
			}
			Source<Domain> source = (kept != null ? kept.source() : findDomain(domainName));
			if (source != null) {
				pendingDomains.put(domainName, source);
			}
		}

		/* The texts of the table, and those of its columns not taken from a known domain. */
		String prefix = tablePrefix(namespace, table.getName());
		Map<String, String> defaults = new LinkedHashMap<>();
		putDefault(defaults, prefix, "title", table.getTitleDefault());
		putDefault(defaults, prefix, "description", table.getDescriptionDefault());
		for (Column column : table.columns()) {
			String columnPrefix = columnPrefix(prefix, column.getName());
			String domainName = column.getDomainName();
			boolean known = resolvedDomains.containsKey(domainName) || pendingDomains.containsKey(domainName);
			if (!(known && column.isHeaderFromDomain())) {
				putDefault(defaults, columnPrefix, "header", column.getHeaderDefault());
			}
			if (!(known && column.isLabelFromDomain())) {
				putDefault(defaults, columnPrefix, "label", column.getLabelDefault());
			}
			if (!(known && column.isDescriptionFromDomain())) {
				putDefault(defaults, columnPrefix, "description", column.getDescriptionDefault());
			}
		}
		Map<String, String> texts = read(language, prefix, defaults);
		if (texts == null) {
			return false;
		}

		/* The domains not yet resolved, read together by their keys. */
		if (!pendingDomains.isEmpty()) {
			Map<String, String> domainDefaults = new LinkedHashMap<>();
			for (Map.Entry<String, Source<Domain>> entry : pendingDomains.entrySet()) {
				Source<Domain> source = entry.getValue();
				String domainPrefix = domainPrefix(source.namespace(), entry.getKey());
				putDomainDefaults(domainDefaults, domainPrefix, source.design());
			}
			Map<String, String> domainTexts = read(language, null, domainDefaults);
			if (domainTexts == null) {
				return false;
			}
			for (Map.Entry<String, Source<Domain>> entry : pendingDomains.entrySet()) {
				String domainName = entry.getKey();
				Source<Domain> source = entry.getValue();
				Domain domain = source.design().copy();
				String domainPrefix = domainPrefix(source.namespace(), domainName);
				setDomainTexts(domain, domainPrefix, domainTexts);
				Kept<Domain> candidate = new Kept<>(source, domain, language);
				Domain kept = keep(domains, lockDomains, domainName, candidate);
				resolvedDomains.put(domainName, kept);
			}
		}

		/* Set the texts. */
		String title = texts.get(key(prefix, "title"));
		if (title != null) {
			table.setTitleLocale(title);
		}
		String description = texts.get(key(prefix, "description"));
		if (description != null) {
			table.setDescriptionLocale(description);
		}
		for (Column column : table.columns()) {
			String columnPrefix = columnPrefix(prefix, column.getName());
			Domain domain = resolvedDomains.get(column.getDomainName());
			setColumnTexts(column, columnPrefix, texts, domain);
		}
		return true;
	}

	/**
	 * Sets the texts of a column in the language: from the domain for the texts
	 * taken from it, otherwise from the texts read by the keys of the column.
	 *
	 * @param column       The column of the copy of the table.
	 * @param columnPrefix The prefix of the keys of the column.
	 * @param texts        The texts read, by key.
	 * @param domain       The resolved domain the column takes texts from, or
	 *                     null.
	 */
	private static void setColumnTexts(Column column, String columnPrefix, Map<String, String> texts, Domain domain) {
		String header;
		if (domain != null && column.isHeaderFromDomain()) {
			header = domain.getHeaderLocale();
		} else {
			header = texts.get(key(columnPrefix, "header"));
		}
		if (header != null) {
			column.setHeaderLocale(header);
		}
		String label;
		if (domain != null && column.isLabelFromDomain()) {
			label = domain.getLabelLocale();
		} else {
			label = texts.get(key(columnPrefix, "label"));
		}
		if (label != null) {
			column.setLabelLocale(label);
		}
		String description;
		if (domain != null && column.isDescriptionFromDomain()) {
			description = domain.getDescriptionLocale();
		} else {
			description = texts.get(key(columnPrefix, "description"));
		}
		if (description != null) {
			column.setDescriptionLocale(description);
		}
	}

	/**
	 * @param column The column.
	 * @return Whether any of its texts is taken from its domain.
	 */
	private static boolean isAnyFromDomain(Column column) {
		return column.isHeaderFromDomain() || column.isLabelFromDomain() || column.isDescriptionFromDomain();
	}

	/**
	 * Reads the texts of the keys from the localizer, without reading when there
	 * are none.
	 *
	 * @param language The language.
	 * @param prefix   The prefix shared by the keys, or null to read them by the
	 *                 exact keys.
	 * @param defaults The English defaults by key.
	 * @return The texts by key, or null if they can not be read now.
	 */
	private Map<String, String> read(String language, String prefix, Map<String, String> defaults) {
		if (defaults.isEmpty()) {
			return Map.of();
		}
		Localizer current = localizer;
		Map<String, String> texts;
		if (prefix != null) {
			texts = current.localize(language, prefix, defaults);
		} else {
			texts = current.localize(language, defaults);
		}
		return texts;
	}

	/**
	 * Puts the English defaults of the texts of a domain.
	 *
	 * @param defaults The defaults by key.
	 * @param prefix   The prefix of the keys of the domain.
	 * @param domain   The domain.
	 */
	private static void putDomainDefaults(Map<String, String> defaults, String prefix, Domain domain) {
		putDefault(defaults, prefix, "header", domain.getHeaderDefault());
		putDefault(defaults, prefix, "label", domain.getLabelDefault());
		putDefault(defaults, prefix, "description", domain.getDescriptionDefault());
	}

	/**
	 * Sets the texts of a copy of a domain in the language.
	 *
	 * @param domain The copy of the domain.
	 * @param prefix The prefix of the keys of the domain.
	 * @param texts  The texts read, by key.
	 */
	private static void setDomainTexts(Domain domain, String prefix, Map<String, String> texts) {
		String header = texts.get(key(prefix, "header"));
		if (header != null) {
			domain.setHeaderLocale(header);
		}
		String label = texts.get(key(prefix, "label"));
		if (label != null) {
			domain.setLabelLocale(label);
		}
		String description = texts.get(key(prefix, "description"));
		if (description != null) {
			domain.setDescriptionLocale(description);
		}
	}

	/**
	 * Puts the English default of a text, if it is defined.
	 *
	 * @param defaults  The defaults by key.
	 * @param prefix    The prefix of the key.
	 * @param attribute The attribute, like header.
	 * @param def       The default, or null if the text is not defined.
	 */
	private static void putDefault(Map<String, String> defaults, String prefix, String attribute, String def) {
		if (def != null) {
			defaults.put(key(prefix, attribute), def);
		}
	}

	/**
	 * @param namespace The namespace of the provider, its owner first.
	 * @param name      The table name.
	 * @return The prefix of the keys of the table, like lib.sys.md.table.LOGS.
	 */
	private static String tablePrefix(String namespace, String name) {
		StringBuilder b = new StringBuilder();
		b.append(namespace);
		b.append(".md.table.");
		b.append(name);
		b.append(".");
		return b.toString();
	}

	/**
	 * @param tablePrefix The prefix of the keys of the table.
	 * @param name        The column name.
	 * @return The prefix of the keys of the column, like
	 *         lib.sys.md.table.LOGS.column.LOG_ID.
	 */
	private static String columnPrefix(String tablePrefix, String name) {
		StringBuilder b = new StringBuilder();
		b.append(tablePrefix);
		b.append("column.");
		b.append(name);
		b.append(".");
		return b.toString();
	}

	/**
	 * @param namespace The namespace of the provider, its owner first.
	 * @param name      The domain name.
	 * @return The prefix of the keys of the domain, like
	 *         trx.cma.md.domain.CARTICLE.
	 */
	private static String domainPrefix(String namespace, String name) {
		StringBuilder b = new StringBuilder();
		b.append(namespace);
		b.append(".md.domain.");
		b.append(name);
		b.append(".");
		return b.toString();
	}

	/**
	 * @param prefix    The prefix, ending with a dot.
	 * @param attribute The attribute, like header.
	 * @return The key of the text.
	 */
	private static String key(String prefix, String attribute) {
		StringBuilder b = new StringBuilder();
		b.append(prefix);
		b.append(attribute);
		return b.toString();
	}
}
