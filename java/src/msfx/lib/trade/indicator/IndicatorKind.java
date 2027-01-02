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
package msfx.lib.trade.indicator;

import msfx.lib.app.Text;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.indicator.averages.ExponentialMovingAverage;
import msfx.lib.trade.indicator.averages.LeastSquaresMovingAverage;
import msfx.lib.trade.indicator.averages.ShiftedWeightedMovingAverage;
import msfx.lib.trade.indicator.averages.SimpleMovingAverage;
import msfx.lib.trade.indicator.averages.TrendSpine;
import msfx.lib.trade.indicator.averages.WeightedMovingAverage;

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
	 * The weighted moving average of the closes and the same average moved
	 * towards the price by a factor of their mean difference over the last bars.
	 */
	SHIFTED_WMA,
	/**
	 * The weighted moving average of the closes and the same average moved by a
	 * factor of its mean difference with a fast weighted average, instead of
	 * with the closes.
	 */
	SMOOTH_SHIFTED_WMA,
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
	 * The default period of the shifted average.
	 */
	private static final int DEFAULT_SHIFTED_PERIOD = 377;
	/**
	 * The name of the parameter of the shift period of the shifted average, the
	 * bars whose differences from the average are averaged.
	 */
	public static final String SHIFT_PERIOD = "SHIFT_PERIOD";
	/**
	 * The default shift period of the shifted average.
	 */
	private static final int DEFAULT_SHIFT_PERIOD = 89;
	/**
	 * The name of the parameter of the factor of the shift.
	 */
	public static final String FACTOR = "FACTOR";
	/**
	 * The default factor of the shift.
	 */
	private static final double DEFAULT_FACTOR = 0.5;
	/**
	 * The default factor of the shift from a fast average.
	 */
	private static final double DEFAULT_SMOOTH_FACTOR = 1.0;
	/**
	 * The name of the parameter of the period of the fast average the shift is
	 * taken from.
	 */
	public static final String FAST_PERIOD = "FAST_PERIOD";
	/**
	 * The default period of the fast average.
	 */
	private static final int DEFAULT_FAST_PERIOD = 89;
	/**
	 * The name of the parameter of the smoothing of the fast average, one for
	 * no smoothing.
	 */
	public static final String FAST_SMOOTHING = "FAST_SMOOTHING";
	/**
	 * The default smoothing of the fast average.
	 */
	private static final int DEFAULT_FAST_SMOOTHING = 55;

	/**
	 * @return The name of the kind, a localized text.
	 */
	public Text getName() {
		Text name = switch (this) {
			case SMA:
				yield TradeTexts.Chart.INDICATOR_SMA;
			case EMA:
				yield TradeTexts.Chart.INDICATOR_EMA;
			case WMA:
				yield TradeTexts.Chart.INDICATOR_WMA;
			case LSMA:
				yield TradeTexts.Chart.INDICATOR_LSMA;
			case SHIFTED_WMA:
				yield TradeTexts.Chart.INDICATOR_SHIFTED_WMA;
			case SMOOTH_SHIFTED_WMA:
				yield TradeTexts.Chart.INDICATOR_SMOOTH_SHIFTED_WMA;
			case TREND_SPINE:
				yield TradeTexts.Chart.INDICATOR_TREND_SPINE;
		};
		return name;
	}

	/**
	 * Returns the name of an installed average, the name of its kind followed by
	 * its period, its smoothing if there is one and, with the band, its
	 * deviations, or of the shifted averages the fast average if there is one,
	 * the shift period and the factor, like "Simple moving average 34", "Weighted
	 * moving average 377, 13", "Trend spine 34 ± 2.0σ", "Shifted weighted moving
	 * average 377, 89 × 0.5" or "Smooth shifted weighted moving average 377,
	 * WMA89S55, 89 × 1.0".
	 *
	 * @param name   The name of the kind, in the language of the session.
	 * @param values The values of the parameters.
	 * @return The name of the indicator.
	 */
	public static String displayName(String name, Record values) {
		Value periodValue = values.getValue(PERIOD);
		int smoothing = smoothingOf(values);
		StringBuilder text = new StringBuilder();
		text.append(name);
		text.append(" ");
		text.append(periodValue.getInteger());
		if (smoothing > 1) {
			text.append(", ");
			text.append(smoothing);
		}
		if (hasParameter(values, BAND)) {
			Value bandValue = values.getValue(BAND);
			if (bandValue.getBoolean()) {
				Value deviationsValue = values.getValue(DEVIATIONS);
				text.append(" ± ");
				text.append(deviationsValue.getDouble());
				text.append("σ");
			}
		}
		if (hasParameter(values, FAST_PERIOD)) {
			Value fastPeriodValue = values.getValue(FAST_PERIOD);
			Value fastSmoothingValue = values.getValue(FAST_SMOOTHING);
			int fastSmoothing = fastSmoothingValue.getInteger();
			text.append(", WMA");
			text.append(fastPeriodValue.getInteger());
			if (fastSmoothing > 1) {
				text.append("S");
				text.append(fastSmoothing);
			}
		}
		if (hasParameter(values, SHIFT_PERIOD)) {
			Value shiftPeriodValue = values.getValue(SHIFT_PERIOD);
			Value factorValue = values.getValue(FACTOR);
			text.append(", ");
			text.append(shiftPeriodValue.getInteger());
			text.append(" × ");
			text.append(factorValue.getDouble());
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
			case SHIFTED_WMA:
				yield shiftedAverageParameters(false);
			case SMOOTH_SHIFTED_WMA:
				yield shiftedAverageParameters(true);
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
	 * Returns the parameters of a shifted average: the period and the smoothing
	 * of the average, those of the fast average if the differences are taken
	 * from one, the bars whose differences are averaged and the factor of their
	 * mean.
	 *
	 * @param fast Whether the differences are taken from a fast average.
	 * @return The columns.
	 */
	private static ColumnList shiftedAverageParameters(boolean fast) {
		Column period = new Column(PERIOD, Types.INTEGER, -1, -1);
		period.setLabelDefault("Period");
		period.setDefaultValue(new Value(DEFAULT_SHIFTED_PERIOD));
		Column smoothing = new Column(SMOOTHING, Types.INTEGER, -1, -1);
		smoothing.setLabelDefault("Smoothing");
		smoothing.setDefaultValue(new Value(1));
		Column fastPeriod = new Column(FAST_PERIOD, Types.INTEGER, -1, -1);
		fastPeriod.setLabelDefault("Fast period");
		fastPeriod.setDefaultValue(new Value(DEFAULT_FAST_PERIOD));
		Column fastSmoothing = new Column(FAST_SMOOTHING, Types.INTEGER, -1, -1);
		fastSmoothing.setLabelDefault("Fast smoothing");
		fastSmoothing.setDefaultValue(new Value(DEFAULT_FAST_SMOOTHING));
		Column shiftPeriod = new Column(SHIFT_PERIOD, Types.INTEGER, -1, -1);
		shiftPeriod.setLabelDefault("Shift period");
		shiftPeriod.setDefaultValue(new Value(DEFAULT_SHIFT_PERIOD));
		Column factor = new Column(FACTOR, Types.DOUBLE, -1, -1);
		factor.setLabelDefault("Factor");
		factor.setDefaultValue(new Value(fast ? DEFAULT_SMOOTH_FACTOR : DEFAULT_FACTOR));
		ColumnList columns = new ColumnList();
		columns.add(period);
		columns.add(smoothing);
		if (fast) {
			columns.add(fastPeriod);
			columns.add(fastSmoothing);
		}
		columns.add(shiftPeriod);
		columns.add(factor);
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
			return TradeTexts.Chart.PERIOD_AT_LEAST_ONE;
		}
		Value smoothingValue = values.getValue(SMOOTHING);
		int smoothing = smoothingValue.getInteger();
		if (smoothing < 1) {
			return TradeTexts.Chart.SMOOTHING_AT_LEAST_ONE;
		}
		return null;
	}

	/**
	 * @param values The values of the parameters of a shifted average.
	 * @return The first problem of its parameters, or null if all are valid.
	 */
	private static Text shiftedAverageProblem(Record values) {
		Text averageProblem = movingAverageProblem(values);
		if (averageProblem != null) {
			return averageProblem;
		}
		if (hasParameter(values, FAST_PERIOD)) {
			Value fastPeriodValue = values.getValue(FAST_PERIOD);
			int fastPeriod = fastPeriodValue.getInteger();
			if (fastPeriod < 1) {
				return TradeTexts.Chart.FAST_PERIOD_AT_LEAST_ONE;
			}
			Value fastSmoothingValue = values.getValue(FAST_SMOOTHING);
			int fastSmoothing = fastSmoothingValue.getInteger();
			if (fastSmoothing < 1) {
				return TradeTexts.Chart.FAST_SMOOTHING_AT_LEAST_ONE;
			}
		}
		Value shiftPeriodValue = values.getValue(SHIFT_PERIOD);
		int shiftPeriod = shiftPeriodValue.getInteger();
		if (shiftPeriod < 1) {
			return TradeTexts.Chart.SHIFT_PERIOD_AT_LEAST_ONE;
		}
		Value factorValue = values.getValue(FACTOR);
		double factor = factorValue.getDouble();
		if (!(factor > 0)) {
			return TradeTexts.Chart.FACTOR_POSITIVE;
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
			case SHIFTED_WMA:
				yield shiftedAverageProblem(values);
			case SMOOTH_SHIFTED_WMA:
				yield shiftedAverageProblem(values);
			case TREND_SPINE:
				yield period < 3 ? TradeTexts.Chart.PERIOD_AT_LEAST_THREE : null;
		};
		if (problem != null) {
			return problem;
		}
		if (!hasParameter(values, DEVIATIONS)) {
			return null;
		}
		Value deviationsValue = values.getValue(DEVIATIONS);
		double deviations = deviationsValue.getDouble();
		if (!(deviations > 0)) {
			return TradeTexts.Chart.DEVIATIONS_POSITIVE;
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
		int smoothing = smoothingOf(values);
		boolean band = false;
		double deviations = DEFAULT_DEVIATIONS;
		if (hasParameter(values, BAND)) {
			Value bandValue = values.getValue(BAND);
			band = bandValue.getBoolean();
			Value deviationsValue = values.getValue(DEVIATIONS);
			deviations = deviationsValue.getDouble();
		}
		Indicator indicator = switch (this) {
			case SMA:
				yield new SimpleMovingAverage(period, smoothing, band, deviations);
			case EMA:
				yield new ExponentialMovingAverage(period, smoothing, band, deviations);
			case WMA:
				yield new WeightedMovingAverage(period, smoothing, band, deviations);
			case LSMA:
				yield new LeastSquaresMovingAverage(period, smoothing, band, deviations);
			case SHIFTED_WMA:
				yield createShiftedAverage(values);
			case SMOOTH_SHIFTED_WMA:
				yield createShiftedAverage(values);
			case TREND_SPINE:
				yield new TrendSpine(period, band, deviations);
		};
		return indicator;
	}

	/**
	 * @param values The values of the parameters of a shifted average.
	 * @return A new shifted average, its differences taken from the closes, the
	 *         fast average of one bar, if it has no fast average.
	 */
	private static Indicator createShiftedAverage(Record values) {
		Value periodValue = values.getValue(PERIOD);
		int period = periodValue.getInteger();
		int smoothing = smoothingOf(values);
		Value shiftPeriodValue = values.getValue(SHIFT_PERIOD);
		int shiftPeriod = shiftPeriodValue.getInteger();
		Value factorValue = values.getValue(FACTOR);
		double factor = factorValue.getDouble();
		int fastPeriod = 1;
		int fastSmoothing = 1;
		if (hasParameter(values, FAST_PERIOD)) {
			Value fastPeriodValue = values.getValue(FAST_PERIOD);
			fastPeriod = fastPeriodValue.getInteger();
			Value fastSmoothingValue = values.getValue(FAST_SMOOTHING);
			fastSmoothing = fastSmoothingValue.getInteger();
		}
		Indicator indicator = new ShiftedWeightedMovingAverage(period, smoothing, fastPeriod, fastSmoothing,
				shiftPeriod, factor);
		return indicator;
	}

	/**
	 * @param values The values of the parameters of an indicator.
	 * @param name   The name of a parameter.
	 * @return Whether the indicator has the parameter.
	 */
	private static boolean hasParameter(Record values, String name) {
		ColumnList columns = values.columns();
		int index = columns.indexOf(name);
		return index >= 0;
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
