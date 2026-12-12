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

package test.claude.db;

import static test.claude.Check.*;
import static test.claude.Fixture.*;

import java.io.IOException;
import java.io.StringReader;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import msfx.lib.db.DBConnection;
import msfx.lib.db.DBMetadata;
import msfx.lib.db.DBPreparedStatement;
import msfx.lib.db.DBResultSet;
import msfx.lib.db.DBStatement;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Catalog;
import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Column;
import msfx.lib.md.Domain;
import msfx.lib.md.Index;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.util.json.JSONObject;
import msfx.lib.util.json.JSONParser;
import test.claude.Check;
import test.db.CatalogCMA;

/**
 * Tests the database layer on the local SQL Server: the booleans and objects
 * read by {@link DBResultSet}, the booleans and objects sent by
 * {@link DBPreparedStatement}, over selects of literals that read no table;
 * and the CMA catalog against the local copy, each table selected with all its
 * columns and WHERE 1 = 0, so that the database checks every column without
 * reading rows; the schemas missing in a database; the database metadata read
 * as records; and the tables of a catalog created when missing. Only the last
 * one executes DDL, on two test tables it drops at the end. Everything needs
 * the database.
 *
 * @author Miquel Sas
 */
public class TestDB {

	/**
	 * Checks getBoolean, by index and by alias.
	 */
	private static void booleans() {
		section("Booleans read");
		String[] exprs = {
				"'Y'", "'y'", "'N'", "'n'",
				"'1'", "'0'",
				"'T'", "'t'", "'F'", "'f'",
				"CAST(1 AS BIT)", "CAST(0 AS BIT)",
				"'S'", "'2'", "''", "' '", "NULL" };
		boolean[] expected = {
				true, true, false, false,
				true, false,
				true, true, false, false,
				true, false,
				false, false, false, false, false };
		StringBuilder sql = new StringBuilder();
		sql.append("SELECT ");
		for (int i = 0; i < exprs.length; i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append(exprs[i]);
			sql.append(" AS C");
			sql.append(i + 1);
		}
		StringBuilder result = new StringBuilder();
		StringBuilder exp = new StringBuilder();
		try (DBConnection cn = SQLSERVER.getConnection();
				DBStatement st = cn.createStatement();
				DBResultSet rs = st.executeQuery(sql.toString())) {
			rs.next();
			for (int i = 0; i < exprs.length; i++) {
				StringBuilder alias = new StringBuilder();
				alias.append("C");
				alias.append(i + 1);
				boolean byIndex = rs.getBoolean(i + 1);
				boolean byAlias = rs.getBoolean(alias.toString());
				result.append(exprs[i]);
				result.append(" ");
				result.append(byIndex);
				result.append("/");
				result.append(byAlias);
				result.append("\n");
				exp.append(exprs[i]);
				exp.append(" ");
				exp.append(expected[i]);
				exp.append("/");
				exp.append(expected[i]);
				exp.append("\n");
			}
		} catch (SQLException exc) {
			result.append(exc.getMessage());
		}
		equal("Y/N, 1/0 and T/F in any case and bits read, the rest false; by index and by alias", result.toString(),
				exp.toString());

		String trueSQL = SQLSERVER.getLiteralSQL(true);
		String falseSQL = SQLSERVER.getLiteralSQL(false);
		StringBuilder roundTrip = new StringBuilder();
		roundTrip.append("SELECT ");
		roundTrip.append(trueSQL);
		roundTrip.append(" AS T, ");
		roundTrip.append(falseSQL);
		roundTrip.append(" AS F");
		StringBuilder literals = new StringBuilder();
		literals.append(trueSQL);
		literals.append("/");
		literals.append(falseSQL);
		literals.append(" read ");
		try (DBConnection cn = SQLSERVER.getConnection();
				DBStatement st = cn.createStatement();
				DBResultSet rs = st.executeQuery(roundTrip.toString())) {
			rs.next();
			literals.append(rs.getBoolean(1));
			literals.append("/");
			literals.append(rs.getBoolean(2));
		} catch (SQLException exc) {
			literals.append(exc.getMessage());
		}
		equal("Literals written and read back", literals.toString(), "'Y'/'N' read true/false");
	}

	/**
	 * Reads a value by index and its copy by alias, since a streamed column is
	 * read only once, and describes the result: the object with its keys, null,
	 * or the error and its cause.
	 *
	 * @param rs    The result set.
	 * @param index The index of the value, read from column C[index], its copy
	 *              read from column A[index].
	 * @return The description of the reads by index and by alias.
	 */
	private static String readObject(DBResultSet rs, int index) {
		StringBuilder alias = new StringBuilder();
		alias.append("A");
		alias.append(index);
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < 2; i++) {
			if (i > 0) {
				b.append("\n");
			}
			try {
				JSONObject obj = i == 0 ? rs.getObject(index) : rs.getObject(alias.toString());
				if (obj == null) {
					b.append("null");
				} else {
					b.append(obj.size());
					b.append(" keys ");
					b.append(obj.keys());
				}
			} catch (SQLException exc) {
				b.append("SQLException: ");
				b.append(exc.getMessage());
				b.append(" / cause ");
				b.append(exc.getCause() == null ? "none" : exc.getCause().getClass().getSimpleName());
			}
		}
		return b.toString();
	}

	/**
	 * Checks getObject, by index and by alias.
	 */
	private static void objects() {
		section("Objects read");
		String[] texts = {
				"N'{\"CCOMPANY\":\"LCZ\",\"QSALES\":10.5,\"ITEMS\":[1,2]}'",
				"N''",
				"NULL",
				"N'{\"CCOMPANY\":'",
				"N'[1,2]'" };
		StringBuilder sql = new StringBuilder();
		sql.append("SELECT ");
		for (int i = 0; i < texts.length; i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append("CAST(");
			sql.append(texts[i]);
			sql.append(" AS NVARCHAR(MAX)) AS C");
			sql.append(i + 1);
		}
		for (int i = 0; i < texts.length; i++) {
			sql.append(", CAST(");
			sql.append(texts[i]);
			sql.append(" AS NVARCHAR(MAX)) AS A");
			sql.append(i + 1);
		}
		try (DBConnection cn = SQLSERVER.getConnection();
				DBStatement st = cn.createStatement();
				DBResultSet rs = st.executeQuery(sql.toString())) {
			rs.next();
			String result = readObject(rs, 1);
			equal("JSON object", result, "3 keys [CCOMPANY, QSALES, ITEMS]\n3 keys [CCOMPANY, QSALES, ITEMS]");
			result = readObject(rs, 2);
			equal("Empty text: empty object", result, "0 keys []\n0 keys []");
			result = readObject(rs, 3);
			equal("Null: null", result, "null\nnull");
			result = readObject(rs, 4);
			report(result.startsWith("SQLException: The value of column 4 is not a JSON object")
					&& result.contains("SQLException: The value of column A4 is not a JSON object")
					&& result.endsWith("cause IOException"), "Malformed text: SQLException with the parse error as cause",
					result, "SQLException caused by IOException");
			result = readObject(rs, 5);
			report(result.startsWith("SQLException: The value of column 5 is not a JSON object")
					&& result.endsWith("cause IOException"), "An array: not an object", result,
					"SQLException caused by IOException");
		} catch (SQLException exc) {
			report(false, "Select", exc.getMessage(), "no error");
		}
	}

	/**
	 * Checks setBoolean, setObject and setNull, read back.
	 */
	private static void setters() {
		section("Parameters sent");
		JSONObject obj;
		try {
			StringReader source = new StringReader("{\"CCOMPANY\":\"LCZ\",\"QSALES\":10.5}");
			obj = new JSONParser().parse(source);
		} catch (IOException exc) {
			report(false, "Test object", exc.getMessage(), "parsed");
			return;
		}
		StringBuilder sql = new StringBuilder();
		sql.append("SELECT CAST(? AS VARCHAR(1)) AS BTRUE, CAST(? AS VARCHAR(1)) AS BFALSE, ");
		sql.append("CAST(? AS NVARCHAR(MAX)) AS OTEXT, CAST(? AS NVARCHAR(MAX)) AS OVALUE, ");
		sql.append("CAST(? AS NVARCHAR(MAX)) AS ONULL, CAST(? AS VARCHAR(1)) AS BNULL");
		try (DBConnection cn = SQLSERVER.getConnection();
				DBPreparedStatement ps = cn.prepareStatement(sql.toString())) {
			ps.setBoolean(1, true);
			ps.setBoolean(2, false);
			ps.setObject(3, obj);
			ps.setObject(4, obj);
			ps.setObject(5, null);
			ps.setNull(6, Types.BOOLEAN);
			try (DBResultSet rs = ps.executeQuery()) {
				rs.next();
				StringBuilder booleans = new StringBuilder();
				booleans.append(rs.getString(1));
				booleans.append("/");
				booleans.append(rs.getString(2));
				booleans.append(", read back ");
				booleans.append(rs.getBoolean("BTRUE"));
				equal("setBoolean sends Y/N", booleans.toString(), "Y/N, read back true");
				String text = rs.getString(3);
				equal("setObject sends the JSON text", text, "{\"CCOMPANY\":\"LCZ\",\"QSALES\":10.5}");
				JSONObject read = rs.getObject(4);
				equal("read back with getObject", String.valueOf(read.keys()), "[CCOMPANY, QSALES]");
				JSONObject none = rs.getObject(5);
				String bNull = rs.getString(6);
				StringBuilder nulls = new StringBuilder();
				nulls.append(none);
				nulls.append("/");
				nulls.append(bNull);
				equal("setObject(null) and setNull(BOOLEAN) send NULL", nulls.toString(), "null/null");
			}
		} catch (SQLException exc) {
			report(false, "Select", exc.getMessage(), "no error");
		}
	}

	/**
	 * Checks every table of the CMA catalog against the local copy.
	 */
	private static void catalog() {
		section("CMA catalog against the local copy");
		Catalog catalog = new Catalog();
		catalog.addProvider(new CatalogCMA());
		List<String> names = catalog.getAllTableNames(CatalogCMA.SCHEMA);
		int columns = 0;
		StringBuilder failures = new StringBuilder();
		for (String name : names) {
			try {
				Table table = catalog.getTable(CatalogCMA.SCHEMA, name);
				QSelect select = new QSelect(SQLSERVER);
				select.from(table, "T");
				for (Column column : table.columns()) {
					StringBuilder expr = new StringBuilder();
					expr.append("T.");
					expr.append(column.getName());
					select.addColumn(expr.toString(), column.getName());
				}
				select.getWhere().cond("1 = 0");
				try (DBConnection cn = SQLSERVER.getConnection();
						DBStatement st = cn.createStatement();
						DBResultSet rs = st.executeQuery(select.toString())) {
					int count = rs.getMetaData().getColumnCount();
					columns += count;
					if (count != table.columns().size()) {
						failures.append(name);
						failures.append(": ");
						failures.append(count);
						failures.append(" columns read\n");
					}
				}
			} catch (SQLException | RuntimeException exc) {
				failures.append(name);
				failures.append(": ");
				failures.append(exc.getClass().getSimpleName());
				failures.append(": ");
				failures.append(exc.getMessage());
				failures.append("\n");
			}
		}
		StringBuilder result = new StringBuilder();
		result.append(names.size());
		result.append(" tables, ");
		result.append(columns);
		result.append(" columns");
		if (!failures.isEmpty()) {
			result.append("\n");
			result.append(failures);
		}
		report(failures.isEmpty(), "Every table selected with all its columns", result.toString(), "no failures");
	}

	/**
	 * Checks {@link msfx.lib.db.DBEngine#getMissingSchemas()} on the CMA
	 * database and on the msfx database, whose TRX schemas the author created.
	 */
	private static void schemas() {
		section("Missing schemas");
		DBEngineSQLServer cma = new DBEngineSQLServer();
		cma.connectTo("localhost:1433;databaseName=sql_cma_qlt", "sa", "SqlPassword2026!");
		cma.addSchema("explmarg_qlt");
		cma.addSchema("NO_SUCH_SCHEMA");
		DBEngineSQLServer msfx = new DBEngineSQLServer();
		msfx.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		msfx.addSchema("TRX_DAT");
		msfx.addSchema("TRX_SYS");
		msfx.addSchema("TRX_TMP");
		try {
			List<String> missing = cma.getMissingSchemas();
			equal("CMA: a schema in lower case exists, an unknown one is missing", missing.toString(),
					"[NO_SUCH_SCHEMA]");
			missing = msfx.getMissingSchemas();
			equal("msfx: the TRX schemas exist", missing.toString(), "[]");
		} catch (SQLException exc) {
			report(false, "Missing schemas", exc.getMessage(), "no error");
		}
		cma.close();
		msfx.close();
	}

	/**
	 * Joins some values of records, the values of a record separated by spaces
	 * and the records by semicolons.
	 *
	 * @param records The records.
	 * @param columns The names of the columns shown.
	 * @return The text.
	 */
	private static String text(List<Record> records, String... columns) {
		StringBuilder b = new StringBuilder();
		for (Record record : records) {
			if (!b.isEmpty()) {
				b.append("; ");
			}
			for (int i = 0; i < columns.length; i++) {
				if (i > 0) {
					b.append(" ");
				}
				b.append(record.getValue(columns[i]));
			}
		}
		return b.toString();
	}

	/**
	 * Checks {@link DBMetadata} on the CMA copy, read only: the tables of the
	 * schema, and the columns and the primary key of every table of the catalog
	 * against its definition.
	 */
	private static void metadata() {
		section("Database metadata");
		Catalog catalog = new Catalog();
		catalog.addProvider(new CatalogCMA());
		DBMetadata metadata = new DBMetadata(SQLSERVER);
		try {
			List<Record> tables = metadata.getTables(CatalogCMA.SCHEMA);
			Set<String> existing = new HashSet<>();
			for (Record record : tables) {
				existing.add(record.getValue(DBMetadata.TABLE_NAME).getString().toUpperCase());
			}
			List<String> names = catalog.getAllTableNames(CatalogCMA.SCHEMA);
			int found = 0;
			for (String name : names) {
				if (existing.contains(name.toUpperCase())) {
					found++;
				}
			}
			StringBuilder result = new StringBuilder();
			result.append(tables.size());
			result.append(" tables, ");
			result.append(found);
			result.append(" of the ");
			result.append(names.size());
			result.append(" of the catalog");
			equal("Tables of the schema", result.toString(), "353 tables, 310 of the 310 of the catalog");

			StringBuilder failures = new StringBuilder();
			int columns = 0;
			int keys = 0;
			int withoutKey = 0;
			int extra = 0;
			int foreignKeys = 0;
			for (String name : names) {
				Table table = catalog.getTable(CatalogCMA.SCHEMA, name);
				List<String> expected = new ArrayList<>();
				for (Column column : table.columns()) {
					expected.add(column.getName().toUpperCase());
				}
				List<String> read = new ArrayList<>();
				int position = 0;
				for (Record record : metadata.getColumns(CatalogCMA.SCHEMA, name)) {
					position++;
					if (record.getValue(DBMetadata.ORDINAL_POSITION).getInteger() != position) {
						read.add("out of order");
					}
					String tableName = record.getValue(DBMetadata.TABLE_NAME).getString();
					if (!tableName.equalsIgnoreCase(name)) {
						StringBuilder other = new StringBuilder();
						other.append("other table ");
						other.append(tableName);
						read.add(other.toString());
					}
					read.add(record.getValue(DBMetadata.COLUMN_NAME).getString().toUpperCase());
				}
				columns += read.size();
				// The local copy may have the columns in another order than the
				// catalog, which came from the XML definitions, and columns the
				// catalog does not define: only the missing ones are failures.
				List<String> missingColumns = new ArrayList<>(expected);
				missingColumns.removeAll(read);
				List<String> extraColumns = new ArrayList<>(read);
				extraColumns.removeAll(expected);
				extra += extraColumns.size();
				if (!missingColumns.isEmpty() || extraColumns.contains("out of order")) {
					failures.append(name);
					failures.append(" columns: missing ");
					failures.append(missingColumns);
					failures.append(", read ");
					failures.append(read);
					failures.append("\n");
				}
				Index primaryKey = table.getPrimaryKey();
				if (primaryKey != null) {
					List<Record> keyRecords = new ArrayList<>(metadata.getPrimaryKey(CatalogCMA.SCHEMA, name));
					keyRecords.sort((a, b) -> a.getValue(DBMetadata.KEY_SEQ).compareTo(b.getValue(DBMetadata.KEY_SEQ)));
					List<String> keyRead = new ArrayList<>();
					for (Record record : keyRecords) {
						keyRead.add(record.getValue(DBMetadata.COLUMN_NAME).getString().toUpperCase());
					}
					List<String> keyExpected = new ArrayList<>();
					for (Column column : primaryKey.getColumns()) {
						keyExpected.add(column.getName().toUpperCase());
					}
					// Some tables of the local copy were created without their
					// primary key.
					if (keyRead.isEmpty()) {
						withoutKey++;
					} else {
						keys++;
					}
					if (!keyRead.isEmpty() && !keyRead.equals(keyExpected)) {
						failures.append(name);
						failures.append(" primary key: ");
						failures.append(keyRead);
						failures.append("\n");
					}
				}
				foreignKeys += metadata.getForeignKeys(CatalogCMA.SCHEMA, name).size();
			}
			StringBuilder all = new StringBuilder();
			all.append(columns);
			all.append(" columns, ");
			all.append(extra);
			all.append(" not in the catalog, ");
			all.append(keys);
			all.append(" primary keys as in the catalog, ");
			all.append(withoutKey);
			all.append(" missing in the copy, ");
			all.append(foreignKeys);
			all.append(" segments of foreign keys");
			if (!failures.isEmpty()) {
				all.append("\n");
				all.append(failures);
			}
			report(failures.isEmpty(), "Columns and primary keys of every table, as in the catalog", all.toString(),
					"no failures");

			List<Record> indexes = metadata.getIndexes(CatalogCMA.SCHEMA, "TPIECES");
			List<Record> pieceKey = metadata.getPrimaryKey(CatalogCMA.SCHEMA, "TPIECES");
			String keyName = pieceKey.isEmpty() ? "" : pieceKey.get(0).getValue(DBMetadata.PK_NAME).getString();
			boolean keyIndex = false;
			boolean statistics = false;
			for (Record record : indexes) {
				String indexName = record.getValue(DBMetadata.INDEX_NAME).getString();
				keyIndex |= indexName.equals(keyName);
				statistics |= indexName.isEmpty();
			}
			StringBuilder index = new StringBuilder();
			index.append(keyIndex ? "primary key index found" : "primary key index missing");
			index.append(statistics ? ", statistics rows" : ", no statistics rows");
			equal("Indexes of TPIECES", index.toString(), "primary key index found, no statistics rows");

			StringBuilder missing = new StringBuilder();
			missing.append(metadata.getTables("NO_SUCH_SCHEMA").size());
			missing.append(" ");
			missing.append(metadata.getColumns(CatalogCMA.SCHEMA, "NO_SUCH_TABLE").size());
			missing.append(" ");
			missing.append(metadata.getPrimaryKey(CatalogCMA.SCHEMA, "NO_SUCH_TABLE").size());
			missing.append(" ");
			missing.append(metadata.getIndexes(CatalogCMA.SCHEMA, "NO_SUCH_TABLE").size());
			missing.append(" ");
			missing.append(metadata.getForeignKeys(CatalogCMA.SCHEMA, "NO_SUCH_TABLE").size());
			equal("A missing schema or table gives no records", missing.toString(), "0 0 0 0 0");
		} catch (SQLException exc) {
			report(false, "Database metadata", exc.getMessage(), "no error");
		}
	}

	/**
	 * Checks {@link msfx.lib.db.DBEngine#createMissingTables()} on the CMA copy,
	 * with a catalog that defines a table that exists, TPIECES, and two test
	 * tables, created and then read with {@link DBMetadata}: their columns,
	 * primary keys, indexes, and a foreign key added between them. The test
	 * tables are dropped at the end, and before, if a failed run left them.
	 */
	private static void missingTables() {
		section("Missing tables created");
		Table parent = new Table("TMSFX_PARENT");
		parent.columns().add(new Column("ID", Types.INTEGER, -1, -1));
		parent.columns().add(new Column("NAME", Types.STRING, 20, -1));
		Index parentKey = new Index(parent);
		parentKey.addColumns("ID");
		parent.setPrimaryKey(parentKey);
		Index byName = new Index(parent);
		byName.addColumns("NAME");
		parent.addIndex(byName);
		Table child = new Table("TMSFX_CHILD");
		child.columns().add(new Column("ID", Types.INTEGER, -1, -1));
		child.columns().add(new Column("PARENT_ID", Types.INTEGER, -1, -1));
		Index childKey = new Index(child);
		childKey.addColumns("ID");
		child.setPrimaryKey(childKey);
		Table pieces = table("TPIECES");
		Map<String, Table> designs = new LinkedHashMap<>();
		designs.put("TPIECES", pieces);
		designs.put("TMSFX_PARENT", parent);
		designs.put("TMSFX_CHILD", child);
		CatalogProvider provider = new CatalogProvider() {
			@Override
			public String getNamespace() {
				return "test";
			}
			@Override
			public Domain getDomain(String name) {
				return null;
			}
			@Override
			public Table getTable(String schema, String name) {
				return designs.get(name);
			}
			@Override
			public List<String> getAllDomainNames() {
				return List.of();
			}
			@Override
			public List<String> getAllTableNames(String schema) {
				return new ArrayList<>(designs.keySet());
			}
		};
		DBEngineSQLServer cma = new DBEngineSQLServer();
		cma.connectTo("localhost:1433;databaseName=sql_cma_qlt", "sa", "SqlPassword2026!");
		cma.addSchema(CatalogCMA.SCHEMA);
		cma.getCatalog().addProvider(provider);
		DBMetadata metadata = new DBMetadata(cma);
		String schema = CatalogCMA.SCHEMA;
		try {
			dropTestTables();
			List<String> created = new ArrayList<>();
			for (Table table : cma.createMissingTables()) {
				created.add(table.getName());
			}
			equal("Missing tables created, the existing one left", created.toString(), "[TMSFX_PARENT, TMSFX_CHILD]");
			equal("Nothing missing on a second call", cma.createMissingTables().toString(), "[]");

			equal("Columns of the table created",
					text(metadata.getColumns(schema, "TMSFX_PARENT"), DBMetadata.ORDINAL_POSITION,
							DBMetadata.COLUMN_NAME, DBMetadata.TYPE_NAME, DBMetadata.COLUMN_SIZE,
							DBMetadata.DECIMAL_DIGITS, DBMetadata.NULLABLE, DBMetadata.COLUMN_DEF),
					"1 ID int 10 0 0 ((0)); 2 NAME nvarchar 20 0 0 (N'')");
			equal("Primary key", text(metadata.getPrimaryKey(schema, "TMSFX_PARENT"), DBMetadata.COLUMN_NAME,
					DBMetadata.KEY_SEQ, DBMetadata.PK_NAME), "ID 1 TMSFX_PARENT_PK");
			equal("Indexes, the primary key's included",
					text(metadata.getIndexes(schema, "TMSFX_PARENT"), DBMetadata.INDEX_NAME, DBMetadata.NON_UNIQUE,
							DBMetadata.ORDINAL_POSITION, DBMetadata.COLUMN_NAME),
					"TMSFX_PARENT_PK false 1 ID; TMSFX_PARENT_SK1 true 1 NAME");

			StringBuilder fk = new StringBuilder();
			fk.append("ALTER TABLE ");
			fk.append(schema);
			fk.append(".TMSFX_CHILD ADD CONSTRAINT TMSFX_CHILD_FK1 FOREIGN KEY (PARENT_ID) REFERENCES ");
			fk.append(schema);
			fk.append(".TMSFX_PARENT (ID)");
			execute(fk.toString());
			StringBuilder fkExpected = new StringBuilder();
			fkExpected.append(schema);
			fkExpected.append(" TMSFX_CHILD TMSFX_CHILD_FK1 1 PARENT_ID ");
			fkExpected.append(schema);
			fkExpected.append(" TMSFX_PARENT ID");
			equal("Foreign key", text(metadata.getForeignKeys(schema, "TMSFX_CHILD"), DBMetadata.FKTABLE_SCHEM,
					DBMetadata.FKTABLE_NAME, DBMetadata.FK_NAME, DBMetadata.KEY_SEQ, DBMetadata.FKCOLUMN_NAME,
					DBMetadata.PKTABLE_SCHEM, DBMetadata.PKTABLE_NAME, DBMetadata.PKCOLUMN_NAME),
					fkExpected.toString());
		} catch (SQLException exc) {
			report(false, "Missing tables created", exc.getMessage(), "no error");
		} finally {
			try {
				dropTestTables();
			} catch (SQLException exc) {
				report(false, "Test tables dropped", exc.getMessage(), "no error");
			}
			cma.close();
		}
	}

	/**
	 * Drops the test tables of {@link #missingTables()}, if they exist, the
	 * child first.
	 *
	 * @throws SQLException If a database access error occurs.
	 */
	private static void dropTestTables() throws SQLException {
		for (String name : new String[] { "TMSFX_CHILD", "TMSFX_PARENT" }) {
			StringBuilder sql = new StringBuilder();
			sql.append("DROP TABLE IF EXISTS ");
			sql.append(CatalogCMA.SCHEMA);
			sql.append(".");
			sql.append(name);
			execute(sql.toString());
		}
	}

	/**
	 * Runs the checks.
	 *
	 * @param db True to run them: they all need the local SQL Server.
	 */
	public static void run(boolean db) {
		Check.start("TestDB");
		if (!db) {
			section("Skipped: needs the database");
			return;
		}
		connect();
		booleans();
		objects();
		setters();
		catalog();
		schemas();
		metadata();
		missingTables();
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used: the checks always run on the local SQL Server.
	 */
	public static void main(String[] args) {
		run(true);
		summary();
		System.exit(0);
	}
}
