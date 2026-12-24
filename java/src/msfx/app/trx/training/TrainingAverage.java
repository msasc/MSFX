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
package msfx.app.trx.training;

import msfx.lib.app.Text;
import msfx.lib.md.Record;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;

/**
 * An average that looks only back, chosen to train its forecast on a dataset
 * of prices. The weights of the closes in it are those of the indicator of the
 * chart (see {@link AverageIndicator#getWeights()}), given to Python with the
 * request of the training: the average is defined only in the library.
 *
 * @param kind      The kind of indicator, an average (see
 *                  {@link TrainingCurves#isAverage(IndicatorKind)}).
 * @param period    The period.
 * @param smoothing The smoothing, one for none.
 *
 * @author Miquel Sas
 */
public record TrainingAverage(IndicatorKind kind, int period, int smoothing) {

	/**
	 * @return The problem of its period or its smoothing, or null if they are
	 *         valid for its kind.
	 */
	public Text validate() {
		Record values = TrainingCurves.getParameters(kind, period, smoothing);
		Text problem = kind.validate(values);
		return problem;
	}

	/**
	 * @return Its code in the names of the runs, like WMA55S5.
	 */
	public String getCode() {
		String code = TrainingCurves.getCode(kind, period, smoothing);
		return code;
	}

	/**
	 * @return The bars of its window, the bar itself included; the average must
	 *         be valid.
	 */
	public int getWindow() {
		Indicator indicator = TrainingCurves.create(kind, period, smoothing);
		int window = indicator.getBarsBack() + 1;
		return window;
	}

	/**
	 * Describes the average for the launcher of Python, with its weights; the
	 * average must be valid.
	 *
	 * @return The kind, the code, the period, the smoothing and the weight of
	 *         each close of the window, the bar itself first.
	 */
	public JSONObject toJSON() {
		AverageIndicator indicator = (AverageIndicator) TrainingCurves.create(kind, period, smoothing);
		double[] values = indicator.getWeights();
		JSONArray weights = new JSONArray();
		for (double value : values) {
			weights.add(value);
		}
		JSONObject average = new JSONObject();
		average.put("kind", kind.name());
		average.put("code", getCode());
		average.put("period", period);
		average.put("smoothing", smoothing);
		average.put("weights", weights);
		return average;
	}
}
