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

/**
 * A key of one or more values, to map or sort records by several columns,
 * like the values of a primary key.
 * <p>
 * Keys are used in loops over many records, so the values are kept as they
 * are given, not copied, and the array of values is used as is. The hash code
 * is computed once: changing a value of a key, or the array given, is an error
 * of the caller. A key is never empty and holds no null references; null
 * values ({@link Value#isNull()}) are accepted.
 * <p>
 * Keys are equal when they have the same number of values and each value
 * equals the one in the same position, see {@link Value#equals(Object)}.
 * They are ordered value by value and, when one key is the start of the
 * other, the shorter first.
 *
 * @author Miquel Sas
 */
public final class Key implements Comparable<Key> {

	/**
	 * The values, used as given.
	 */
	private final Value[] values;
	/**
	 * The hash code, computed once.
	 */
	private final int hash;

	/**
	 * Creates a key with the values, not copied.
	 *
	 * @param values The values, in the order of the key. The array is used as
	 *               is.
	 * @throws IllegalArgumentException If there are no values or a value is a
	 *                                  null reference.
	 */
	public Key(Value... values) {
		if (values == null || values.length == 0) {
			throw new IllegalArgumentException("A key needs at least one value");
		}
		int h = 1;
		for (int i = 0; i < values.length; i++) {
			Value value = values[i];
			if (value == null) {
				StringBuilder msg = new StringBuilder();
				msg.append("Value ");
				msg.append(i);
				msg.append(" of the key is a null reference");
				throw new IllegalArgumentException(msg.toString());
			}
			h = 31 * h + value.hashCode();
		}
		this.values = values;
		hash = h;
	}

	/**
	 * Creates a key with values of a record, not copied. When building many
	 * keys, get the indexes once, with {@link ColumnList#indexOf(String)}.
	 *
	 * @param record  The record.
	 * @param indexes The indexes of the values in the record, in the order of
	 *                the key.
	 * @throws IllegalArgumentException  If there are no indexes.
	 * @throws IndexOutOfBoundsException If an index is out of the record.
	 */
	public Key(Record record, int... indexes) {
		this(getValues(record, indexes));
	}

	/**
	 * @param record  The record.
	 * @param indexes The indexes of the values.
	 * @return The values of the record at the indexes.
	 */
	private static Value[] getValues(Record record, int[] indexes) {
		if (indexes == null) {
			return null;
		}
		Value[] values = new Value[indexes.length];
		for (int i = 0; i < indexes.length; i++) {
			values[i] = record.getValue(indexes[i]);
		}
		return values;
	}

	/**
	 * @return The number of values.
	 */
	public int size() {
		return values.length;
	}

	/**
	 * @param index The index of the value.
	 * @return The value, not to be changed.
	 * @throws IndexOutOfBoundsException If the index is out of the key.
	 */
	public Value getValue(int index) {
		return values[index];
	}

	/**
	 * Compares value by value; when one key is the start of the other, the
	 * shorter is less.
	 *
	 * @param key The key to compare to.
	 * @return A negative integer, zero, or a positive integer as this key is
	 *         less than, equal to, or greater than the other.
	 * @throws NullPointerException     If the key is null.
	 * @throws IllegalArgumentException If two values in the same position can
	 *                                  not be compared, see
	 *                                  {@link Value#compareTo(Value)}.
	 */
	@Override
	public int compareTo(Key key) {
		int common = Math.min(values.length, key.values.length);
		for (int i = 0; i < common; i++) {
			int compare = values[i].compareTo(key.values[i]);
			if (compare != 0) {
				return compare;
			}
		}
		return Integer.compare(values.length, key.values.length);
	}

	/**
	 * @param o The object to compare to.
	 * @return True if it is a key with the same number of values, each equal to
	 *         the one in the same position. Values that can not be compared are
	 *         not equal, so keys of different shapes are never equal and never
	 *         fail.
	 */
	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof Key other) || hash != other.hash || values.length != other.values.length) {
			return false;
		}
		for (int i = 0; i < values.length; i++) {
			if (!values[i].equals(other.values[i])) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Hash code consistent with {@link #equals(Object)}, combining the hash codes
	 * of the values in their order.
	 *
	 * @return The hash code.
	 */
	@Override
	public int hashCode() {
		return hash;
	}

	/**
	 * @return The values separated by commas in brackets, like [1, ABC].
	 */
	@Override
	public String toString() {
		StringBuilder b = new StringBuilder();
		b.append("[");
		for (int i = 0; i < values.length; i++) {
			if (i > 0) {
				b.append(", ");
			}
			b.append(values[i]);
		}
		b.append("]");
		return b.toString();
	}
}
