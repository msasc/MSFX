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
package msfx.app.trx.trading;

import msfx.app.trx.training.TrainingAverage;
import msfx.lib.ui.chart.indicators.IndicatorKind;

/**
 * The two averages of the trading agent, drawn in its images and crossed by one
 * of the simple rules. Fixed in the first version.
 *
 * @author Miquel Sas
 */
final class TradingAverages {
	private TradingAverages() { }

	/**
	 * The fast average.
	 */
	static final TrainingAverage FAST = new TrainingAverage(IndicatorKind.WMA, 89, 55);
	/**
	 * The slow average.
	 */
	static final TrainingAverage SLOW = new TrainingAverage(IndicatorKind.WMA, 377, 1);
}
