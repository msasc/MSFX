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
 * What the chart gives a model at a bar t, all of it known at t: a model takes
 * what it was trained on, the points of the curve or the closes of the bars
 * with the time of the bar. The arrays have the bars of the context of the
 * model, oldest first, the bar t the last one.
 *
 * @param curve  The curve as known at t.
 * @param closes The closes of the bars.
 * @param time   The start of the bar t, UTC milliseconds.
 * @author Miquel Sas
 */
public record ForecastInput(double[] curve, double[] closes, long time) {
}
