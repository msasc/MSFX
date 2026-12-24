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

import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Value;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorKind;

/**
 * The curves of the training: an indicator of the chart by its kind, its period
 * and its smoothing, the line of its fit without the band. The averages that
 * look only back are chosen when a training is launched (see
 * {@link TrainingAverage}); the trend spine, when its dataset is generated (see
 * {@link DatasetContent}). The catalog of the models creates with it the curve
 * of a model, so the chart gives a model the curve it was trained on.
 *
 * @author Miquel Sas
 */
public final class TrainingCurves {
	private TrainingCurves() { }

	/**
	 * @return The averages whose forecast can be trained, a new array.
	 */
	public static IndicatorKind[] getAverages() {
		IndicatorKind[] kinds = { IndicatorKind.WMA, IndicatorKind.SMA, IndicatorKind.EMA, IndicatorKind.LSMA };
		return kinds;
	}

	/**
	 * @param kind The kind of indicator.
	 * @return Whether it is an average that looks only back, a weighted sum of
	 *         the closes, that can be smoothed.
	 */
	public static boolean isAverage(IndicatorKind kind) {
		boolean average = switch (kind) {
			case SMA:
				yield true;
			case EMA:
				yield true;
			case WMA:
				yield true;
			case LSMA:
				yield true;
			case TREND_SPINE:
				yield false;
		};
		return average;
	}

	/**
	 * Returns the values of the parameters of a curve: the period and the
	 * smoothing, if the kind has one, without the band, the rest as their
	 * defaults.
	 *
	 * @param kind      The kind of indicator.
	 * @param period    The period, the width of the curve.
	 * @param smoothing The smoothing, one for none, ignored by the trend spine.
	 * @return The values, a record of the columns of the parameters of the kind.
	 */
	public static Record getParameters(IndicatorKind kind, int period, int smoothing) {
		ColumnList columns = kind.getParameters();
		Value[] values = new Value[columns.size()];
		for (int i = 0; i < columns.size(); i++) {
			values[i] = columns.get(i).getDefaultValue();
		}
		int periodIndex = columns.indexOf(IndicatorKind.PERIOD);
		values[periodIndex] = new Value(period);
		boolean average = isAverage(kind);
		if (average) {
			int smoothingIndex = columns.indexOf(IndicatorKind.SMOOTHING);
			values[smoothingIndex] = new Value(smoothing);
		}
		int bandIndex = columns.indexOf(IndicatorKind.BAND);
		values[bandIndex] = new Value(false);
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * Creates the indicator of a curve, its parameters already validated (see
	 * {@link IndicatorKind#validate(Record)}).
	 *
	 * @param kind      The kind of indicator.
	 * @param period    The period, the width of the curve.
	 * @param smoothing The smoothing, one for none, ignored by the trend spine.
	 * @return A new indicator, without the band.
	 */
	public static Indicator create(IndicatorKind kind, int period, int smoothing) {
		Record values = getParameters(kind, period, smoothing);
		Indicator indicator = kind.create(values);
		return indicator;
	}

	/**
	 * Returns the code of a curve in the names of the datasets and the runs: that
	 * of its kind, the period and, after an S, the smoothing if there is one,
	 * like TS377 or WMA55S5.
	 *
	 * @param kind      The kind of indicator.
	 * @param period    The period, the width of the curve.
	 * @param smoothing The smoothing, one for none, ignored by the trend spine.
	 * @return The code.
	 */
	public static String getCode(IndicatorKind kind, int period, int smoothing) {
		String name = switch (kind) {
			case SMA:
				yield "SMA";
			case EMA:
				yield "EMA";
			case WMA:
				yield "WMA";
			case LSMA:
				yield "LSMA";
			case TREND_SPINE:
				yield "TS";
		};
		StringBuilder code = new StringBuilder();
		code.append(name);
		code.append(period);
		boolean smoothed = isAverage(kind) && smoothing > 1;
		if (smoothed) {
			code.append("S");
			code.append(smoothing);
		}
		return code.toString();
	}
}
