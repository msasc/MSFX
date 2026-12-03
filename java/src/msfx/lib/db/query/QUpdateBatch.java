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

import java.util.ArrayList;
import java.util.List;

import msfx.lib.db.DBEngine;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Table;

/**
 * Batch of updates by primary key: each record sets all its columns that are
 * not of the key, UPDATE table SET col = ?, ... WHERE key = ? AND .... The
 * table must have a primary key, and the first record its columns and at
 * least one other.
 *
 * @author Miquel Sas
 */
public final class QUpdateBatch extends QBatch {

	/**
	 * The number of columns of the key, the last positions, set with the first
	 * record.
	 */
	private int keyCount = 0;

	/**
	 * Constructor with the default trigger.
	 *
	 * @param db The database engine.
	 * @throws NullPointerException If the engine is null.
	 */
	public QUpdateBatch(DBEngine db) {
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
	public QUpdateBatch(DBEngine db, int trigger) {
		super(db, trigger);
	}

	/**
	 * The columns that are not of the key, in the order of the record, then
	 * the columns of the key, in the order of the key.
	 */
	@Override
	List<Integer> getPositions(ColumnList list, Table table) {
		List<Integer> keys = getKeyPositions(list, table);
		List<Integer> others = getNonKeyPositions(list, keys);
		List<Integer> positions = new ArrayList<>();
		positions.addAll(others);
		positions.addAll(keys);
		keyCount = keys.size();
		return positions;
	}

	/**
	 * UPDATE table SET col = ?, ... WHERE key = ? AND ....
	 */
	@Override
	String getSQL(ColumnList list, Table table, List<Integer> positions) {
		DBEngine db = getDBEngine();
		List<Column> columns = getColumns(list, positions);
		int setCount = columns.size() - keyCount;
		StringBuilder sql = new StringBuilder();
		sql.append("UPDATE ");
		sql.append(getQualifiedName(table));
		sql.append("\nSET ");
		for (int i = 0; i < setCount; i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append(db.quote(columns.get(i).getName()));
			sql.append(" = ?");
		}
		sql.append("\nWHERE ");
		for (int i = setCount; i < columns.size(); i++) {
			if (i > setCount) {
				sql.append(" AND ");
			}
			sql.append(db.quote(columns.get(i).getName()));
			sql.append(" = ?");
		}
		return sql.toString();
	}
}
