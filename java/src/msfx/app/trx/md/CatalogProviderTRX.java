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
package msfx.app.trx.md;

import java.util.List;

import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Domain;
import msfx.lib.md.Table;

/**
 * Catalog provider of the domains and tables of the TRX application, in its
 * schemas TRX_DAT, TRX_SYS and TRX_TMP. Empty at this first stage: the tables
 * are defined as the application needs them.
 *
 * @author Miquel Sas
 */
public class CatalogProviderTRX implements CatalogProvider {

	/**
	 * Creates the provider.
	 */
	public CatalogProviderTRX() {
	}

	/**
	 * @return The namespace of the TRX tables in the keys of their texts, trx.
	 */
	@Override
	public String getNamespace() {
		return "trx";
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
	 * @return An empty list: no tables are defined yet.
	 */
	@Override
	public List<String> getAllTableNames(String schema) {
		return List.of();
	}
}
