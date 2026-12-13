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

package test.claude.md;

import static test.claude.Check.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineOracle;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.md.Catalog;
import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.DataType;
import msfx.lib.md.Domain;
import msfx.lib.md.Key;
import msfx.lib.md.Localizer;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.util.Copier;
import test.claude.Check;
import test.db.CatalogCMA;

/**
 * Tests the metadata objects themselves, built by hand on purpose: the
 * equality by value of data types, domains, columns and tables, the database
 * keys read by the adapters, the domain of a column, the lookup of a column
 * list, and keys of values. Nothing is executed: connectTo only keeps the
 * settings.
 *
 * @author Miquel Sas
 */
public class TestMetadata {

	/**
	 * Checks a boolean result.
	 *
	 * @param title    What is checked.
	 * @param result   The result.
	 * @param expected The expected result.
	 */
	private static void check(String title, boolean result, boolean expected) {
		equal(title, String.valueOf(result), String.valueOf(expected));
	}

	/**
	 * Connects an engine and returns its database key, or the error.
	 *
	 * @param db       The engine, not connected.
	 * @param cnString The connection string.
	 * @return The key, or the class and message of the error.
	 */
	private static String key(DBEngine db, String cnString) {
		try {
			db.connectTo(cnString, "user", "password");
			String key = db.getDatabaseKey();
			return key;
		} catch (RuntimeException exc) {
			StringBuilder b = new StringBuilder();
			b.append(exc.getClass().getSimpleName());
			b.append(": ");
			b.append(exc.getMessage());
			return b.toString();
		}
	}

	/**
	 * Returns an engine connected to a database of the local SQL Server, with
	 * the CMA catalog.
	 *
	 * @param database The database name.
	 * @return The engine.
	 */
	private static DBEngine engine(String database) {
		DBEngine db = new DBEngineSQLServer();
		StringBuilder cnString = new StringBuilder();
		cnString.append("localhost:1433;databaseName=");
		cnString.append(database);
		db.connectTo(cnString.toString(), "sa", "SqlPassword2026!");
		db.getCatalog().addProvider(new CatalogCMA());
		return db;
	}

	/**
	 * Describes a domain or a column: name, data type, header, label,
	 * description, possible values and default value, as its getters return
	 * them, and for a column the nullable flag and the table.
	 *
	 * @param domain The domain.
	 * @param column The column, or null to describe the domain.
	 * @return The description.
	 */
	private static String describe(Domain domain, Column column) {
		StringBuilder b = new StringBuilder();
		if (column == null) {
			b.append(domain.getName());
			b.append(" ");
			b.append(domain.getDataType());
			b.append("\nheader ");
			b.append(domain.getHeader());
			b.append(", label ");
			b.append(domain.getLabel());
			b.append(", description ");
			b.append(domain.getDescription());
			b.append("\npossible ");
			b.append(domain.getPossibleValues());
			b.append(", default ");
			b.append(domain.getDefaultValue());
			return b.toString();
		}
		b.append(column.getName());
		b.append(" ");
		b.append(column.getDataType());
		b.append("\nheader ");
		b.append(column.getHeader());
		b.append(", label ");
		b.append(column.getLabel());
		b.append(", description ");
		b.append(column.getDescription());
		b.append("\npossible ");
		b.append(column.getPossibleValues());
		b.append(", default ");
		b.append(column.getDefaultValue());
		b.append(", nullable ");
		b.append(column.isNullable());
		b.append(", table ");
		b.append(column.getTable() == null ? "none" : column.getTable().getName());
		return b.toString();
	}

	/**
	 * Checks the equality of data types, domains and columns.
	 */
	private static void equality() {
		section("Equality of data types, domains and columns");
		DataType dt1 = new DataType(Types.STRING, 10, -1);
		DataType dt2 = new DataType(Types.STRING, 10, -1);
		DataType dt3 = new DataType(Types.STRING, 20, -1);
		check("Data types: same type, length and decimals", dt1.equals(dt2) && dt1.hashCode() == dt2.hashCode(), true);
		check("Data types: another length", dt1.equals(dt3), false);

		Domain d1 = new Domain("CCOMPANY", Types.STRING, 10, -1);
		Domain d2 = new Domain("ccompany", Types.STRING, 10, -1);
		d2.setLabelDefault("Company");
		d2.setHeaderDefault("Comp");
		Domain d3 = new Domain("CCOMPANY", Types.STRING, 12, -1);
		Domain d4 = new Domain("CBUSINESS", Types.STRING, 10, -1);
		check("Domains: name ignoring case, other properties not compared, same hash",
				d1.equals(d2) && d1.hashCode() == d2.hashCode(), true);
		check("Domains: another length", d1.equals(d3), false);
		check("Domains: another name", d1.equals(d4), false);
		Domain d1Copy = new Copier().copy(d1);
		check("Domains: a copy", d1.equals(d1Copy) && d1 != d1Copy, true);

		Column c1 = new Column("QSALES", Types.DECIMAL, 16, 2);
		Column c2 = new Column("qsales", Types.DECIMAL, 16, 2);
		c2.setLabelDefault("Sales");
		Column c3 = new Column("QSALES", Types.DECIMAL, 16, 4);
		check("Columns without table: name ignoring case, label not compared, same hash",
				c1.equals(c2) && c1.hashCode() == c2.hashCode(), true);
		check("Columns: other decimals", c1.equals(c3), false);

		Table sales = new Table("SALES");
		Set<Column> set = new HashSet<>();
		set.add(c1);
		int hashBefore = c1.hashCode();
		sales.columns().add(c1);
		check("Hash code unchanged when added to a table, still found in a hash set",
				c1.hashCode() == hashBefore && set.contains(c1), true);
		check("A column in a table and one without", c1.equals(c2), false);
		Table other = new Table("SALES_OLD");
		other.columns().add(c2);
		check("Columns of two different tables", c1.equals(c2), false);

		Column c4 = new Column("QSALES", Types.DECIMAL, 16, 2);
		Column c5 = new Column("QSALES", Types.DECIMAL, 16, 2);
		Table t = new Table("T");
		t.columns().add(c4);
		Column c4Copy = new Copier().copy(c4);
		check("A copy through the Copier belongs to no table, so it differs", c4.equals(c4Copy), false);
		check("Two columns without table, same structure", c5.equals(c4Copy), true);
		Column fromDomain = new Column(c1.getDomain());
		check("Column from the domain of a column: no table", fromDomain.equals(c5) && !fromDomain.equals(c2), true);
	}

	/**
	 * Checks the database keys read by the adapters, and the equality of
	 * tables.
	 */
	private static void tables() {
		section("Database keys");
		equal("SQL Server: host, port and database", key(new DBEngineSQLServer(), "localhost:1433;databaseName=sql_cma_qlt"),
				"SQLSERVER:LOCALHOST:1433:SQL_CMA_QLT");
		equal("SQL Server: default port, property database, other options", key(new DBEngineSQLServer(),
				"dbserver;encrypt=true;database=Sales;trustServerCertificate=true"), "SQLSERVER:DBSERVER:1433:SALES");
		equal("SQL Server: named instance", key(new DBEngineSQLServer(), "host\\SQLEXPRESS:1435;databaseName=cma"),
				"SQLSERVER:HOST\\SQLEXPRESS:1435:CMA");
		String missing = key(new DBEngineSQLServer(), "localhost:1433;encrypt=false");
		check("SQL Server: no database", missing.startsWith("IllegalArgumentException"), true);
		equal("Oracle: service", key(new DBEngineOracle(), "orahost:1521/CMAPDB"), "ORACLE:ORAHOST:1521:CMAPDB");
		equal("Oracle: SID", key(new DBEngineOracle(), "orahost:1522:orcl"), "ORACLE:ORAHOST:1522:ORCL");
		equal("Oracle: // and default port", key(new DBEngineOracle(), "//orahost/cmapdb"), "ORACLE:ORAHOST:1521:CMAPDB");
		String descriptor = key(new DBEngineOracle(), "(DESCRIPTION=(ADDRESS=(HOST=orahost)))");
		check("Oracle: TNS descriptor not read", descriptor.startsWith("IllegalArgumentException"), true);
		DBEngine once = new DBEngineSQLServer();
		key(once, "localhost:1433;databaseName=a");
		String twice = key(once, "localhost:1433;databaseName=b");
		StringBuilder onceResult = new StringBuilder();
		onceResult.append(twice.startsWith("IllegalStateException") ? "second call rejected" : twice);
		onceResult.append(", ");
		onceResult.append(once.getDatabaseKey());
		onceResult.append(", catalog ");
		onceResult.append(once.getCatalog().getDatabaseKey());
		equal("connectTo once, the key kept and given to the catalog", onceResult.toString(),
				"second call rejected, SQLSERVER:LOCALHOST:1433:A, catalog SQLSERVER:LOCALHOST:1433:A");

		section("Equality of tables");
		DBEngine front = engine("sql_cma_qlt");
		DBEngine back = engine("SQL_CMA_QLT");
		DBEngine another = engine("sql_cma_prd");
		Table frontPieces = front.getCatalog().getTable(CatalogCMA.SCHEMA, "TPIECES");
		Table backPieces = back.getCatalog().getTable(CatalogCMA.SCHEMA, "TPIECES");
		Table otherPieces = another.getCatalog().getTable(CatalogCMA.SCHEMA, "TPIECES");
		Table frontUnits = front.getCatalog().getTable(CatalogCMA.SCHEMA, "UNITS");
		equal("Key set by the catalog", frontPieces.getDatabaseKey(), "SQLSERVER:LOCALHOST:1433:SQL_CMA_QLT");
		check("Same table from two engines of the same database",
				frontPieces != backPieces && frontPieces.equals(backPieces) && frontPieces.hashCode() == backPieces.hashCode(),
				true);
		check("Same table of another database", frontPieces.equals(otherPieces), false);
		check("Another table", frontPieces.equals(frontUnits), false);
		Column frontColumn = frontPieces.columns().get("CPTYPE");
		Column backColumn = backPieces.columns().get("CPTYPE");
		Column otherColumn = otherPieces.columns().get("CPTYPE");
		check("Same column through the two engines", frontColumn.equals(backColumn), true);
		check("Same column of another database", frontColumn.equals(otherColumn), false);

		Table lower = new Table("sales");
		Table upper = new Table("SALES");
		check("Tables on the fly, by name ignoring case", lower.equals(upper), true);
		Set<Table> set = new HashSet<>();
		set.add(lower);
		int hash = lower.hashCode();
		lower.setSchema("dbo");
		lower.setDatabaseKey("SQLSERVER:LOCALHOST:1433:X");
		check("Hash code unchanged after schema and key", lower.hashCode() == hash && set.contains(lower), true);
		check("With schema and key against one without", lower.equals(upper), false);
		upper.setSchema("DBO");
		upper.setDatabaseKey("SQLSERVER:LOCALHOST:1433:X");
		check("Same key, schema ignoring case", lower.equals(upper), true);
	}

	/**
	 * Checks the domain of a column and the columns created from it.
	 */
	private static void domains() {
		section("Domain of a column");
		Table articles = new Table("ARTICLES");
		Column status = new Column("CSTATUS", Types.STRING, 1, -1);
		status.setLabelDefault("Status");
		status.setPossibleValue(new Value("A"), "Active");
		status.setPossibleValue(new Value("B"), "Blocked");
		status.setDefaultValue(new Value("B"));
		articles.columns().add(status);
		Column quantity = new Column("QSALES", Types.DECIMAL, 16, 2);
		articles.columns().add(quantity);
		Column created = new Column("DCREATED", Types.DATE, -1, -1);
		created.setNullable(false);
		articles.columns().add(created);

		Domain statusDomain = status.getDomain();
		equal("Explicit values only: no header fallback, no description fallback", describe(statusDomain, null), lines(
				"CSTATUS DataType[type=STRING, length=1, decimals=-1]",
				"header null, label Status, description null",
				"possible {A=Active, B=Blocked}, default B"));
		check("The data type is shared", statusDomain.getDataType() == status.getDataType(), true);
		equal("A plain column", describe(quantity.getDomain(), null), lines(
				"QSALES DataType[type=DECIMAL, length=16, decimals=2]",
				"header null, label null, description null",
				"possible {}, default null"));
		Column createdCopy = new Column("DSTART", created.getDomain());
		equal("No nullable flag: a column from the domain is nullable as its type", describe(null, createdCopy), lines(
				"DSTART DataType[type=DATE, length=-1, decimals=-1]",
				"header DSTART, label DSTART, description DSTART",
				"possible {}, default null, nullable true, table none"));
		Column alias = new Column("CSTATE", statusDomain);
		equal("Same definition under another name, fallbacks to the new name", describe(null, alias), lines(
				"CSTATE DataType[type=STRING, length=1, decimals=-1]",
				"header CSTATE, label Status, description Status",
				"possible {A=Active, B=Blocked}, default B, nullable false, table none"));
		Domain first = status.getDomain();
		status.setHeaderDefault("St");
		Domain second = status.getDomain();
		StringBuilder headers = new StringBuilder();
		headers.append(first.getHeader());
		headers.append(", ");
		headers.append(second.getHeader());
		headers.append(", ");
		headers.append(first == second ? "same domain" : "new domain");
		equal("A new domain on each call, with the current definition", headers.toString(), "null, St, new domain");
	}

	/**
	 * Checks the texts of tables, columns and domains: the default in English,
	 * the version in the language of the session, the plain getters and their
	 * fallbacks, and the copies.
	 */
	private static void texts() {
		section("Default and language texts");
		Column code = new Column("CCODE", Types.STRING, 10, -1);
		StringBuilder empty = new StringBuilder();
		empty.append(code.getHeaderDefault());
		empty.append(", ");
		empty.append(code.getHeaderLocale());
		empty.append(", ");
		empty.append(code.getHeader());
		equal("Nothing set: specific getters null, header the name", empty.toString(), "null, null, CCODE");
		code.setHeaderDefault("Code");
		code.setLabelDefault("Article code");
		equal("Default only: the default", code.getHeader(), "Code");
		code.setHeaderLocale("Código");
		StringBuilder both = new StringBuilder();
		both.append(code.getHeader());
		both.append(", ");
		both.append(code.getHeaderDefault());
		equal("With the language version: it, the default kept", both.toString(), "Código, Code");
		equal("Description: the label as fallback", code.getDescription(), "Article code");
		code.setLabelLocale("Código del artículo");
		equal("Description: the label in the language as fallback", code.getDescription(), "Código del artículo");

		Domain domain = new Domain("CARTICLE", Types.STRING, 20, -1);
		equal("Domain without texts: null", String.valueOf(domain.getLabel()), "null");
		domain.setLabelDefault("Article");
		domain.setLabelLocale("Artículo");
		domain.setHeaderDefault("Art");
		Column fromDomain = new Column("CARTICLE_FROM", domain);
		StringBuilder copied = new StringBuilder();
		copied.append(fromDomain.getLabel());
		copied.append(", ");
		copied.append(fromDomain.getLabelDefault());
		copied.append(", ");
		copied.append(fromDomain.getHeader());
		copied.append(", ");
		copied.append(fromDomain.getHeaderLocale());
		equal("Column from a domain: both versions copied", copied.toString(), "Artículo, Article, Art, null");
		Domain back = code.getDomain();
		StringBuilder backTexts = new StringBuilder();
		backTexts.append(back.getHeaderDefault());
		backTexts.append(", ");
		backTexts.append(back.getHeaderLocale());
		backTexts.append(", ");
		backTexts.append(back.getDescription());
		equal("Domain of a column: both versions, no fallbacks", backTexts.toString(), "Code, Código, null");

		Table table = new Table("ARTICLES");
		equal("Table without title: empty", table.getTitle(), "");
		table.setTitleDefault("Articles");
		table.setDescriptionDefault("Articles sold by the companies");
		table.setTitleLocale("Artículos");
		equal("Description: the default, no language one", table.getDescription(), "Articles sold by the companies");
		Table copy = table.copy();
		StringBuilder tableTexts = new StringBuilder();
		tableTexts.append(copy.getTitle());
		tableTexts.append(", ");
		tableTexts.append(copy.getTitleDefault());
		equal("Copy of a table: both versions", tableTexts.toString(), "Artículos, Articles");
		error("A null default", NullPointerException.class, () -> table.setTitleDefault(null));
		error("A null language version", NullPointerException.class, () -> code.setHeaderLocale(null));
	}

	/**
	 * Localizer of the tests: texts of a language as the language and the
	 * default, like es:Articles, and each call recorded.
	 */
	private static class TestLocalizer implements Localizer {
		/**
		 * The language, null while texts can not be resolved.
		 */
		private String language;
		/**
		 * Whether the reads fail.
		 */
		private boolean failing;
		/**
		 * The calls, the prefix or "keys", and the keys asked.
		 */
		private final List<String> calls = new ArrayList<>();

		@Override
		public String getLanguage() {
			return language;
		}

		@Override
		public Map<String, String> localize(String language, String prefix, Map<String, String> defaults) {
			StringBuilder call = new StringBuilder();
			call.append(prefix);
			call.append(" ");
			call.append(defaults.keySet());
			calls.add(call.toString());
			return texts(language, defaults);
		}

		@Override
		public Map<String, String> localize(String language, Map<String, String> defaults) {
			StringBuilder call = new StringBuilder();
			call.append("keys ");
			call.append(defaults.keySet());
			calls.add(call.toString());
			return texts(language, defaults);
		}

		/**
		 * @param language The language.
		 * @param defaults The defaults by key.
		 * @return The texts, or null if failing.
		 */
		private Map<String, String> texts(String language, Map<String, String> defaults) {
			if (failing) {
				return null;
			}
			Map<String, String> texts = new LinkedHashMap<>();
			for (Map.Entry<String, String> entry : defaults.entrySet()) {
				StringBuilder text = new StringBuilder();
				text.append(language);
				text.append(":");
				text.append(entry.getValue());
				texts.put(entry.getKey(), text.toString());
			}
			return texts;
		}
	}

	/**
	 * Provider of the tests, namespace test: a domain CARTICLE, and tables
	 * ARTICLES and STOCK whose CARTICLE columns take texts from it, ARTICLES
	 * with its own header.
	 */
	private static class TestProvider implements CatalogProvider {
		/**
		 * The domain.
		 */
		private final Domain article = new Domain("CARTICLE", Types.STRING, 20, -1);
		/**
		 * The tables by name.
		 */
		private final Map<String, Table> tables = new LinkedHashMap<>();

		/**
		 * Defines the domain and the tables.
		 */
		TestProvider() {
			article.setHeaderDefault("Article");
			article.setLabelDefault("Article code");
			Table articles = new Table("ARTICLES");
			articles.setTitleDefault("Articles");
			Column code = new Column(article);
			code.setHeaderDefault("Code");
			articles.columns().add(code);
			Column name = new Column("DARTICLE", Types.STRING, 100, -1);
			name.setLabelDefault("Description");
			articles.columns().add(name);
			tables.put("ARTICLES", articles);
			Table stock = new Table("STOCK");
			stock.setTitleDefault("Stock");
			stock.columns().add(new Column(article));
			tables.put("STOCK", stock);
		}

		@Override
		public String getNamespace() {
			return "test";
		}

		@Override
		public Domain getDomain(String name) {
			return "CARTICLE".equals(name) ? article : null;
		}

		@Override
		public Table getTable(String schema, String name) {
			return tables.get(name);
		}

		@Override
		public List<String> getAllDomainNames() {
			return List.of("CARTICLE");
		}

		@Override
		public List<String> getAllTableNames(String schema) {
			return List.copyOf(tables.keySet());
		}
	}

	/**
	 * Checks the texts of a catalog with a localizer: keys, the texts taken from
	 * domains, laziness, copies never changed, and failures.
	 */
	private static void localizedCatalog() {
		section("Localized catalog");
		TestProvider provider = new TestProvider();
		Catalog plain = new Catalog();
		plain.addProvider(provider);
		equal("Without localizer: the English texts", plain.getTable("S", "ARTICLES").getTitle(), "Articles");

		TestLocalizer localizer = new TestLocalizer();
		Catalog catalog = new Catalog();
		catalog.addProvider(provider);
		catalog.setLocalizer(localizer);
		Table before = catalog.getTable("S", "ARTICLES");
		StringBuilder unresolved = new StringBuilder();
		unresolved.append(before.getTitle());
		unresolved.append(", ");
		unresolved.append(localizer.calls.size());
		unresolved.append(" calls");
		equal("No language yet: English, nothing read", unresolved.toString(), "Articles, 0 calls");

		localizer.language = "es";
		Table articles = catalog.getTable("S", "ARTICLES");
		equal("Reads: the table by its prefix, then the domain by its keys", String.join("\n", localizer.calls), lines(
				"test.md.table.ARTICLES. [test.md.table.ARTICLES.title, "
						.concat("test.md.table.ARTICLES.column.CARTICLE.header, ")
						.concat("test.md.table.ARTICLES.column.DARTICLE.label]"),
				"keys [test.md.domain.CARTICLE.header, test.md.domain.CARTICLE.label]"));
		Column code = articles.columns().get("CARTICLE");
		StringBuilder texts = new StringBuilder();
		texts.append(articles.getTitle());
		texts.append(", ");
		texts.append(code.getHeader());
		texts.append(", ");
		texts.append(code.getLabel());
		texts.append(", ");
		texts.append(articles.columns().get("DARTICLE").getLabel());
		equal("Own header, label from the domain", texts.toString(),
				"es:Articles, es:Code, es:Article code, es:Description");
		check("A new copy, the one returned before unchanged", before != articles && before.getTitleLocale() == null,
				true);

		localizer.calls.clear();
		check("Same language: the same table", catalog.getTable("S", "ARTICLES") == articles, true);
		Table stock = catalog.getTable("S", "STOCK");
		equal("Domain already resolved: only the table read", String.join("\n", localizer.calls),
				"test.md.table.STOCK. [test.md.table.STOCK.title]");
		equal("Its column with the texts of the domain", stock.columns().get("CARTICLE").getHeader(), "es:Article");
		Domain domain = catalog.getDomain("CARTICLE");
		StringBuilder domainTexts = new StringBuilder();
		domainTexts.append(domain.getLabel());
		domainTexts.append(", ");
		domainTexts.append(provider.article.getLabelLocale());
		equal("The domain resolved, the provider's unchanged", domainTexts.toString(), "es:Article code, null");

		localizer.calls.clear();
		localizer.language = "fr";
		localizer.failing = true;
		Table failed = catalog.getTable("S", "ARTICLES");
		check("Read failing: the table kept before", failed == articles, true);
		localizer.failing = false;
		Table french = catalog.getTable("S", "ARTICLES");
		StringBuilder retried = new StringBuilder();
		retried.append(french.getTitle());
		retried.append(", ");
		retried.append(localizer.calls.size());
		retried.append(" calls");
		equal("Failed once, then table and domain read again", retried.toString(), "fr:Articles, 3 calls");
		error("A second localizer", IllegalStateException.class, () -> catalog.setLocalizer(localizer));
	}

	/**
	 * Checks the lookup ignoring case in a column list with many columns.
	 */
	private static void columnList() {
		section("Column list with many columns");
		Table wideTable = new Table("WIDE");
		long start = System.nanoTime();
		for (int i = 1; i <= 2000; i++) {
			StringBuilder name = new StringBuilder();
			name.append("COLUMN_");
			name.append(i);
			wideTable.columns().add(new Column(name.toString(), Types.STRING, 10, -1));
		}
		boolean found = true;
		for (int i = 1; i <= 2000; i++) {
			StringBuilder name = new StringBuilder();
			name.append("column_");
			name.append(i);
			found &= wideTable.columns().getIgnoreCase(name.toString()) != null;
		}
		long millis = (System.nanoTime() - start) / 1_000_000;
		StringBuilder result = new StringBuilder();
		result.append("2000 columns added and found ignoring case in ");
		result.append(millis);
		result.append(" ms");
		report(found, "Lookup ignoring case", result.toString(), "all found");
		error("Name that differs only in case", IllegalArgumentException.class, () -> {
			wideTable.columns().add(new Column("Column_7", Types.STRING, 10, -1));
		});
	}

	/**
	 * Checks keys: equality and hash, order, a key of a record and validation.
	 */
	private static void keys() {
		section("Keys");
		Key intKey = new Key(new Value(1), new Value("A"));
		Key longKey = new Key(new Value(1L), new Value("A"));
		check("Equal values of different number types", intKey.equals(longKey), true);
		check("Same hash code", intKey.hashCode() == longKey.hashCode(), true);
		Key swapped = new Key(new Value("A"), new Value(1));
		check("Different shapes are not equal, and do not fail", intKey.equals(swapped), false);
		Key oneTwo = new Key(new Value(1), new Value(2));
		Key twoOne = new Key(new Value(2), new Value(1));
		check("The order of the values matters", oneTwo.equals(twoOne), false);

		List<Key> sorted = new ArrayList<>();
		sorted.add(new Key(new Value(2)));
		sorted.add(new Key(new Value(1), new Value(5)));
		sorted.add(new Key(new Value(1)));
		sorted.add(new Key(new Value(1), new Value(3)));
		Collections.sort(sorted);
		equal("Sorted value by value, the shorter first", sorted.toString(), "[[1], [1, 3], [1, 5], [2]]");

		Map<Key, String> map = new HashMap<>();
		map.put(intKey, "found");
		equal("Found in a hash map by an equal key", map.get(longKey), "found");

		ColumnList columns = new ColumnList();
		columns.add(new Column("CODE", Types.STRING, 10, -1));
		columns.add(new Column("NAME", Types.STRING, 40, -1));
		columns.add(new Column("YEAR", Types.INTEGER, -1, -1));
		Value[] values = { new Value("X1"), new Value("Name"), new Value(2026) };
		Record record = new Record(columns, values);
		Key recordKey = new Key(record, 2, 0);
		equal("Key of a record by indexes", recordKey.toString(), "[2026, X1]");

		error("No values", IllegalArgumentException.class, () -> new Key());
		error("A null reference", IllegalArgumentException.class, () -> new Key(new Value(1), null));
	}

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestMetadata");
		equality();
		tables();
		domains();
		texts();
		localizedCatalog();
		columnList();
		keys();
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		summary();
		System.exit(0);
	}
}
