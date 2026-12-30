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

import java.util.List;

import msfx.lib.ui.chart.indicators.Indicator;

/**
 * A model that forecasts a curve of the chart, as the chart shows and uses it.
 * The curve is the first line of an indicator that looks only back, an average
 * of the closes (ADR 0039). The model is given the closes known at a bar t over
 * its context, and answers the curve from t + 1 to the horizon, with a range if
 * it gives one. It counts in bars and works in units of the volatility, so it
 * forecasts any series, not only the one it was trained on (ADR 0043).
 *
 * @param name    The name of the model, unique, like the name of its training
 *                run.
 * @param curve   The indicator whose first line is the curve; it looks only
 *                back.
 * @param context The bars the model is given, up to t included.
 * @param horizon The bars after t forecast.
 * @param periods The periods of the data the model was trained on.
 * @param test    How the model did on the test period of the series it was
 *                trained on.
 * @author Miquel Sas
 */
public record ForecastModel(String name, Indicator curve, int context, int horizon, List<Period> periods,
		Measures test) {

	/**
	 * A period of the data a model was trained on.
	 *
	 * @param period    The role of the period in the training.
	 * @param firstTime The start of its first bar, UTC milliseconds.
	 * @param lastTime  The start of its last bar, UTC milliseconds.
	 */
	public record Period(ForecastPeriod period, long firstTime, long lastTime) {
	}

	/**
	 * The measures of a model over a period, NaN those it does not have. A skill
	 * is one less the error of the model divided by that of a reference: zero is
	 * as good as the reference, one perfect.
	 *
	 * @param curveHeld The skill against the curve held at its value at t.
	 * @param priceHeld The skill against the price held: what the model foresees
	 *                  beyond the bars known at t that the curve still averages.
	 * @param coverage  The share of the bars whose curve fell in the range.
	 * @param rangeGain How much better the range is than one of fixed width.
	 */
	public record Measures(double curveHeld, double priceHeld, double coverage, double rangeGain) {
	}
}
