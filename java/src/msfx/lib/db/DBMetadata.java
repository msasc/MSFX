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
package msfx.lib.db;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Types;
import msfx.lib.md.Value;

/**
 * Reads the metadata of the database of an engine, through
 * {@link DatabaseMetaData}, as records: the tables of a schema, and the
 * columns, the primary key, the indexes and the foreign keys of a table.
 * <p>
 * Each kind of information has a fixed list of columns, the standard JDBC
 * columns that describe what the md objects define, with their JDBC names and
 * fixed types, so the records are the same on every database. The columns
 * each driver adds are left out. Following the md rules, a null string is
 * read as an empty string and a null number as zero.
 * <p>
 * The records keep the structure of the JDBC rows: one per column of a key or
 * an index, one per segment of a foreign key, in the order the driver returns
 * them. Building md objects from them is left to the caller.
 * <p>
 * Names are exact, not patterns, and must be given as the database stores
 * them: in upper case in Oracle when they were not quoted. Each call takes its
 * own pooled connection.
 *
 * @author Miquel Sas
 */
public class DBMetadata {

	/** Schema of a table. */
	public static final String TABLE_SCHEM = "TABLE_SCHEM";
	/** Name of a table. */
	public static final String TABLE_NAME = "TABLE_NAME";
	/** Type of a table, always TABLE for now. */
	public static final String TABLE_TYPE = "TABLE_TYPE";
	/** Name of a column. */
	public static final String COLUMN_NAME = "COLUMN_NAME";
	/** Position of a column in its table or index, from 1. */
	public static final String ORDINAL_POSITION = "ORDINAL_POSITION";
	/** Type of a column, a constant of {@link java.sql.Types}. */
	public static final String DATA_TYPE = "DATA_TYPE";
	/** Type of a column, as the database names it. */
	public static final String TYPE_NAME = "TYPE_NAME";
	/** Length of a string or binary column, precision of a number. */
	public static final String COLUMN_SIZE = "COLUMN_SIZE";
	/** Decimals of a number, zero when not applicable. */
	public static final String DECIMAL_DIGITS = "DECIMAL_DIGITS";
	/** Whether a column accepts nulls: 0 no, 1 yes, 2 unknown. */
	public static final String NULLABLE = "NULLABLE";
	/** Default value of a column, as the database writes it, or empty. */
	public static final String COLUMN_DEF = "COLUMN_DEF";
	/** Position of a column in a primary or foreign key, from 1. */
	public static final String KEY_SEQ = "KEY_SEQ";
	/** Name of a primary key. */
	public static final String PK_NAME = "PK_NAME";
	/** Name of an index. */
	public static final String INDEX_NAME = "INDEX_NAME";
	/** Whether an index accepts repeated values. */
	public static final String NON_UNIQUE = "NON_UNIQUE";
	/** Schema of the local table of a foreign key. */
	public static final String FKTABLE_SCHEM = "FKTABLE_SCHEM";
	/** Name of the local table of a foreign key. */
	public static final String FKTABLE_NAME = "FKTABLE_NAME";
	/** Name of a foreign key, that groups its segments. */
	public static final String FK_NAME = "FK_NAME";
	/** Local column of a segment of a foreign key. */
	public static final String FKCOLUMN_NAME = "FKCOLUMN_NAME";
	/** Schema of the foreign table of a foreign key. */
	public static final String PKTABLE_SCHEM = "PKTABLE_SCHEM";
	/** Name of the foreign table of a foreign key. */
	public static final String PKTABLE_NAME = "PKTABLE_NAME";
	/** Foreign column of a segment of a foreign key. */
	public static final String PKCOLUMN_NAME = "PKCOLUMN_NAME";

	/**
	 * Column of the index rows that tells the statistics rows apart, which are
	 * not indexes and are skipped.
	 */
	private static final String TYPE = "TYPE";

	/**
	 * The engine.
	 */
	private final DBEngine db;
	/**
	 * Columns of the records of the tables.
	 */
	private final ColumnList tableColumns = new ColumnList();
	/**
	 * Columns of the records of the columns of a table.
	 */
	private final ColumnList columnColumns = new ColumnList();
	/**
	 * Columns of the records of a primary key.
	 */
	private final ColumnList primaryKeyColumns = new ColumnList();
	/**
	 * Columns of the records of the indexes.
	 */
	private final ColumnList indexColumns = new ColumnList();
	/**
	 * Columns of the records of the foreign keys.
	 */
	private final ColumnList foreignKeyColumns = new ColumnList();

	/**
	 * @param db The engine, whose database is read.
	 * @throws NullPointerException If the engine is null.
	 */
	public DBMetadata(DBEngine db) {
		this.db = Objects.requireNonNull(db, "Engine can not be null");

		addColumn(tableColumns, TABLE_SCHEM, Types.STRING);
		addColumn(tableColumns, TABLE_NAME, Types.STRING);
		addColumn(tableColumns, TABLE_TYPE, Types.STRING);

		addColumn(columnColumns, TABLE_SCHEM, Types.STRING);
		addColumn(columnColumns, TABLE_NAME, Types.STRING);
		addColumn(columnColumns, COLUMN_NAME, Types.STRING);
		addColumn(columnColumns, ORDINAL_POSITION, Types.INTEGER);
		addColumn(columnColumns, DATA_TYPE, Types.INTEGER);
		addColumn(columnColumns, TYPE_NAME, Types.STRING);
		addColumn(columnColumns, COLUMN_SIZE, Types.INTEGER);
		addColumn(columnColumns, DECIMAL_DIGITS, Types.INTEGER);
		addColumn(columnColumns, NULLABLE, Types.INTEGER);
		addColumn(columnColumns, COLUMN_DEF, Types.STRING);

		addColumn(primaryKeyColumns, TABLE_SCHEM, Types.STRING);
		addColumn(primaryKeyColumns, TABLE_NAME, Types.STRING);
		addColumn(primaryKeyColumns, COLUMN_NAME, Types.STRING);
		addColumn(primaryKeyColumns, KEY_SEQ, Types.INTEGER);
		addColumn(primaryKeyColumns, PK_NAME, Types.STRING);

		addColumn(indexColumns, TABLE_SCHEM, Types.STRING);
		addColumn(indexColumns, TABLE_NAME, Types.STRING);
		addColumn(indexColumns, INDEX_NAME, Types.STRING);
		addColumn(indexColumns, NON_UNIQUE, Types.BOOLEAN);
		addColumn(indexColumns, ORDINAL_POSITION, Types.INTEGER);
		addColumn(indexColumns, COLUMN_NAME, Types.STRING);

		addColumn(foreignKeyColumns, FKTABLE_SCHEM, Types.STRING);
		addColumn(foreignKeyColumns, FKTABLE_NAME, Types.STRING);
		addColumn(foreignKeyColumns, FK_NAME, Types.STRING);
		addColumn(foreignKeyColumns, KEY_SEQ, Types.INTEGER);
		addColumn(foreignKeyColumns, FKCOLUMN_NAME, Types.STRING);
		addColumn(foreignKeyColumns, PKTABLE_SCHEM, Types.STRING);
		addColumn(foreignKeyColumns, PKTABLE_NAME, Types.STRING);
		addColumn(foreignKeyColumns, PKCOLUMN_NAME, Types.STRING);
	}

	/**
	 * Returns the tables of a schema, one record each with {@link #TABLE_SCHEM},
	 * {@link #TABLE_NAME} and {@link #TABLE_TYPE}. Views are not included.
	 *
	 * @param schema The schema.
	 * @return The records, empty if the schema has no tables or does not exist.
	 * @throws SQLException If a database access error occurs.
	 */
	public List<Record> getTables(String schema) throws SQLException {
		Objects.requireNonNull(schema, "Schema can not be null");
		try (DBConnection cn = db.getConnection()) {
			DatabaseMetaData md = cn.getMetaData();
			String escape = md.getSearchStringEscape();
			String schemaPattern = escape(schema, escape);
			String[] types = { "TABLE" };
			try (ResultSet rs = md.getTables(null, schemaPattern, "%", types)) {
				List<Record> records = read(rs, tableColumns, false);
				return records;
			}
		}
	}

	/**
	 * Returns the columns of a table, one record each, in their order, with
	 * {@link #TABLE_SCHEM}, {@link #TABLE_NAME}, {@link #COLUMN_NAME},
	 * {@link #ORDINAL_POSITION}, {@link #DATA_TYPE}, {@link #TYPE_NAME},
	 * {@link #COLUMN_SIZE}, {@link #DECIMAL_DIGITS}, {@link #NULLABLE} and
	 * {@link #COLUMN_DEF}.
	 *
	 * @param schema The schema.
	 * @param table  The name of the table.
	 * @return The records, empty if the table does not exist.
	 * @throws SQLException If a database access error occurs.
	 */
	public List<Record> getColumns(String schema, String table) throws SQLException {
		Objects.requireNonNull(schema, "Schema can not be null");
		Objects.requireNonNull(table, "Table can not be null");
		try (DBConnection cn = db.getConnection()) {
			DatabaseMetaData md = cn.getMetaData();
			String escape = md.getSearchStringEscape();
			String schemaPattern = escape(schema, escape);
			String tablePattern = escape(table, escape);
			try (ResultSet rs = md.getColumns(null, schemaPattern, tablePattern, "%")) {
				List<Record> records = read(rs, columnColumns, false);
				return records;
			}
		}
	}

	/**
	 * Returns the primary key of a table, one record per column with
	 * {@link #TABLE_SCHEM}, {@link #TABLE_NAME}, {@link #COLUMN_NAME},
	 * {@link #KEY_SEQ} and {@link #PK_NAME}. JDBC orders them by column name,
	 * so the order of the key is given by {@link #KEY_SEQ}.
	 *
	 * @param schema The schema.
	 * @param table  The name of the table.
	 * @return The records, empty if the table has no primary key or does not
	 *         exist.
	 * @throws SQLException If a database access error occurs.
	 */
	public List<Record> getPrimaryKey(String schema, String table) throws SQLException {
		Objects.requireNonNull(schema, "Schema can not be null");
		Objects.requireNonNull(table, "Table can not be null");
		try (DBConnection cn = db.getConnection()) {
			DatabaseMetaData md = cn.getMetaData();
			try (ResultSet rs = md.getPrimaryKeys(null, schema, table)) {
				List<Record> records = read(rs, primaryKeyColumns, false);
				return records;
			}
		}
	}

	/**
	 * Returns the indexes of a table, the one of the primary key included, one
	 * record per column of each index with {@link #TABLE_SCHEM},
	 * {@link #TABLE_NAME}, {@link #INDEX_NAME}, {@link #NON_UNIQUE},
	 * {@link #ORDINAL_POSITION} and {@link #COLUMN_NAME}. The statistics rows
	 * of JDBC, which are not indexes, are left out, and no statistics are
	 * computed.
	 *
	 * @param schema The schema.
	 * @param table  The name of the table.
	 * @return The records, empty if the table has no indexes or does not exist.
	 * @throws SQLException If a database access error occurs.
	 */
	public List<Record> getIndexes(String schema, String table) throws SQLException {
		Objects.requireNonNull(schema, "Schema can not be null");
		Objects.requireNonNull(table, "Table can not be null");
		try (DBConnection cn = db.getConnection()) {
			DatabaseMetaData md = cn.getMetaData();
			try (ResultSet rs = md.getIndexInfo(null, schema, table, false, true)) {
				List<Record> records = read(rs, indexColumns, true);
				return records;
			}
		}
	}

	/**
	 * Returns the foreign keys of a table, those where it is the local table,
	 * one record per segment with {@link #FKTABLE_SCHEM}, {@link #FKTABLE_NAME},
	 * {@link #FK_NAME}, {@link #KEY_SEQ}, {@link #FKCOLUMN_NAME},
	 * {@link #PKTABLE_SCHEM}, {@link #PKTABLE_NAME} and {@link #PKCOLUMN_NAME}.
	 *
	 * @param schema The schema.
	 * @param table  The name of the table.
	 * @return The records, empty if the table has no foreign keys or does not
	 *         exist.
	 * @throws SQLException If a database access error occurs.
	 */
	public List<Record> getForeignKeys(String schema, String table) throws SQLException {
		Objects.requireNonNull(schema, "Schema can not be null");
		Objects.requireNonNull(table, "Table can not be null");
		try (DBConnection cn = db.getConnection()) {
			DatabaseMetaData md = cn.getMetaData();
			try (ResultSet rs = md.getImportedKeys(null, schema, table)) {
				List<Record> records = read(rs, foreignKeyColumns, false);
				return records;
			}
		}
	}

	/**
	 * Reads the rows of a metadata result set as records of a column list,
	 * finding each column by name once.
	 *
	 * @param rs             The result set.
	 * @param columns        The columns read, shared by the records.
	 * @param skipStatistics True to skip the statistics rows of an index result
	 *                       set.
	 * @return The records.
	 * @throws SQLException If a database access error occurs, or a column is
	 *                      not in the result set.
	 */
	private static List<Record> read(ResultSet rs, ColumnList columns, boolean skipStatistics) throws SQLException {
		int size = columns.size();
		int[] positions = new int[size];
		for (int i = 0; i < size; i++) {
			String name = columns.get(i).getName();
			positions[i] = rs.findColumn(name);
		}
		int typePosition = skipStatistics ? rs.findColumn(TYPE) : 0;
		List<Record> records = new ArrayList<>();
		while (rs.next()) {
			if (skipStatistics) {
				short type = rs.getShort(typePosition);
				if (type == DatabaseMetaData.tableIndexStatistic) {
					continue;
				}
			}
			Value[] values = new Value[size];
			for (int i = 0; i < size; i++) {
				Types type = columns.get(i).getType();
				values[i] = readValue(rs, positions[i], type);
			}
			Record record = new Record(columns, values);
			records.add(record);
		}
		return records;
	}

	/**
	 * Reads a value of a metadata result set, a null string as empty and a null
	 * number as zero.
	 *
	 * @param rs       The result set, positioned on the row.
	 * @param position The position of the column.
	 * @param type     The type of the value, STRING, INTEGER or BOOLEAN.
	 * @return The value.
	 * @throws SQLException If a database access error occurs.
	 */
	private static Value readValue(ResultSet rs, int position, Types type) throws SQLException {
		Value value = switch (type) {
			case STRING: {
				String string = rs.getString(position);
				yield new Value(string != null ? string : "");
			}
			case INTEGER:
				yield new Value(rs.getInt(position));
			case BOOLEAN:
				yield new Value(rs.getBoolean(position));
			case DECIMAL:
			case DOUBLE:
			case LONG:
			case DATE:
			case TIME:
			case DATETIME:
			case BINARY:
			case OBJECT:
				throw new IllegalStateException("Type not used in the metadata records");
		};
		return value;
	}

	/**
	 * Escapes the characters that are wildcards in the name arguments of
	 * {@link DatabaseMetaData}, so the name is matched exactly.
	 *
	 * @param name   The name.
	 * @param escape The escape string of the driver.
	 * @return The escaped name.
	 */
	private static String escape(String name, String escape) {
		StringBuilder escaped = new StringBuilder();
		int i = 0;
		while (i < name.length()) {
			if (name.startsWith(escape, i)) {
				escaped.append(escape);
				escaped.append(escape);
				i += escape.length();
				continue;
			}
			char c = name.charAt(i);
			if (c == '_' || c == '%') {
				escaped.append(escape);
			}
			escaped.append(c);
			i++;
		}
		return escaped.toString();
	}

	/**
	 * Adds a column to a column list of records.
	 *
	 * @param columns The column list.
	 * @param name    The name of the column.
	 * @param type    The type.
	 */
	private static void addColumn(ColumnList columns, String name, Types type) {
		Column column = new Column(name, type, -1, -1);
		columns.add(column);
	}
}
