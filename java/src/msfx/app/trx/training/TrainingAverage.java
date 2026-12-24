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
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Value;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;

/**
 * An average of the chart that looks only back, whose forecast is trained on a
 * dataset of prices. The weights of the closes in it are those of the indicator
 * of the chart (see {@link AverageIndicator#getWeights()}), given to Python with
 * the request of the training: the average is defined only in the library. The
 * catalog of the models creates with it the curve of a model, so the chart
 * draws the average the model was trained on.
 *
 * @param kind      The kind of indicator, one of those of {@link #getKinds()}.
 * @param period    The period.
 * @param smoothing The smoothing, one for none.
 *
 * @author Miquel Sas
 */
public record TrainingAverage(IndicatorKind kind, int period, int smoothing) {

	/**
	 * @return The kinds of average whose forecast can be trained, weighted sums of
	 *         the closes up to the bar, a new array.
	 */
	public static IndicatorKind[] getKinds() {
		IndicatorKind[] kinds = { IndicatorKind.WMA, IndicatorKind.SMA, IndicatorKind.EMA, IndicatorKind.LSMA };
		return kinds;
	}

	/**
	 * @return The values of the parameters of the indicator, without the band, the
	 *         rest as their defaults.
	 */
	private Record getParameters() {
		ColumnList columns = kind.getParameters();
		Value[] values = new Value[columns.size()];
		for (int i = 0; i < columns.size(); i++) {
			values[i] = columns.get(i).getDefaultValue();
		}
		int periodIndex = columns.indexOf(IndicatorKind.PERIOD);
		values[periodIndex] = new Value(period);
		int smoothingIndex = columns.indexOf(IndicatorKind.SMOOTHING);
		values[smoothingIndex] = new Value(smoothing);
		int bandIndex = columns.indexOf(IndicatorKind.BAND);
		values[bandIndex] = new Value(false);
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * @return The problem of its period or its smoothing, or null if they are
	 *         valid for its kind.
	 */
	public Text validate() {
		Record values = getParameters();
		Text problem = kind.validate(values);
		return problem;
	}

	/**
	 * @return A new indicator of the average, without the band; the average must
	 *         be valid.
	 */
	public AverageIndicator createIndicator() {
		Record values = getParameters();
		AverageIndicator indicator = (AverageIndicator) kind.create(values);
		return indicator;
	}

	/**
	 * @return Its code in the names of the runs: that of its kind, the period and,
	 *         after an S, the smoothing if there is one, like WMA55S5.
	 */
	public String getCode() {
		StringBuilder code = new StringBuilder();
		code.append(kind.name());
		code.append(period);
		if (smoothing > 1) {
			code.append("S");
			code.append(smoothing);
		}
		return code.toString();
	}

	/**
	 * @return The bars of its window, the bar itself included; the average must
	 *         be valid.
	 */
	public int getWindow() {
		AverageIndicator indicator = createIndicator();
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
		AverageIndicator indicator = createIndicator();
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
