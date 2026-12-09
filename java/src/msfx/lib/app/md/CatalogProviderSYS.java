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
package msfx.lib.app.md;

import java.util.List;
import java.util.Objects;

import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Domain;
import msfx.lib.md.Table;

/**
 * Catalog provider of the system tables of the library, like the trace of
 * batch processes or a logger table, shared by every application built on it.
 * The library does not know the schemas of each application, so the provider
 * defines its tables only in the schema given when it is created. Empty at
 * this first stage: the tables are defined as the library needs them.
 *
 * @author Miquel Sas
 */
public class CatalogProviderSYS implements CatalogProvider {

	/**
	 * The schema of the system tables in the application database.
	 */
	private final String schema;

	/**
	 * Creates the provider.
	 *
	 * @param schema The schema of the system tables in the application
	 *               database.
	 * @throws NullPointerException If the schema is null.
	 */
	public CatalogProviderSYS(String schema) {
		this.schema = Objects.requireNonNull(schema, "Schema can not be null");
	}

	/**
	 * @param name The domain name.
	 * @return Null: no domains are defined yet.
	 */
	@Override
	public Domain getDomain(String name) {
		return null;
	}

	/**
	 * @param schema The schema.
	 * @param name   The table name.
	 * @return Null: no tables are defined yet.
	 */
	@Override
	public Table getTable(String schema, String name) {
		return null;
	}

	/**
	 * @return An empty list: no domains are defined yet.
	 */
	@Override
	public List<String> getAllDomainNames() {
		return List.of();
	}

	/**
	 * @param schema The schema.
	 * @return An empty list: no tables are defined yet, in the schema of the
	 *         provider or any other.
	 */
	@Override
	public List<String> getAllTableNames(String schema) {
		return List.of();
	}

	/**
	 * @return The schema of the system tables, for debugging.
	 */
	@Override
	public String toString() {
		StringBuilder b = new StringBuilder();
		b.append("CatalogProviderSYS(");
		b.append(schema);
		b.append(")");
		return b.toString();
	}
}
