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

import javafx.scene.paint.Color;
import msfx.lib.app.LibTexts;
import msfx.lib.app.Text;
import msfx.lib.ui.chart.ChartStyle;

/**
 * The periods of the calendar cut of the data a model was trained on, by their
 * role in the training: a forecast in the training period proves nothing, the
 * model learned those bars; in the validation period it is slightly favourable,
 * the period chose the version kept; in the test period, never seen, it is
 * honest.
 *
 * @author Miquel Sas
 */
public enum ForecastPeriod {
	/**
	 * The bars the model learned from.
	 */
	TRAINING,
	/**
	 * The bars that chose when to stop and the version kept.
	 */
	VALIDATION,
	/**
	 * The bars never seen, where the skill is measured.
	 */
	TEST;

	/**
	 * @return The name of the period.
	 */
	public Text getName() {
		Text name = switch (this) {
			case TRAINING:
				yield LibTexts.Chart.PERIOD_TRAINING;
			case VALIDATION:
				yield LibTexts.Chart.PERIOD_VALIDATION;
			case TEST:
				yield LibTexts.Chart.PERIOD_TEST;
		};
		return name;
	}

	/**
	 * @return The color of the shading of the period, opaque.
	 */
	public Color getColor() {
		Color color = switch (this) {
			case TRAINING:
				yield ChartStyle.PERIOD_TRAINING;
			case VALIDATION:
				yield ChartStyle.PERIOD_VALIDATION;
			case TEST:
				yield ChartStyle.PERIOD_TEST;
		};
		return color;
	}
}
