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

import java.util.Arrays;

/**
 * What a model answers at a bar t, as prices, a value for each bar forecast,
 * from t - tail + 1 to t + horizon: the curve and, if the model gives it, the
 * range where the curve is expected to be, NaN without one.
 *
 * @param values The forecast of the curve.
 * @param lows   The low end of the range.
 * @param highs  The high end of the range.
 * @author Miquel Sas
 */
public record ForecastValues(double[] values, double[] lows, double[] highs) {

	/**
	 * @param values The forecast of the curve.
	 * @return The answer of a model that gives no range.
	 */
	public static ForecastValues withoutRange(double[] values) {
		double[] lows = new double[values.length];
		double[] highs = new double[values.length];
		Arrays.fill(lows, Double.NaN);
		Arrays.fill(highs, Double.NaN);
		ForecastValues answer = new ForecastValues(values, lows, highs);
		return answer;
	}
}
