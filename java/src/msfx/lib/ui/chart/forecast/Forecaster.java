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
package msfx.lib.ui.chart.forecast;

/**
 * Runs a model, the narrow interface through which the chart forecasts without
 * knowing how the model is stored or run: the application implements it, as
 * TRX does with ONNX Runtime.
 *
 * @author Miquel Sas
 */
public interface Forecaster {

	/**
	 * Forecasts a batch of curves.
	 *
	 * @param curves The curves as known at their bars t, one row each, the bars
	 *               of the context of the model, oldest first.
	 * @return The forecasts, one row each, the bars from t - tail + 1 to t +
	 *         horizon, as prices.
	 * @throws Exception If the model can not be run.
	 */
	float[][] forecast(float[][] curves) throws Exception;
}
