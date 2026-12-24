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

import msfx.app.trx.TRXTexts;
import msfx.lib.app.Text;
import msfx.lib.ui.chart.indicators.IndicatorKind;

/**
 * What a dataset of the forecast schemes holds, and with it the scheme that
 * trains on it.
 * <p>
 * The averages that look only back are sums of the closes by fixed weights, so
 * the prices of a series are enough to train any of them, chosen when the
 * training is launched (ADR 0039). The trend spine, centered, is forecast from
 * its own points as known at each bar, computed when the dataset is generated
 * (ADR 0032).
 *
 * @author Miquel Sas
 */
public enum DatasetContent {
	/**
	 * The prices of a series, for any average that looks only back.
	 */
	PRICES,
	/**
	 * The prices and the trend spine of a period, final and as known at each
	 * bar.
	 */
	TREND_SPINE;

	/**
	 * @return The kind of the datasets: their folder in the root of the training
	 *         data (ADR 0033), and the kind written in their manifest.
	 */
	public String getKind() {
		String kind = switch (this) {
			case PRICES:
				yield "prices";
			case TREND_SPINE:
				yield "curves";
		};
		return kind;
	}

	/**
	 * @return The name shown to choose it.
	 */
	public Text getName() {
		Text name = switch (this) {
			case PRICES:
				yield TRXTexts.Training.PRICES;
			case TREND_SPINE:
				yield IndicatorKind.TREND_SPINE.getName();
		};
		return name;
	}

	/**
	 * @return Whether it has a curve, of a period.
	 */
	public boolean hasCurve() {
		boolean curve = switch (this) {
			case PRICES:
				yield false;
			case TREND_SPINE:
				yield true;
		};
		return curve;
	}
}
