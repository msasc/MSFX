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

import msfx.lib.ui.chart.BarSource;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.BarsAround;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorData;

/**
 * The forecast of a model at a bar t, without JavaFX: what the model was
 * given, what it answered, and the final curve to compare, each with the slots
 * of its bars.
 * <p>
 * The model is given the closes of the context and its curve as known at t,
 * computed on the bars up to t alone (see {@link Indicator#computeKnownAt}),
 * the same values as the dataset it was trained on: final up to t - tail,
 * provisional after. It answers the bars from t - tail + 1 to t + horizon, with
 * a range if it gives one. The final curve of those
 * bars is computed on all the bars there are, so at the end of the series it
 * is the curve as known now, provisional itself. A bar of the forecast after
 * the last bar of the series has the next slots after it, one by one, as the
 * positions of the time axis there.
 *
 * @author Miquel Sas
 */
public final class Forecast {

	/**
	 * The slot of the bar t.
	 */
	private final long slot;
	/**
	 * The slots of the bars of the context, from t - context + 1 to t.
	 */
	private final long[] contextSlots;
	/**
	 * The curve of the context as known at t.
	 */
	private final double[] known;
	/**
	 * The slots of the bars of the forecast, from t - tail + 1 to t + horizon.
	 */
	private final long[] slots;
	/**
	 * The forecast of the bars, as prices.
	 */
	private final double[] values;
	/**
	 * The low end of the range of the bars, NaN if the model gives none.
	 */
	private final double[] lows;
	/**
	 * The high end of the range of the bars, NaN if the model gives none.
	 */
	private final double[] highs;
	/**
	 * The final curve of the bars of the forecast, NaN after the last bar of
	 * the series.
	 */
	private final double[] finals;

	/**
	 * @param slot         The slot of the bar t.
	 * @param contextSlots The slots of the bars of the context.
	 * @param known        The curve of the context as known at t.
	 * @param slots        The slots of the bars of the forecast.
	 * @param answer       The forecast, with its range.
	 * @param finals       The final curve of the bars of the forecast.
	 */
	private Forecast(long slot, long[] contextSlots, double[] known, long[] slots, ForecastValues answer,
			double[] finals) {
		this.slot = slot;
		this.contextSlots = contextSlots;
		this.known = known;
		this.slots = slots;
		this.values = answer.values();
		this.lows = answer.lows();
		this.highs = answer.highs();
		this.finals = finals;
	}

	/**
	 * Forecasts at the last bar at or before a slot: reads the bars the context
	 * needs before it and the bars of the horizon after it, computes the curve
	 * as known at it, runs the model and computes the final curve.
	 *
	 * @param source          The source of the bars.
	 * @param model           The model.
	 * @param forecaster      The forecaster of the model.
	 * @param slot            The slot, of a bar or not, even after the last bar.
	 * @param seriesFirstSlot The slot of the first bar of the series.
	 * @param seriesLastSlot  The slot of the last bar of the series.
	 * @return The forecast, or null if there are too few bars before the bar for
	 *         the context of the model.
	 * @throws Exception If the bars can not be read or the model run.
	 */
	public static Forecast compute(BarSource source, ForecastModel model, Forecaster forecaster, long slot,
			long seriesFirstSlot, long seriesLastSlot) throws Exception {
		Indicator curve = model.curve();
		int context = model.context();
		int tail = model.tail();
		int horizon = model.horizon();
		// The first bar of the context needs its window back to have its final
		// value, as in the dataset; the final curve of the last bar forecast, its
		// window ahead.
		int back = context - 1 + curve.getBarsBack();
		int ahead = horizon + curve.getBarsAhead();
		long clicked = Math.min(slot, seriesLastSlot);
		Bars read = BarsAround.read(source, clicked, clicked, back, ahead, seriesFirstSlot, seriesLastSlot);
		BarSequence bars = new BarSequence(read);
		int t = bars.size() - 1;
		while (t >= 0 && bars.getSlot(t) > clicked) {
			t--;
		}
		if (t < back) {
			return null;
		}

		IndicatorData knownData = curve.computeKnownAt(bars, t, context);
		long[] contextSlots = new long[context];
		double[] known = new double[context];
		double[] closes = new double[context];
		for (int k = 0; k < context; k++) {
			int index = t - context + 1 + k;
			contextSlots[k] = bars.getSlot(index);
			known[k] = knownData.get(0, k);
			closes[k] = bars.getClose(index);
		}
		long tSlot = bars.getSlot(t);
		long period = source.getPeriod().toMillis();
		long time = Slots.timeOf(tSlot, period);
		ForecastInput input = new ForecastInput(known, closes, time);
		ForecastValues answer = forecaster.forecast(input);

		int lines = curve.getLineCount();
		IndicatorData finalData = new IndicatorData(lines, bars.size());
		curve.compute(bars, finalData);
		int count = tail + horizon;
		int last = bars.size() - 1;
		long[] slots = new long[count];
		double[] finals = new double[count];
		for (int k = 0; k < count; k++) {
			int index = t - tail + 1 + k;
			if (index <= last) {
				slots[k] = bars.getSlot(index);
				finals[k] = finalData.get(0, index);
			} else {
				// After the last bar of the series, the read reached it.
				slots[k] = bars.getSlot(last) + (index - last);
				finals[k] = Double.NaN;
			}
		}
		Forecast forecast = new Forecast(tSlot, contextSlots, known, slots, answer, finals);
		return forecast;
	}

	/**
	 * @return The slot of the bar t.
	 */
	public long getSlot() {
		return slot;
	}

	/**
	 * @return The slots of the bars of the context, from t - context + 1 to t.
	 */
	public long[] getContextSlots() {
		return contextSlots;
	}

	/**
	 * @return The curve of the context as known at t.
	 */
	public double[] getKnown() {
		return known;
	}

	/**
	 * @return The slots of the bars of the forecast, from t - tail + 1 to t +
	 *         horizon.
	 */
	public long[] getSlots() {
		return slots;
	}

	/**
	 * @return The forecast of the bars, as prices.
	 */
	public double[] getValues() {
		return values;
	}

	/**
	 * @return The low end of the range of the bars, NaN if the model gives none.
	 */
	public double[] getLows() {
		return lows;
	}

	/**
	 * @return The high end of the range of the bars, NaN if the model gives none.
	 */
	public double[] getHighs() {
		return highs;
	}

	/**
	 * @return The final curve of the bars of the forecast, NaN after the last bar
	 *         of the series.
	 */
	public double[] getFinals() {
		return finals;
	}
}
