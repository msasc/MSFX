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
 * Batch of saves by primary key: each record updates its row when the key
 * exists and inserts it otherwise, with the MERGE statement of the database,
 * {@link DBEngine#getMergeSQL(String, List, List)}. The table must have a
 * primary key, and the first record its columns and at least one other.
 *
 * @author Miquel Sas
 */
public final class QSaveBatch extends QBatch {

	/**
	 * The positions of the columns of the key, set with the first record.
	 */
	private List<Integer> keys = List.of();

	/**
	 * Constructor with the default trigger.
	 *
	 * @param db The database engine.
	 * @throws NullPointerException If the engine is null.
	 */
	public QSaveBatch(DBEngine db) {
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
	public QSaveBatch(DBEngine db, int trigger) {
		super(db, trigger);
	}

	/**
	 * All the columns of the record, in its order, after checking that the key
	 * is present.
	 */
	@Override
	List<Integer> getPositions(ColumnList list, Table table) {
		keys = getKeyPositions(list, table);
		getNonKeyPositions(list, keys);
		List<Integer> positions = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			positions.add(i);
		}
		return positions;
	}

	/**
	 * The MERGE statement of the database.
	 */
	@Override
	String getSQL(ColumnList list, Table table, List<Integer> positions) {
		List<Column> columns = getColumns(list, positions);
		List<Column> keyColumns = getColumns(list, keys);
		DBEngine db = getDBEngine();
		String tableName = getQualifiedName(table);
		String sql = db.getMergeSQL(tableName, columns, keyColumns);
		return sql;
	}
}
