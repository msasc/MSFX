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
 * Batch of inserts: each record is inserted with all its columns, INSERT INTO
 * table (col, ...) VALUES (?, ...). The table needs no primary key. A key
 * added twice is rejected by the database when the batch is submitted.
 *
 * @author Miquel Sas
 */
public final class QInsertBatch extends QBatch {

	/**
	 * Constructor with the default trigger.
	 *
	 * @param db The database engine.
	 * @throws NullPointerException If the engine is null.
	 */
	public QInsertBatch(DBEngine db) {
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
	public QInsertBatch(DBEngine db, int trigger) {
		super(db, trigger);
	}

	/**
	 * All the columns of the record, in its order.
	 */
	@Override
	List<Integer> getPositions(ColumnList list, Table table) {
		List<Integer> positions = new ArrayList<>();
		for (int i = 0; i < list.size(); i++) {
			positions.add(i);
		}
		return positions;
	}

	/**
	 * INSERT INTO table (col, ...) VALUES (?, ...).
	 */
	@Override
	String getSQL(ColumnList list, Table table, List<Integer> positions) {
		DBEngine db = getDBEngine();
		List<Column> columns = getColumns(list, positions);
		StringBuilder sql = new StringBuilder();
		sql.append("INSERT INTO ");
		sql.append(getQualifiedName(table));
		sql.append(" (");
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append(db.quote(columns.get(i).getName()));
		}
		sql.append(")\nVALUES (");
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(", ");
			}
			sql.append("?");
		}
		sql.append(")");
		return sql.toString();
	}
}
