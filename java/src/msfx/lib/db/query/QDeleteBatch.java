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

import java.util.List;

import msfx.lib.db.DBEngine;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Table;

/**
 * Batch of deletes by primary key: DELETE FROM table WHERE key = ? AND ....
 * The table must have a primary key, and the first record its columns; the
 * other columns are ignored.
 * <p>
 * Meant for large scans where the rows to delete are chosen in code, under
 * conditions difficult to write in a WHERE clause. Rows that a condition
 * describes are deleted faster with a {@link QDelete} and that condition.
 *
 * @author Miquel Sas
 */
public final class QDeleteBatch extends QBatch {

	/**
	 * Constructor with the default trigger.
	 *
	 * @param db The database engine.
	 * @throws NullPointerException If the engine is null.
	 */
	public QDeleteBatch(DBEngine db) {
		this(db, DEFAULT_TRIGGER);
	}

	/**
	 * Constructor.
	 *
	 * @param db      The database engine.
	 * @param trigger The number of records that triggers a submit, at least 1.
	 * @throws NullPointerException     If the engine is null.
	 * @throws IllegalArgumentException If the trigger is less than 1.
	 */
	public QDeleteBatch(DBEngine db, int trigger) {
		super(db, trigger);
	}

	/**
	 * The columns of the key, in the order of the key.
	 */
	@Override
	List<Integer> getPositions(ColumnList list, Table table) {
		List<Integer> keys = getKeyPositions(list, table);
		return keys;
	}

	/**
	 * DELETE FROM table WHERE key = ? AND ....
	 */
	@Override
	String getSQL(ColumnList list, Table table, List<Integer> positions) {
		DBEngine db = getDBEngine();
		List<Column> columns = getColumns(list, positions);
		StringBuilder sql = new StringBuilder();
		sql.append("DELETE FROM ");
		sql.append(getQualifiedName(table));
		sql.append("\nWHERE ");
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(" AND ");
			}
			sql.append(db.quote(columns.get(i).getName()));
			sql.append(" = ?");
		}
		return sql.toString();
	}
}
