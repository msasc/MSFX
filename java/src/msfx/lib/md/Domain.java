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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import msfx.lib.util.Copier;
import msfx.lib.util.Copyable;
import msfx.lib.util.Properties;

/**
 * Basic definition of column properties, to normalize the definition of
 * columns used in several tables.
 * <p>
 * A domain defines the name, type, length and decimals, and optionally the
 * header, label, description, default value and possible values. A column
 * created with {@link Column#Column(Domain)} copies them, and can change them
 * afterwards without affecting the domain.
 * <p>
 * The texts (header, label, description) have a default, in English, set when
 * the domain is defined, and a version in the language of the session, set by
 * the catalog. The plain getters return the language version if set, otherwise
 * the default.
 * <p>
 * The getters of the optional properties return null when not set: the
 * fallbacks, like the header falling back to the name, are applied by the
 * column.
 * <p>
 * The default and possible values follow the same rules as in {@link Column},
 * with the domain nullable if its type is: they may only hold null if the type
 * is nullable.
 *
 * @author Miquel Sas
 */
public class Domain implements Copyable<Domain> {
	/**
	 * The name of the domain.
	 */
	private final String name;
	/**
	 * The data type of the domain: type, length and decimals.
	 */
	private final DataType dataType;
	/**
	 * Container for the other domain properties.
	 */
	private final Properties props = new Properties();

	/**
	 * @param name     The name of the domain.
	 * @param type     The type of the domain.
	 * @param length   The length of the domain, -1 if not applicable.
	 * @param decimals The number of decimal places for the domain, -1 if not
	 *                 applicable.
	 * @throws NullPointerException If the name or the type is null.
	 */
	public Domain(String name, Types type, int length, int decimals) {
		this(name, new DataType(type, length, decimals));
	}

	/**
	 * Domain that shares a data type, used by {@link Column#getDomain()} and
	 * {@link #copy(Copier)}.
	 *
	 * @param name     The name of the domain.
	 * @param dataType The data type.
	 * @throws NullPointerException If the name or the data type is null.
	 */
	Domain(String name, DataType dataType) {
		this.name = Objects.requireNonNull(name, "Name can not be null");
		this.dataType = Objects.requireNonNull(dataType, "Data type can not be null");
	}

	/**
	 * @return The name of the domain.
	 */
	public String getName() {
		return name;
	}

	/**
	 * @return The data type of the domain: type, length and decimals.
	 */
	public DataType getDataType() {
		return dataType;
	}

	/**
	 * @return The type of the domain.
	 */
	public Types getType() {
		return getDataType().type();
	}

	/**
	 * @return The length of the domain, -1 if not applicable.
	 */
	public int getLength() {
		return getDataType().length();
	}

	/**
	 * @return The number of decimal places for the domain, -1 if not applicable.
	 */
	public int getDecimals() {
		return getDataType().decimals();
	}

	/**
	 * @return The header in the language of the session if set, otherwise the
	 *         default header, or null if neither is set.
	 */
	public String getHeader() {
		String header = getHeaderLocale();
		if (header == null) {
			header = getHeaderDefault();
		}
		return header;
	}

	/**
	 * @return The default header, in English, or null if not set.
	 */
	public String getHeaderDefault() {
		return props.getString("header-default", null);
	}

	/**
	 * @param header The default header, in English, used as table header.
	 * @throws NullPointerException If the header is null.
	 */
	public void setHeaderDefault(String header) {
		Objects.requireNonNull(header, "Header can not be null");
		props.put("header-default", header);
	}

	/**
	 * @return The header in the language of the session, or null if not set.
	 */
	public String getHeaderLocale() {
		return props.getString("header-locale", null);
	}

	/**
	 * @param header The header in the language of the session, set by the
	 *               catalog for the domains it returns.
	 * @throws NullPointerException If the header is null.
	 */
	public void setHeaderLocale(String header) {
		Objects.requireNonNull(header, "Header can not be null");
		props.put("header-locale", header);
	}

	/**
	 * @return The label in the language of the session if set, otherwise the
	 *         default label, or null if neither is set.
	 */
	public String getLabel() {
		String label = getLabelLocale();
		if (label == null) {
			label = getLabelDefault();
		}
		return label;
	}

	/**
	 * @return The default label, in English, or null if not set.
	 */
	public String getLabelDefault() {
		return props.getString("label-default", null);
	}

	/**
	 * @param label The default label, in English, used as form label.
	 * @throws NullPointerException If the label is null.
	 */
	public void setLabelDefault(String label) {
		Objects.requireNonNull(label, "Label can not be null");
		props.put("label-default", label);
	}

	/**
	 * @return The label in the language of the session, or null if not set.
	 */
	public String getLabelLocale() {
		return props.getString("label-locale", null);
	}

	/**
	 * @param label The label in the language of the session, set by the catalog
	 *              for the domains it returns.
	 * @throws NullPointerException If the label is null.
	 */
	public void setLabelLocale(String label) {
		Objects.requireNonNull(label, "Label can not be null");
		props.put("label-locale", label);
	}

	/**
	 * @return The description in the language of the session if set, otherwise
	 *         the default description, or null if neither is set.
	 */
	public String getDescription() {
		String description = getDescriptionLocale();
		if (description == null) {
			description = getDescriptionDefault();
		}
		return description;
	}

	/**
	 * @return The default description, in English, or null if not set.
	 */
	public String getDescriptionDefault() {
		return props.getString("description-default", null);
	}

	/**
	 * @param description The default description, in English.
	 * @throws NullPointerException If the description is null.
	 */
	public void setDescriptionDefault(String description) {
		Objects.requireNonNull(description, "Description can not be null");
		props.put("description-default", description);
	}

	/**
	 * @return The description in the language of the session, or null if not
	 *         set.
	 */
	public String getDescriptionLocale() {
		return props.getString("description-locale", null);
	}

	/**
	 * @param description The description in the language of the session, set by
	 *                    the catalog for the domains it returns.
	 * @throws NullPointerException If the description is null.
	 */
	public void setDescriptionLocale(String description) {
		Objects.requireNonNull(description, "Description can not be null");
		props.put("description-locale", description);
	}

	/**
	 * @return The default value, or null if not set.
	 */
	public Value getDefaultValue() {
		return props.getObject("default-value", Value.class);
	}

	/**
	 * Sets the default value. Numbers are converted to the domain type.
	 *
	 * @param defaultValue The default value.
	 * @throws NullPointerException     If the default value is null.
	 * @throws IllegalArgumentException If the value does not fit the domain, or
	 *                                  the domain has possible values and it is
	 *                                  not one of them.
	 * @see Column#setDefaultValue(Value)
	 */
	public void setDefaultValue(Value defaultValue) {
		Value value = validateValue(defaultValue, "Default value");
		if (hasPossibleValues() && !getPossibleValues().containsKey(value)) {
			StringBuilder msg = new StringBuilder();
			msg.append("Default value ");
			msg.append(value);
			msg.append(" is not a possible value of domain ");
			msg.append(getName());
			throw new IllegalArgumentException(msg.toString());
		}
		props.putObject("default-value", value);
	}

	/**
	 * Removes the default value.
	 */
	public void clearDefaultValue() {
		props.remove("default-value");
	}

	/**
	 * @return An unmodifiable view of the possible values mapped to their labels,
	 *         in the order they were set, or an empty map if none are set.
	 */
	public Map<Value, String> getPossibleValues() {
		LinkedHashMap<Value, String> possibleValues = props.getLinkedHashMap("possible-values");
		if (possibleValues == null) {
			possibleValues = new LinkedHashMap<>();
		}
		return Collections.unmodifiableMap(possibleValues);
	}

	/**
	 * @return Whether the domain has possible values.
	 */
	public boolean hasPossibleValues() {
		LinkedHashMap<Value, String> possibleValues = props.getLinkedHashMap("possible-values");
		return possibleValues != null && !possibleValues.isEmpty();
	}

	/**
	 * Adds a possible value without a label.
	 *
	 * @param value The value.
	 * @see #setPossibleValue(Value, String)
	 */
	public void setPossibleValue(Value value) {
		setPossibleValue(value, null);
	}

	/**
	 * Adds a possible value with its label. Numbers are converted to the domain
	 * type. If the value is already set, its label is replaced and its position
	 * is kept.
	 *
	 * @param value The value.
	 * @param label The label to show for the value, may be null.
	 * @throws NullPointerException     If the value is null.
	 * @throws IllegalArgumentException If the value does not fit the domain, or
	 *                                  it is the first possible value and a
	 *                                  different default value is set.
	 * @see Column#setPossibleValue(Value, String)
	 */
	public void setPossibleValue(Value value, String label) {
		Value accepted = validateValue(value, "Possible value");
		LinkedHashMap<Value, String> possibleValues = props.getLinkedHashMap("possible-values");
		if (possibleValues == null) {
			possibleValues = new LinkedHashMap<>();
			props.put("possible-values", possibleValues);
		}
		/* Restricting the domain would leave the default out. */
		Value defaultValue = getDefaultValue();
		if (possibleValues.isEmpty() && defaultValue != null && !defaultValue.equals(accepted)) {
			StringBuilder msg = new StringBuilder();
			msg.append("Default value ");
			msg.append(defaultValue);
			msg.append(" of domain ");
			msg.append(getName());
			msg.append(" would not be a possible value. Set the possible values first.");
			throw new IllegalArgumentException(msg.toString());
		}
		possibleValues.put(accepted, label);
	}

	/**
	 * Removes a possible value and its label. Does nothing if the value is not
	 * set.
	 *
	 * @param value The value to remove.
	 * @throws NullPointerException     If the value is null.
	 * @throws IllegalArgumentException If the value is not compatible with the
	 *                                  type.
	 * @throws IllegalStateException    If the value is the default value. Change
	 *                                  or clear the default value first.
	 */
	public void removePossibleValue(Value value) {
		Objects.requireNonNull(value, "Possible value can not be null");
		Value accepted = getType().accept(value);
		Value defaultValue = getDefaultValue();
		if (defaultValue != null && defaultValue.equals(accepted)) {
			StringBuilder msg = new StringBuilder();
			msg.append("Possible value ");
			msg.append(accepted);
			msg.append(" is the default value of domain ");
			msg.append(getName());
			throw new IllegalStateException(msg.toString());
		}
		LinkedHashMap<Value, String> possibleValues = props.getLinkedHashMap("possible-values");
		if (possibleValues != null) {
			possibleValues.remove(accepted);
		}
	}

	/**
	 * Removes all the possible values, so the domain is no longer restricted.
	 */
	public void clearPossibleValues() {
		LinkedHashMap<Value, String> possibleValues = props.getLinkedHashMap("possible-values");
		if (possibleValues != null) {
			possibleValues.clear();
		}
	}

	/**
	 * Compares the database structure of two domains: the name, ignoring case,
	 * and the data type (type, length and decimals). The other properties,
	 * like the header, the label or the default value, are user interface or
	 * validation properties that may change over time, and are not compared.
	 *
	 * @param o The object to compare to.
	 * @return True if it is a domain with the same name and data type.
	 */
	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof Domain other)) {
			return false;
		}
		return name.equalsIgnoreCase(other.name) && dataType.equals(other.dataType);
	}

	/**
	 * Hash code consistent with {@link #equals(Object)}: from the name in upper
	 * case and the data type.
	 *
	 * @return The hash code.
	 */
	@Override
	public int hashCode() {
		String key = name.toUpperCase(Locale.ROOT);
		return Objects.hash(key, dataType);
	}

	/**
	 * Copies the domain with all its properties. The data type is shared, since
	 * it is immutable.
	 *
	 * @param copier The copier of the copy operation.
	 * @return The copy.
	 */
	@Override
	public Domain copy(Copier copier) {
		Domain copy = new Domain(name, dataType);
		copier.register(this, copy);
		for (Object key : props.keys()) {
			copy.props.putObject(key, copier.copy(props.getObject(key, Object.class)));
		}
		return copy;
	}

	/**
	 * Checks that a default or possible value fits the domain, nullable if its
	 * type is.
	 *
	 * @param value The value.
	 * @param what  What the value is, for error messages.
	 * @return The value, converted to the domain type if it is a number.
	 * @throws NullPointerException     If the value is null.
	 * @throws IllegalArgumentException If the value does not fit the domain.
	 */
	private Value validateValue(Value value, String what) {
		Types type = getType();
		StringBuilder owner = new StringBuilder();
		owner.append("domain ");
		owner.append(getName());
		return Column.validateValue(
				value, type, getLength(), getDecimals(), type.isNullable(), what, owner.toString());
	}
}
