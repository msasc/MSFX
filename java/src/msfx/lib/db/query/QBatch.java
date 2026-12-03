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

package msfx.lib.db.query;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import msfx.lib.db.DBConnection;
import msfx.lib.db.DBEngine;
import msfx.lib.db.DBPreparedStatement;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Index;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;

/**
 * Root of the batches, that write the records of a table in groups, with one
 * prepared statement and one commit per group, for processes over large
 * numbers of records:
 *
 * <pre>
 * try (QInsertBatch batch = new QInsertBatch(db)) {
 * 	for (Record record : records) {
 * 		batch.add(record);
 * 	}
 * }
 * </pre>
 *
 * The records are kept until their number reaches the trigger, then submitted
 * on a pooled connection taken for the submit: added to a JDBC batch, executed
 * and committed, or rolled back on error. A batch can be shared by several
 * threads: a submit holds the lock of the batch until it ends, so the threads
 * that add records meanwhile wait.
 * <p>
 * Only the first record is validated: it gives the table, the columns and
 * their positions, and the statement. The following records are not checked,
 * for speed: they must have the same columns in the same order, and their
 * values are read at the positions of the first one.
 * <p>
 * A failed submit rolls back and drops its records, and its exception reaches
 * only the thread that triggered it; the batch can go on. Closing submits the
 * records left and refuses any other.
 *
 * @author Miquel Sas
 */
public abstract class QBatch extends QBase implements AutoCloseable {

	/**
	 * The default number of records that triggers a submit.
	 */
	public static final int DEFAULT_TRIGGER = 500;

	/**
	 * The lock that serializes the adds and the submits.
	 */
	private final ReentrantLock lock = new ReentrantLock();
	/**
	 * The number of records that triggers a submit.
	 */
	private final int trigger;
	/**
	 * The rows waiting to be submitted, the values in the order of the
	 * placeholders of the statement.
	 */
	private final List<Value[]> rows = new ArrayList<>();
	/**
	 * The table of the records, or null until the first record.
	 */
	private Table table = null;
	/**
	 * The positions in the records of the values sent, in the order of the
	 * placeholders, set with the first record, or null until then.
	 */
	private int[] positions = null;
	/**
	 * The statement, built with the first record, or null until then.
	 */
	private String sql = null;
	/**
	 * True once the batch is closed.
	 */
	private boolean closed = false;

	/**
	 * Constructor.
	 *
	 * @param db      The database engine.
	 * @param trigger The number of records that triggers a submit, at least 1.
	 * @throws NullPointerException     If the engine is null.
	 * @throws IllegalArgumentException If the trigger is less than 1.
	 */
	QBatch(DBEngine db, int trigger) {
		super(db);
		if (trigger < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("The trigger must be at least 1: ");
			msg.append(trigger);
			throw new IllegalArgumentException(msg.toString());
		}
		this.trigger = trigger;
	}

	/**
	 * Adds a record, and submits the records kept when their number reaches the
	 * trigger. The first record is validated and gives the table, the columns
	 * and the statement; the following ones are not checked.
	 *
	 * @param record The record.
	 * @throws NullPointerException     If the record is null.
	 * @throws IllegalArgumentException If the first record is not valid for the
	 *                                  batch.
	 * @throws IllegalStateException    If the batch is closed.
	 * @throws SQLException             If the submit triggered fails; its
	 *                                  records are dropped.
	 */
	public void add(Record record) throws SQLException {
		Objects.requireNonNull(record, "Record can not be null");
		lock.lock();
		try {
			checkOpen();
			if (sql == null) {
				ColumnList list = record.columns();
				setFromFirst(list);
			}
			Value[] values = new Value[positions.length];
			for (int i = 0; i < positions.length; i++) {
				values[i] = record.getValue(positions[i]);
			}
			rows.add(values);
			if (rows.size() >= trigger) {
				execute();
			}
		} finally {
			lock.unlock();
		}
	}

	/**
	 * Submits the records kept, whatever their number.
	 *
	 * @throws IllegalStateException If the batch is closed.
	 * @throws SQLException          If the submit fails; its records are
	 *                               dropped.
	 */
	public void submit() throws SQLException {
		lock.lock();
		try {
			checkOpen();
			if (!rows.isEmpty()) {
				execute();
			}
		} finally {
			lock.unlock();
		}
	}

	/**
	 * Submits the records left and closes the batch, that accepts no more
	 * records. Closing a closed batch has no effect.
	 *
	 * @throws SQLException If the last submit fails; its records are dropped,
	 *                      and the batch is closed anyway.
	 */
	@Override
	public void close() throws SQLException {
		lock.lock();
		try {
			if (closed) {
				return;
			}
			closed = true;
			if (!rows.isEmpty()) {
				execute();
			}
		} finally {
			lock.unlock();
		}
	}

	/**
	 * Returns the positions in the records of the values sent, in the order of
	 * the placeholders of the statement, validating the column list of the
	 * first record for the batch.
	 *
	 * @param list  The column list of the first record.
	 * @param table The table its columns belong to, already checked.
	 * @return The positions.
	 * @throws IllegalArgumentException If the record is not valid for the
	 *                                  batch.
	 */
	abstract List<Integer> getPositions(ColumnList list, Table table);

	/**
	 * Returns the statement, with one placeholder per position.
	 *
	 * @param list      The column list of the first record.
	 * @param table     The table.
	 * @param positions The positions returned by
	 *                  {@link #getPositions(ColumnList, Table)}.
	 * @return The SQL.
	 */
	abstract String getSQL(ColumnList list, Table table, List<Integer> positions);

	/**
	 * Returns the positions in a column list of the columns of the primary key
	 * of the table, in the order of the key, for the batches that write by key.
	 *
	 * @param list  The column list.
	 * @param table The table.
	 * @return The positions.
	 * @throws IllegalArgumentException If the table has no primary key, or a
	 *                                  column of the key is missing.
	 */
	final List<Integer> getKeyPositions(ColumnList list, Table table) {
		Index primaryKey = table.getPrimaryKey();
		if (primaryKey == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("Table ");
			msg.append(table.getName());
			msg.append(" has no primary key, its records can not be written by key");
			throw new IllegalArgumentException(msg.toString());
		}
		List<Integer> keys = new ArrayList<>();
		for (Column keyColumn : primaryKey.getColumns()) {
			int position = -1;
			for (int i = 0; i < list.size() && position < 0; i++) {
				if (list.get(i).equals(keyColumn)) {
					position = i;
				}
			}
			if (position < 0) {
				StringBuilder msg = new StringBuilder();
				msg.append("The record lacks column ");
				msg.append(keyColumn.getName());
				msg.append(" of the primary key of table ");
				msg.append(table.getName());
				throw new IllegalArgumentException(msg.toString());
			}
			keys.add(position);
		}
		return keys;
	}

	/**
	 * Returns the positions in a column list of the columns that are not of
	 * the primary key, in the order of the list.
	 *
	 * @param list The column list.
	 * @param keys The positions of the columns of the key.
	 * @return The positions.
	 * @throws IllegalArgumentException If all the columns are of the key.
	 */
	final List<Integer> getNonKeyPositions(ColumnList list, List<Integer> keys) {
		List<Integer> others = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			if (!keys.contains(i)) {
				others.add(i);
			}
		}
		if (others.isEmpty()) {
			throw new IllegalArgumentException("The record has only columns of the primary key, there is nothing to write");
		}
		return others;
	}

	/**
	 * Returns the columns at some positions of a column list.
	 *
	 * @param list      The column list.
	 * @param positions The positions.
	 * @return The columns, in the order of the positions.
	 */
	static List<Column> getColumns(ColumnList list, List<Integer> positions) {
		List<Column> columns = new ArrayList<>();
		for (int position : positions) {
			Column column = list.get(position);
			columns.add(column);
		}
		return columns;
	}

	/**
	 * Checks that the batch is not closed.
	 *
	 * @throws IllegalStateException If the batch is closed.
	 */
	private void checkOpen() {
		if (closed) {
			throw new IllegalStateException("The batch is closed");
		}
	}

	/**
	 * Validates the first record: it has columns, all of them of the same
	 * table, none repeated; and sets the table, the positions and the
	 * statement.
	 *
	 * @param list The column list of the first record.
	 * @throws IllegalArgumentException If the record is not valid for the
	 *                                  batch.
	 */
	private void setFromFirst(ColumnList list) {
		if (list.isEmpty()) {
			throw new IllegalArgumentException("The record has no columns");
		}
		Table recordTable = list.get(0).getTable();
		Set<String> names = new HashSet<>();
		for (Column column : list) {
			Table columnTable = column.getTable();
			if (columnTable == null || !columnTable.equals(recordTable)) {
				StringBuilder msg = new StringBuilder();
				msg.append("Column ");
				msg.append(column.getName());
				msg.append(" of the record belongs to ");
				if (columnTable == null) {
					msg.append("no table");
				} else {
					msg.append("table ");
					msg.append(columnTable.getName());
				}
				msg.append(": all the columns must belong to the same table");
				throw new IllegalArgumentException(msg.toString());
			}
			String name = column.getName().toUpperCase(Locale.ROOT);
			if (!names.add(name)) {
				StringBuilder msg = new StringBuilder();
				msg.append("Column ");
				msg.append(column.getName());
				msg.append(" is repeated");
				throw new IllegalArgumentException(msg.toString());
			}
		}
		List<Integer> recordPositions = getPositions(list, recordTable);
		String statement = getSQL(list, recordTable, recordPositions);
		int[] array = new int[recordPositions.size()];
		for (int i = 0; i < array.length; i++) {
			array[i] = recordPositions.get(i);
		}
		table = recordTable;
		positions = array;
		sql = statement;
	}

	/**
	 * Executes the rows kept on a pooled connection, as a JDBC batch committed
	 * at the end, and clears them in any case. On error the transaction is not
	 * committed: closing the connection rolls it back. Called with the lock
	 * held.
	 *
	 * @throws SQLException If a database access error occurs.
	 */
	private void execute() throws SQLException {
		DBEngine db = getDBEngine();
		try (DBConnection cn = db.getConnection();
				DBPreparedStatement ps = cn.prepareStatement(sql)) {
			cn.setAutoCommit(false);
			for (Value[] values : rows) {
				for (int i = 0; i < values.length; i++) {
					db.setValue(ps, i + 1, values[i]);
				}
				ps.addBatch();
			}
			ps.executeBatch();
			cn.commit();
		} finally {
			rows.clear();
		}
	}

	/**
	 * Returns the statement, empty before the first record, followed by the
	 * table, the number of rows waiting and the trigger.
	 *
	 * @return The description.
	 */
	@Override
	public String toString() {
		StringBuilder b = new StringBuilder();
		if (sql != null) {
			b.append(sql);
			b.append("\n");
		}
		b.append("-- ");
		b.append(table == null ? "no table yet" : table.getName());
		b.append(", ");
		b.append(rows.size());
		b.append(" rows waiting, trigger ");
		b.append(trigger);
		if (closed) {
			b.append(", closed");
		}
		return b.toString();
	}
}
