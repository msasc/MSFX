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
package msfx.lib.trade.ui.chart.series;

/**
 * The ways of drawing the bars of a series, a closed list.
 *
 * @author Miquel Sas
 */
public enum ChartType {
	/**
	 * A line through the closes.
	 */
	LINE,
	/**
	 * Bars from the low to the high, with the open on the left and the close on
	 * the right.
	 */
	BAR,
	/**
	 * Candles: a body from the open to the close and a wick from the low to the
	 * high.
	 */
	CANDLE
}
