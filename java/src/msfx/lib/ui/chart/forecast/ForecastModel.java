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
 * The curve is the first line of an indicator of the chart. The model is given
 * what is known at a bar t over its context, the points of the curve (ADR 0032)
 * or the closes (ADR 0039), and answers the final curve from its provisional
 * bars to the horizon, with a range if it gives one.
 *
 * @param name    The name of the model, unique among those of a series, like
 *                the name of its training run.
 * @param curve   The indicator whose first line is the curve.
 * @param context The bars the model is given, up to t included.
 * @param tail    The provisional bars of the curve at t, the first bars of the
 *                forecast, up to t included; zero for a curve that looks only
 *                back, like the moving average, whose forecast starts at t + 1.
 * @param horizon The bars after t forecast.
 * @param periods The periods of the data the model was trained on.
 * @param test    How the model did on the test period.
 * @author Miquel Sas
 */
public record ForecastModel(String name, Indicator curve, int context, int tail, int horizon, List<Period> periods,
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
	 * @param future      The skill over the bars after t, against the curve held.
	 * @param provisional The skill over the provisional bars, up to t, against
	 *                    the provisional curve.
	 * @param priceHeld   The skill over the bars after t against the price held:
	 *                    what the model foresees beyond the bars known at t that
	 *                    the curve still averages.
	 * @param coverage    The share of the bars whose curve fell in the range.
	 * @param rangeGain   How much better the range is than one of fixed width.
	 */
	public record Measures(double future, double provisional, double priceHeld, double coverage, double rangeGain) {
	}
}
