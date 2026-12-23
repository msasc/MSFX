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
 * A model that forecasts a curve of the chart from its own points (ADR 0032),
 * as the chart shows and uses it. The curve is an indicator of the chart: its
 * first line, as known at a bar t, over the context of the model, is what the
 * model is given; it answers the final curve from its provisional bars to the
 * horizon.
 *
 * @param name             The name of the model, unique among those of a
 *                         series, like the name of its training run.
 * @param curve            The indicator whose first line is the curve.
 * @param context          The bars the model is given, up to t included.
 * @param tail             The provisional bars of the curve at t, the first
 *                         bars of the forecast, up to t included; zero for a
 *                         curve that looks only back, like the moving
 *                         average, whose forecast starts at t + 1.
 * @param horizon          The bars after t forecast.
 * @param periods          The periods of the data the model was trained on.
 * @param testFuture       The skill on the test period over the bars after t,
 *                         against the provisional curve held.
 * @param testProvisional  The skill on the test period over the provisional
 *                         bars, up to t, NaN if the curve has none.
 * @author Miquel Sas
 */
public record ForecastModel(String name, Indicator curve, int context, int tail, int horizon, List<Period> periods,
		double testFuture, double testProvisional) {

	/**
	 * A period of the data a model was trained on.
	 *
	 * @param period    The role of the period in the training.
	 * @param firstTime The start of its first bar, UTC milliseconds.
	 * @param lastTime  The start of its last bar, UTC milliseconds.
	 */
	public record Period(ForecastPeriod period, long firstTime, long lastTime) {
	}
}
