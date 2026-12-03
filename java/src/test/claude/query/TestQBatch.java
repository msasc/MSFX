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

package test.claude.query;

import static test.claude.Check.*;
import static test.claude.Fixture.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import msfx.lib.db.query.QBatch;
import msfx.lib.db.query.QDeleteBatch;
import msfx.lib.db.query.QInsertBatch;
import msfx.lib.db.query.QSaveBatch;
import msfx.lib.db.query.QSelect;
import msfx.lib.db.query.QUpdateBatch;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Index;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import test.claude.Check;
import test.db.CatalogCMA;

/**
 * Tests the batches, {@link QInsertBatch}, {@link QUpdateBatch},
 * {@link QSaveBatch} and {@link QDeleteBatch}: the SQL built from the first
 * record and the validations. With "db", on the local SQL Server, the test
 * database: TPIECES_TMP is created as an empty copy of TPIECES, filled with
 * the records of TPIECES, updated, saved with updates and new keys, and
 * deleted from, all in batches; a failed submit is rolled back while the batch
 * goes on, and a batch is shared by several threads.
 *
 * @author Miquel Sas
 */
public class TestQBatch {

	/**
	 * The table TPIECES.
	 */
	private static Table pieces;
	/**
	 * The table TPIECES_TMP, a copy of TPIECES defined with the domains of its
	 * columns and the primary key CPTYPE.
	 */
	private static Table piecesTmp;

	/**
	 * Returns a record of TPIECES_TMP with a string value per column, the key
	 * given.
	 *
	 * @param key The key.
	 * @return The record.
	 */
	private static Record tmpRecord(String key) {
		ColumnList list = piecesTmp.columns();
		Value[] values = new Value[list.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = new Value("X");
		}
		values[list.indexOf("CPTYPE")] = new Value(key);
		values[list.indexOf("ISPAREPART")] = new Value(false);
		return new Record(list, values);
	}

	/**
	 * Returns a record with a string value per column of a column list.
	 *
	 * @param list The column list.
	 * @return The record.
	 */
	private static Record record(ColumnList list) {
		Value[] values = new Value[list.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = new Value("X");
		}
		return new Record(list, values);
	}

	/**
	 * Returns a column list with columns of tables, each under its name.
	 *
	 * @param columns The columns.
	 * @return The column list.
	 */
	private static ColumnList list(Column... columns) {
		ColumnList list = new ColumnList();
		for (Column column : columns) {
			list.add(column.getName(), column);
		}
		return list;
	}

	/**
	 * Returns the values of a record as an array.
	 *
	 * @param record The record.
	 * @return The values.
	 */
	private static Value[] values(Record record) {
		Value[] values = new Value[record.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = record.getValue(i);
		}
		return values;
	}

	/**
	 * Reads all the rows of a table as records, ordered by CPTYPE, with the
	 * columns of the table or their domains.
	 *
	 * @param table        The table.
	 * @param tableColumns True to read with the columns of the table.
	 * @return The records.
	 * @throws SQLException If a database access error occurs.
	 */
	private static List<Record> readAll(Table table, boolean tableColumns) throws SQLException {
		QSelect select = new QSelect(SQLSERVER);
		select.from(table, "P");
		for (Column column : table.columns()) {
			StringBuilder expr = new StringBuilder();
			expr.append("P.");
			expr.append(column.getName());
			if (tableColumns) {
				select.addColumn(expr.toString(), column.getName(), column);
			} else {
				select.addColumn(expr.toString(), column.getName(), column.getDomain());
			}
		}
		select.orderBy("CPTYPE");
		List<Record> records = select.readList();
		return records;
	}

	/**
	 * Returns the number of rows of TPIECES_TMP that meet a condition.
	 *
	 * @param condition The condition, or null for all the rows.
	 * @return The number of rows.
	 * @throws SQLException If a database access error occurs.
	 */
	private static String count(String condition) throws SQLException {
		StringBuilder sql = new StringBuilder();
		sql.append("SELECT COUNT(*) FROM EXPLMARG_QLT.TPIECES_TMP");
		if (condition != null) {
			sql.append(" WHERE ");
			sql.append(condition);
		}
		String count = queryOne(sql.toString());
		return count;
	}

	/**
	 * Returns the first line of the description of a batch: its statement, or
	 * its first line.
	 *
	 * @param batch The batch.
	 * @return The statement, without the trailing comment.
	 */
	private static String statement(QBatch batch) {
		String text = batch.toString();
		int comment = text.lastIndexOf("\n-- ");
		String sql = comment < 0 ? text : text.substring(0, comment);
		return sql;
	}

	/**
	 * Checks the statements built from the first record, without submitting.
	 *
	 * @throws SQLException Never, no submit is triggered.
	 */
	private static void statements() throws SQLException {
		section("SQL built from the first record");
		QInsertBatch insert = new QInsertBatch(SQLSERVER, 1000);
		equal("Before the first record", insert.toString(), "-- no table yet, 0 rows waiting, trigger 1000");
		insert.add(tmpRecord("A"));
		String sql = statement(insert);
		report(sql.startsWith("INSERT INTO [EXPLMARG_QLT].[TPIECES_TMP] ([CPTYPE], [DPTYPE], ")
				&& sql.endsWith("\nVALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"), "Insert: all the columns", sql, "10 columns");
		equal("Waiting rows", insert.toString().substring(sql.length()), "\n-- TPIECES_TMP, 1 rows waiting, trigger 1000");

		QUpdateBatch update = new QUpdateBatch(SQLSERVER, 1000);
		update.add(tmpRecord("A"));
		sql = statement(update);
		report(sql.startsWith("UPDATE [EXPLMARG_QLT].[TPIECES_TMP]\nSET [DPTYPE] = ?, [DPTYPE_ES] = ?, ")
				&& sql.endsWith("[IMDM] = ?\nWHERE [CPTYPE] = ?"), "Update: the non-key columns, then the key", sql,
				"SET of the 9 other columns, WHERE CPTYPE");

		QDeleteBatch delete = new QDeleteBatch(SQLSERVER, 1000);
		delete.add(tmpRecord("A"));
		equal("Delete: the key", statement(delete), lines(
				"DELETE FROM [EXPLMARG_QLT].[TPIECES_TMP]",
				"WHERE [CPTYPE] = ?"));

		Column tmpType = piecesTmp.columns().get("CPTYPE");
		Column tmpDesc = piecesTmp.columns().get("DPTYPE");
		QSaveBatch save = new QSaveBatch(SQLSERVER, 1000);
		save.add(record(list(tmpType, tmpDesc)));
		equal("Save, SQL Server", statement(save), lines(
				"MERGE INTO [EXPLMARG_QLT].[TPIECES_TMP] AS T",
				"USING (SELECT ? AS [CPTYPE], ? AS [DPTYPE]) AS S",
				"ON (T.[CPTYPE] = S.[CPTYPE])",
				"WHEN MATCHED THEN UPDATE SET T.[DPTYPE] = S.[DPTYPE]",
				"WHEN NOT MATCHED THEN INSERT ([CPTYPE], [DPTYPE]) VALUES (S.[CPTYPE], S.[DPTYPE]);"));

		QSaveBatch oracle = new QSaveBatch(ORACLE, 1000);
		oracle.add(record(list(tmpType, tmpDesc)));
		equal("Save, Oracle", statement(oracle), lines(
				"MERGE INTO \"EXPLMARG_QLT\".\"TPIECES_TMP\" T",
				"USING (SELECT ? AS \"CPTYPE\", ? AS \"DPTYPE\" FROM DUAL) S",
				"ON (T.\"CPTYPE\" = S.\"CPTYPE\")",
				"WHEN MATCHED THEN UPDATE SET T.\"DPTYPE\" = S.\"DPTYPE\"",
				"WHEN NOT MATCHED THEN INSERT (\"CPTYPE\", \"DPTYPE\") VALUES (S.\"CPTYPE\", S.\"DPTYPE\")"));
	}

	/**
	 * Checks the validations that need no database.
	 */
	private static void errors() {
		section("Errors");
		error("Trigger less than 1", IllegalArgumentException.class, () -> new QInsertBatch(SQLSERVER, 0));
		error("Null record", NullPointerException.class, () -> new QInsertBatch(SQLSERVER).add(null));
		error("A record without columns", IllegalArgumentException.class,
				() -> new QInsertBatch(SQLSERVER).add(new Record(new ColumnList(), new Value[0])));
		ColumnList free = new ColumnList();
		free.add("CPTYPE", new Column("CPTYPE", Types.STRING, 20, -1));
		error("Columns of no table", IllegalArgumentException.class, () -> new QInsertBatch(SQLSERVER).add(record(free)));
		Column tmpType = piecesTmp.columns().get("CPTYPE");
		Column tmpDesc = piecesTmp.columns().get("DPTYPE");
		error("Columns of two tables", IllegalArgumentException.class,
				() -> new QInsertBatch(SQLSERVER).add(record(list(tmpType, pieces.columns().get("DPTYPE")))));
		ColumnList repeated = new ColumnList();
		repeated.add("CPTYPE", tmpType);
		repeated.add("TYPE_AGAIN", tmpType);
		error("A column repeated under two aliases", IllegalArgumentException.class,
				() -> new QInsertBatch(SQLSERVER).add(record(repeated)));
		error("Update without the key column", IllegalArgumentException.class,
				() -> new QUpdateBatch(SQLSERVER).add(record(list(tmpDesc))));
		error("Update with only the key column", IllegalArgumentException.class,
				() -> new QUpdateBatch(SQLSERVER).add(record(list(tmpType))));
		error("Save with only the key column", IllegalArgumentException.class,
				() -> new QSaveBatch(SQLSERVER).add(record(list(tmpType))));
		Table noKey = new Table("NOKEY");
		noKey.columns().add(new Column("CCODE", Types.STRING, 10, -1));
		error("Delete on a table without primary key", IllegalArgumentException.class,
				() -> new QDeleteBatch(SQLSERVER).add(record(list(noKey.columns().get("CCODE")))));
		String accepted;
		try {
			QInsertBatch b = new QInsertBatch(SQLSERVER, 1000);
			b.add(record(list(noKey.columns().get("CCODE"))));
			accepted = "accepted";
		} catch (SQLException | RuntimeException exc) {
			accepted = exc.getMessage();
		}
		equal("Insert on a table without primary key", accepted, "accepted");
		error("Add after close", IllegalStateException.class, () -> {
			QInsertBatch b = new QInsertBatch(SQLSERVER);
			b.close();
			b.close();
			b.add(tmpRecord("A"));
		});
		error("Submit after close", IllegalStateException.class, () -> {
			QInsertBatch b = new QInsertBatch(SQLSERVER);
			b.close();
			b.submit();
		});
	}

	/**
	 * Runs the batches on the local SQL Server.
	 *
	 * @throws Exception If a database access error occurs, or a thread is
	 *                   interrupted.
	 */
	private static void runs() throws Exception {
		section("Runs on SQL Server");
		connect();
		execute("DROP TABLE IF EXISTS EXPLMARG_QLT.TPIECES_TMP");
		execute("SELECT * INTO EXPLMARG_QLT.TPIECES_TMP FROM EXPLMARG_QLT.TPIECES WHERE 1 = 0");

		List<Record> source = readAll(pieces, false);
		ColumnList tmpColumns = piecesTmp.columns();
		long start = System.currentTimeMillis();
		try (QInsertBatch insert = new QInsertBatch(SQLSERVER, 100)) {
			for (Record record : source) {
				Record tmpRecord = new Record(tmpColumns, values(record));
				insert.add(tmpRecord);
			}
		}
		long elapsed = System.currentTimeMillis() - start;
		String missing = queryOne(lines(
				"SELECT COUNT(*) FROM (SELECT * FROM EXPLMARG_QLT.TPIECES",
				"EXCEPT SELECT * FROM EXPLMARG_QLT.TPIECES_TMP) X"));
		StringBuilder insertResult = new StringBuilder();
		insertResult.append(count(null));
		insertResult.append(" rows, ");
		insertResult.append(missing);
		insertResult.append(" missing");
		equal("Insert of TPIECES in groups of 100, the last group on close", insertResult.toString(), "771 rows, 0 missing");
		StringBuilder time = new StringBuilder();
		time.append("   inserted in ");
		time.append(elapsed);
		time.append(" ms");
		Check.section(time.toString());

		List<Record> own = readAll(piecesTmp, true);
		ColumnList ownColumns = own.get(0).columns();
		int descPosition = ownColumns.indexOf("DPTYPE");
		try (QUpdateBatch update = new QUpdateBatch(SQLSERVER)) {
			for (Record record : own) {
				Value[] values = values(record);
				StringBuilder desc = new StringBuilder();
				desc.append("B-");
				desc.append(record.getValue("CPTYPE"));
				values[descPosition] = new Value(desc.toString());
				update.add(new Record(ownColumns, values));
			}
		}
		equal("Update of all the rows by key, below the trigger, on close", count("DPTYPE = 'B-' + CPTYPE"), "771");

		try (QSaveBatch save = new QSaveBatch(SQLSERVER, 64)) {
			for (int i = 0; i < 100; i++) {
				Value[] values = values(own.get(i));
				values[descPosition] = new Value("SAVED");
				save.add(new Record(ownColumns, values));
			}
			for (int i = 0; i < 50; i++) {
				Value[] values = values(own.get(i));
				StringBuilder key = new StringBuilder();
				key.append("ZZ_S_");
				key.append(i);
				values[ownColumns.indexOf("CPTYPE")] = new Value(key.toString());
				values[descPosition] = new Value("SAVED");
				save.add(new Record(ownColumns, values));
			}
		}
		StringBuilder saveResult = new StringBuilder();
		saveResult.append(count("DPTYPE = 'SAVED' AND CPTYPE NOT LIKE 'ZZ_S_%'"));
		saveResult.append(" updated, ");
		saveResult.append(count("CPTYPE LIKE 'ZZ_S_%'"));
		saveResult.append(" inserted, ");
		saveResult.append(count(null));
		saveResult.append(" rows");
		equal("Save of 100 existing keys and 50 new ones", saveResult.toString(), "100 updated, 50 inserted, 821 rows");

		try (QDeleteBatch delete = new QDeleteBatch(SQLSERVER, 64)) {
			for (int i = 0; i < 100; i++) {
				delete.add(own.get(i));
			}
		}
		equal("Delete of 100 keys", count(null), "721");

		QInsertBatch failing = new QInsertBatch(SQLSERVER, 1000);
		Record tooLong = tmpRecord("ZZ_F_BAD");
		StringBuilder longDesc = new StringBuilder();
		for (int i = 0; i < 100; i++) {
			longDesc.append("0123456789");
		}
		Value[] badValues = values(tooLong);
		badValues[tmpColumns.indexOf("DPTYPE")] = new Value(longDesc.toString());
		failing.add(tmpRecord("ZZ_F_1"));
		failing.add(new Record(tmpColumns, badValues));
		failing.add(tmpRecord("ZZ_F_2"));
		error("A submit with a value too long", SQLException.class, () -> failing.submit());
		String afterFailure = count("CPTYPE LIKE 'ZZ_F_%'");
		failing.add(tmpRecord("ZZ_F_3"));
		failing.close();
		StringBuilder failResult = new StringBuilder();
		failResult.append(afterFailure);
		failResult.append(" rows of the failed submit, then ");
		failResult.append(count("CPTYPE LIKE 'ZZ_F_%'"));
		failResult.append(" after a good record and close");
		equal("The failed submit rolled back, the batch goes on", failResult.toString(),
				"0 rows of the failed submit, then 1 after a good record and close");

		List<Thread> threads = new ArrayList<>();
		List<Exception> failures = new ArrayList<>();
		try (QInsertBatch shared = new QInsertBatch(SQLSERVER, 50)) {
			for (int t = 0; t < 4; t++) {
				int thread = t;
				Runnable task = () -> {
					try {
						for (int i = 0; i < 200; i++) {
							StringBuilder key = new StringBuilder();
							key.append("ZZ_T_");
							key.append(thread);
							key.append("_");
							key.append(i);
							shared.add(tmpRecord(key.toString()));
						}
					} catch (SQLException | RuntimeException exc) {
						synchronized (failures) {
							failures.add(exc);
						}
					}
				};
				Thread worker = new Thread(task);
				threads.add(worker);
				worker.start();
			}
			for (Thread worker : threads) {
				worker.join();
			}
		}
		StringBuilder threadResult = new StringBuilder();
		threadResult.append(count("CPTYPE LIKE 'ZZ_T_%'"));
		threadResult.append(" rows, ");
		threadResult.append(failures.size());
		threadResult.append(" failures");
		equal("One batch shared by 4 threads, 200 records each", threadResult.toString(), "800 rows, 0 failures");
	}

	/**
	 * Runs the checks.
	 *
	 * @param db True to also run the batches on the local SQL Server.
	 */
	public static void run(boolean db) {
		Check.start("TestQBatch");
		pieces = table("TPIECES");
		piecesTmp = new Table("TPIECES_TMP");
		piecesTmp.setSchema(CatalogCMA.SCHEMA);
		for (Column column : pieces.columns()) {
			Column copy = new Column(column.getName(), column.getDomain());
			piecesTmp.columns().add(copy);
		}
		Index primaryKey = new Index(piecesTmp);
		primaryKey.addColumns("CPTYPE");
		piecesTmp.setPrimaryKey(primaryKey);

		try {
			statements();
		} catch (SQLException exc) {
			report(false, "SQL built from the first record", exc.getMessage(), "no error");
		}
		errors();
		if (db) {
			try {
				runs();
			} catch (Exception exc) {
				report(false, "Runs on SQL Server", exc.toString(), "no error");
			}
		}
	}

	/**
	 * Entry point.
	 *
	 * @param args Pass "db" to also run the batches on the local SQL Server.
	 */
	public static void main(String[] args) {
		boolean db = args.length > 0 && args[0].equals("db");
		run(db);
		summary();
		System.exit(0);
	}
}
