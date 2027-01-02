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
package msfx.lib.trade.forecast;

import java.util.List;

/**
 * The models that forecast on a chart, of any series, given to the chart when it
 * is opened: the narrow interface between the chart, that does not know where the
 * models are nor how they run, and the training (ADR 0037, 0043). Those trained
 * in Python are in {@link ModelCatalog}.
 *
 * @author Miquel Sas
 */
public interface ForecastModels {

	/**
	 * Lists the models, whatever series they were trained on.
	 *
	 * @return The models, the newest first, empty if there are none.
	 * @throws Exception If the models can not be read.
	 */
	List<ForecastModel> list() throws Exception;

	/**
	 * Opens a model to forecast with it.
	 *
	 * @param model A model of the list.
	 * @return Its forecaster.
	 * @throws Exception If the model can not be opened.
	 */
	Forecaster open(ForecastModel model) throws Exception;

	/**
	 * @return The models of a chart without any: the list is empty, and none can
	 *         be opened.
	 */
	static ForecastModels none() {
		ForecastModels models = new ForecastModels() {
			@Override
			public List<ForecastModel> list() {
				return List.of();
			}

			@Override
			public Forecaster open(ForecastModel model) {
				throw new IllegalArgumentException("There are no models to open");
			}
		};
		return models;
	}
}
