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
package msfx.lib.ui.chart.indicators;

import msfx.lib.app.LibTexts;
import msfx.lib.app.Text;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.ui.chart.indicators.averages.ExponentialMovingAverage;
import msfx.lib.ui.chart.indicators.averages.LeastSquaresMovingAverage;
import msfx.lib.ui.chart.indicators.averages.SimpleMovingAverage;
import msfx.lib.ui.chart.indicators.averages.TrendSpine;
import msfx.lib.ui.chart.indicators.averages.WeightedMovingAverage;

/**
 * The indicators that can be installed in a chart, a closed list: the menu of
 * the chart is built from it, and adding an indicator is adding a constant,
 * with the compiler pointing at every switch to complete.
 * <p>
 * Each kind describes its parameters with metadata, a list of columns with
 * their type, label and default value, so the dialog that asks for them is
 * built from the columns, and later the forms built from metadata can take
 * its place; the values come back as a record, which the kind validates and
 * creates the indicator from.
 *
 * @author Miquel Sas
 */
public enum IndicatorKind {
	/**
	 * The simple moving average of the closes.
	 */
	SMA,
	/**
	 * The exponential moving average of the closes.
	 */
	EMA,
	/**
	 * The weighted moving average of the closes, the weights falling in a
	 * straight line into the past.
	 */
	WMA,
	/**
	 * The least-squares moving average of the closes, the regression line of
	 * the window read at its last bar.
	 */
	LSMA,
	/**
	 * The trend spine, a centered Gaussian fit of the mean of the open, high,
	 * low and close.
	 */
	TREND_SPINE;

	/**
	 * The name of the parameter of the period of an average, in bars.
	 */
	public static final String PERIOD = "PERIOD";
	/**
	 * The default period of the moving average and the trend spine, 34, a
	 * number of the Fibonacci series, the periods the author prefers; for the
	 * trend spine, a window of 17 bars at each side.
	 */
	private static final int DEFAULT_PERIOD = 34;
	/**
	 * The name of the parameter of the smoothing of a moving average, the bars
	 * of the weighted average of its values, one for no smoothing.
	 */
	public static final String SMOOTHING = "SMOOTHING";
	/**
	 * The name of the parameter of the band of an average, whether it is drawn.
	 */
	public static final String BAND = "BAND";
	/**
	 * The name of the parameter of the number of deviations from the fit to the
	 * lines of the band.
	 */
	public static final String DEVIATIONS = "DEVIATIONS";
	/**
	 * The default number of deviations of the band.
	 */
	private static final double DEFAULT_DEVIATIONS = 2.0;

	/**
	 * @return The name of the kind, a localized text.
	 */
	public Text getName() {
		Text name = switch (this) {
			case SMA:
				yield LibTexts.Chart.INDICATOR_SMA;
			case EMA:
				yield LibTexts.Chart.INDICATOR_EMA;
			case WMA:
				yield LibTexts.Chart.INDICATOR_WMA;
			case LSMA:
				yield LibTexts.Chart.INDICATOR_LSMA;
			case TREND_SPINE:
				yield LibTexts.Chart.INDICATOR_TREND_SPINE;
		};
		return name;
	}

	/**
	 * Returns the name of an installed average, the name of its kind followed by
	 * its period, its smoothing if there is one and, with the band, its
	 * deviations, like "Simple moving average 34", "Weighted moving average 377,
	 * 13" or "Trend spine 34 ± 2.0σ".
	 *
	 * @param name   The name of the kind, in the language of the session.
	 * @param values The values of the parameters.
	 * @return The name of the indicator.
	 */
	public static String displayName(String name, Record values) {
		Value periodValue = values.getValue(PERIOD);
		Value bandValue = values.getValue(BAND);
		Value deviationsValue = values.getValue(DEVIATIONS);
		int smoothing = smoothingOf(values);
		StringBuilder text = new StringBuilder();
		text.append(name);
		text.append(" ");
		text.append(periodValue.getInteger());
		if (smoothing > 1) {
			text.append(", ");
			text.append(smoothing);
		}
		if (bandValue.getBoolean()) {
			text.append(" ± ");
			text.append(deviationsValue.getDouble());
			text.append("σ");
		}
		return text.toString();
	}

	/**
	 * Returns the parameters of the kind, a new list of columns with their
	 * type, label and default value.
	 *
	 * @return The columns of the parameters.
	 */
	public ColumnList getParameters() {
		ColumnList columns = switch (this) {
			case SMA:
				yield movingAverageParameters();
			case EMA:
				yield movingAverageParameters();
			case WMA:
				yield movingAverageParameters();
			case LSMA:
				yield movingAverageParameters();
			case TREND_SPINE:
				yield averageParameters(false);
		};
		return columns;
	}

	/**
	 * @return The parameters of a moving average: those of an average with the
	 *         smoothing.
	 */
	private static ColumnList movingAverageParameters() {
		ColumnList columns = averageParameters(true);
		return columns;
	}

	/**
	 * Returns the parameters of an average: the period, of the moving averages
	 * the bars averaged (of the exponential one, the period that gives its
	 * smoothing factor) and of the trend spine the bars of the window; of the
	 * moving averages, the smoothing, one by default, no smoothing; whether the
	 * band is drawn, off by default; and its deviations.
	 *
	 * @param smoothed Whether the average has the smoothing.
	 * @return The columns.
	 */
	private static ColumnList averageParameters(boolean smoothed) {
		Column period = new Column(PERIOD, Types.INTEGER, -1, -1);
		period.setLabelDefault("Period");
		period.setDefaultValue(new Value(DEFAULT_PERIOD));
		Column smoothing = new Column(SMOOTHING, Types.INTEGER, -1, -1);
		smoothing.setLabelDefault("Smoothing");
		smoothing.setDefaultValue(new Value(1));
		Column band = new Column(BAND, Types.BOOLEAN, -1, -1);
		band.setLabelDefault("Band");
		band.setDefaultValue(new Value(false));
		Column deviations = new Column(DEVIATIONS, Types.DOUBLE, -1, -1);
		deviations.setLabelDefault("Deviations");
		deviations.setDefaultValue(new Value(DEFAULT_DEVIATIONS));
		ColumnList columns = new ColumnList();
		columns.add(period);
		if (smoothed) {
			columns.add(smoothing);
		}
		columns.add(band);
		columns.add(deviations);
		return columns;
	}

	/**
	 * @param values The values of the parameters of a moving average.
	 * @return The problem of its period or its smoothing, or null if both are
	 *         valid.
	 */
	private static Text movingAverageProblem(Record values) {
		Value periodValue = values.getValue(PERIOD);
		int period = periodValue.getInteger();
		if (period < 1) {
			return LibTexts.Chart.PERIOD_AT_LEAST_ONE;
		}
		Value smoothingValue = values.getValue(SMOOTHING);
		int smoothing = smoothingValue.getInteger();
		if (smoothing < 1) {
			return LibTexts.Chart.SMOOTHING_AT_LEAST_ONE;
		}
		return null;
	}

	/**
	 * Validates the values of the parameters.
	 *
	 * @param values The values, a record of the columns of the parameters.
	 * @return The problem, a localized text, or null if the values are valid.
	 */
	public Text validate(Record values) {
		Value periodValue = values.getValue(PERIOD);
		int period = periodValue.getInteger();
		Text problem = switch (this) {
			case SMA:
				yield movingAverageProblem(values);
			case EMA:
				yield movingAverageProblem(values);
			case WMA:
				yield movingAverageProblem(values);
			case LSMA:
				yield movingAverageProblem(values);
			case TREND_SPINE:
				yield period < 3 ? LibTexts.Chart.PERIOD_AT_LEAST_THREE : null;
		};
		if (problem != null) {
			return problem;
		}
		Value deviationsValue = values.getValue(DEVIATIONS);
		double deviations = deviationsValue.getDouble();
		if (!(deviations > 0)) {
			return LibTexts.Chart.DEVIATIONS_POSITIVE;
		}
		return null;
	}

	/**
	 * Creates an indicator of the kind with the values of its parameters, already
	 * validated.
	 *
	 * @param values The values, a record of the columns of the parameters.
	 * @return A new indicator.
	 */
	public Indicator create(Record values) {
		Value periodValue = values.getValue(PERIOD);
		int period = periodValue.getInteger();
		Value bandValue = values.getValue(BAND);
		boolean band = bandValue.getBoolean();
		Value deviationsValue = values.getValue(DEVIATIONS);
		double deviations = deviationsValue.getDouble();
		int smoothing = smoothingOf(values);
		Indicator indicator = switch (this) {
			case SMA:
				yield new SimpleMovingAverage(period, smoothing, band, deviations);
			case EMA:
				yield new ExponentialMovingAverage(period, smoothing, band, deviations);
			case WMA:
				yield new WeightedMovingAverage(period, smoothing, band, deviations);
			case LSMA:
				yield new LeastSquaresMovingAverage(period, smoothing, band, deviations);
			case TREND_SPINE:
				yield new TrendSpine(period, band, deviations);
		};
		return indicator;
	}

	/**
	 * @param values The values of the parameters of an average.
	 * @return The smoothing, one if the average has none, as the trend spine.
	 */
	private static int smoothingOf(Record values) {
		ColumnList columns = values.columns();
		int index = columns.indexOf(SMOOTHING);
		if (index < 0) {
			return 1;
		}
		Value smoothingValue = values.getValue(index);
		int smoothing = smoothingValue.getInteger();
		return smoothing;
	}
}
