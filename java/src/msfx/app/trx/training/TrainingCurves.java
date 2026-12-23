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
 * The curves of the training: an indicator of the chart, of the kinds the
 * training uses for now, by its kind and its period, the line of its fit
 * without the band. The export computes the curve of a dataset with it, and the
 * catalog of the models the curve of a model, so the chart gives a model the
 * curve it was trained on.
 *
 * @author Miquel Sas
 */
public final class TrainingCurves {
	private TrainingCurves() { }

	/**
	 * @return The kinds of indicator whose curves the training uses for now, a
	 *         new array: the trend spine and the simple moving average; the
	 *         other averages are only on the chart.
	 */
	public static IndicatorKind[] getKinds() {
		IndicatorKind[] kinds = { IndicatorKind.TREND_SPINE, IndicatorKind.SMA };
		return kinds;
	}

	/**
	 * Returns the values of the parameters of a curve: the period, without the
	 * band, the rest as their defaults.
	 *
	 * @param kind   The kind of indicator.
	 * @param period The period, the width of the curve.
	 * @return The values, a record of the columns of the parameters of the kind.
	 */
	public static Record getParameters(IndicatorKind kind, int period) {
		ColumnList columns = kind.getParameters();
		Value[] values = new Value[columns.size()];
		for (int i = 0; i < columns.size(); i++) {
			values[i] = columns.get(i).getDefaultValue();
		}
		int periodIndex = columns.indexOf(IndicatorKind.PERIOD);
		values[periodIndex] = new Value(period);
		int bandIndex = columns.indexOf(IndicatorKind.BAND);
		values[bandIndex] = new Value(false);
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * Creates the indicator of a curve, its period already validated (see
	 * {@link IndicatorKind#validate(Record)}).
	 *
	 * @param kind   The kind of indicator.
	 * @param period The period, the width of the curve.
	 * @return A new indicator, without the band.
	 */
	public static Indicator create(IndicatorKind kind, int period) {
		Record values = getParameters(kind, period);
		Indicator indicator = kind.create(values);
		return indicator;
	}

	/**
	 * @param kind The kind of indicator, one of the training (see
	 *             {@link #getKinds()}).
	 * @return Its code in the names of the datasets, like TS in
	 *         TD-EURUSD-H01-TS377.
	 * @throws IllegalArgumentException If the kind is not a curve of the
	 *                                  training.
	 */
	public static String getCode(IndicatorKind kind) {
		String code = switch (kind) {
			case SMA:
				yield "SMA";
			case EMA:
				throw notOfTraining(kind);
			case WMA:
				throw notOfTraining(kind);
			case LSMA:
				throw notOfTraining(kind);
			case TREND_SPINE:
				yield "TS";
		};
		return code;
	}

	/**
	 * @param kind The kind of indicator, one of the training (see
	 *             {@link #getKinds()}).
	 * @return How its curve is computed, in English, for the manifest of a
	 *         dataset.
	 * @throws IllegalArgumentException If the kind is not a curve of the
	 *                                  training.
	 */
	public static String getDefinition(IndicatorKind kind) {
		String definition = switch (kind) {
			case SMA:
				yield "the mean of the closes of the period, every bar the same weight, none before the first window";
			case EMA:
				throw notOfTraining(kind);
			case WMA:
				throw notOfTraining(kind);
			case LSMA:
				throw notOfTraining(kind);
			case TREND_SPINE:
				yield "a centered Gaussian fit of the mean of the open, high, low and close, cut at the series ends";
		};
		return definition;
	}

	/**
	 * @param kind The kind of indicator.
	 * @return The exception of a kind that is not a curve of the training yet.
	 */
	private static IllegalArgumentException notOfTraining(IndicatorKind kind) {
		StringBuilder msg = new StringBuilder();
		msg.append("Not a curve of the training yet: ");
		msg.append(kind);
		IllegalArgumentException exc = new IllegalArgumentException(msg.toString());
		return exc;
	}
}
