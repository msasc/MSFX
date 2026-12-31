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
package msfx.app.trx.trading;

import java.util.ArrayList;
import java.util.List;

import javafx.util.StringConverter;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * A dataset of prices, as the launcher lists it.
 *
 * @param name         The name, its folder.
 * @param description  What it holds, in a few words.
 * @param serverId     The code of the server of its series, or null.
 * @param instrumentId The code of the instrument of its series, or null.
 *
 * @author Miquel Sas
 */
public record PriceDataset(String name, String description, String serverId, String instrumentId) {

	/**
	 * The kind of the datasets of prices.
	 */
	private static final String KIND = "prices";

	/**
	 * Reads the datasets of prices among those the launcher lists.
	 *
	 * @param listed The datasets, as the launcher describes them.
	 * @return The datasets of prices.
	 */
	public static List<PriceDataset> readAll(JSONArray listed) {
		List<PriceDataset> datasets = new ArrayList<>();
		for (JSONEntry entry : listed) {
			JSONObject object = entry.getObject();
			String kind = object.get("kind").getString();
			if (!KIND.equals(kind)) {
				continue;
			}
			String name = object.get("name").getString();
			String description = object.get("description").getString();
			JSONEntry server = object.get("server");
			JSONEntry instrument = object.get("instrument");
			String serverId = server.isString() ? server.getString() : null;
			String instrumentId = instrument.isString() ? instrument.getString() : null;
			datasets.add(new PriceDataset(name, description, serverId, instrumentId));
		}
		return datasets;
	}

	/**
	 * @return The converter that shows the datasets by name in a combo box.
	 */
	static StringConverter<PriceDataset> createConverter() {
		StringConverter<PriceDataset> converter = new StringConverter<>() {
			@Override
			public String toString(PriceDataset dataset) {
				String name = dataset != null ? dataset.name() : "";
				return name;
			}

			@Override
			public PriceDataset fromString(String text) {
				throw new UnsupportedOperationException("The combo box is not editable");
			}
		};
		return converter;
	}
}
