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

import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.TextAlignment;
import msfx.lib.app.LibTexts;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.ui.chart.BarSource;
import msfx.lib.ui.chart.ChartLayer;
import msfx.lib.ui.chart.ChartStyle;
import msfx.lib.ui.chart.LineDrawer;
import msfx.lib.ui.chart.PriceScale;
import msfx.lib.ui.chart.SlotIndex;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.TimeScale;

/**
 * The layer of the forecast of a model at a bar t, chosen with a click, over
 * the bars of the chart (see {@link Forecast}):
 * <ul>
 * <li>the periods of the data the model was trained on, if wanted, shaded
 * across the height of the pane in the color of their role, with their names
 * at the top: at a glance, which bars the model learned;</li>
 * <li>the context, the bars the model is given, lightly shaded, and a line at
 * t;</li>
 * <li>the curve as known at t, dashed;</li>
 * <li>the curve of the bars forecast once their closes are known, to compare,
 * faint;</li>
 * <li>the range where the model expects the curve, if it gives one, shaded
 * between its faint ends;</li>
 * <li>the forecast, from t + 1 to t + horizon, into the space after the last
 * bar if t is near the end.</li>
 * </ul>
 * The forecast is computed when the bar changes, on the next read, and kept:
 * the bars of the history do not change. Its visible values take part in
 * fitting the price scale. Without a bar, only the periods are drawn.
 *
 * @author Miquel Sas
 */
public class ForecastLayer extends ChartLayer {

	/**
	 * No bar chosen.
	 */
	private static final long NO_BAR = Long.MIN_VALUE;
	/**
	 * The width of the line of the forecast, in pixels.
	 */
	private static final double FORECAST_WIDTH = 1.5;
	/**
	 * The dashes of the curve known at t, in pixels.
	 */
	private static final double[] DASHES = { 4, 4 };
	/**
	 * The space of the names of the periods from the top and the left of their
	 * band, in pixels.
	 */
	private static final double LABEL_MARGIN = 4;

	/**
	 * The source of the bars.
	 */
	private final BarSource source;
	/**
	 * The model.
	 */
	private final ForecastModel model;
	/**
	 * The forecaster of the model.
	 */
	private final Forecaster forecaster;
	/**
	 * Whether the periods of the training are shaded.
	 */
	private final boolean shadePeriods;
	/**
	 * The slot of the first bar of the series, read once, or null before the
	 * first read.
	 */
	private Long seriesFirstSlot;
	/**
	 * The slot of the last bar of the series, read once with the first one.
	 */
	private long seriesLastSlot;
	/**
	 * The slot clicked, or {@link #NO_BAR}.
	 */
	private long chosenSlot = NO_BAR;
	/**
	 * The slot of the forecast computed, or {@link #NO_BAR}.
	 */
	private long computedSlot = NO_BAR;
	/**
	 * The forecast at the bar chosen, or null.
	 */
	private Forecast forecast;
	/**
	 * Why the bar chosen can not be forecast, or null.
	 */
	private Text problem;
	/**
	 * The first visible slot of the last read.
	 */
	private long firstVisibleSlot;
	/**
	 * The last visible slot of the last read.
	 */
	private long lastVisibleSlot;

	/**
	 * Creates the layer of a model, without a bar yet.
	 *
	 * @param source       The source of the bars.
	 * @param model        The model.
	 * @param forecaster   The forecaster of the model.
	 * @param shadePeriods Whether the periods of the training are shaded.
	 */
	public ForecastLayer(BarSource source, ForecastModel model, Forecaster forecaster, boolean shadePeriods) {
		this.source = source;
		this.model = model;
		this.forecaster = forecaster;
		this.shadePeriods = shadePeriods;
	}

	/**
	 * @return The name of the forecast in the language of the session, with the
	 *         name of its model.
	 */
	public String getName() {
		Session session = Session.getMaster();
		String forecastText = session.getString(LibTexts.Chart.FORECAST);
		StringBuilder name = new StringBuilder();
		name.append(forecastText);
		name.append(" ");
		name.append(model.name());
		return name.toString();
	}

	/**
	 * Chooses the bar of the forecast, computed on the next read: the bar of the
	 * slot, or the last one before it.
	 *
	 * @param slot The slot clicked.
	 */
	public void setSlot(long slot) {
		chosenSlot = slot;
	}

	/**
	 * @return Why the bar chosen can not be forecast, or null.
	 */
	public Text getProblem() {
		return problem;
	}

	/**
	 * Reads the times of the ends of the series once, and computes the forecast
	 * if the bar chosen changed.
	 *
	 * @param firstSlot The first visible slot.
	 * @param lastSlot  The last visible slot.
	 * @throws Exception If the bars can not be read or the model run.
	 */
	@Override
	protected void read(long firstSlot, long lastSlot) throws Exception {
		firstVisibleSlot = firstSlot;
		lastVisibleSlot = lastSlot;
		if (seriesFirstSlot == null) {
			long period = source.getPeriod().toMillis();
			long firstTime = source.getFirstTime();
			long lastTime = source.getLastTime();
			if (firstTime < 0 || lastTime < 0) {
				return;
			}
			seriesFirstSlot = Slots.slotOf(firstTime, period);
			seriesLastSlot = Slots.slotOf(lastTime, period);
		}
		if (chosenSlot == NO_BAR || chosenSlot == computedSlot) {
			return;
		}
		computedSlot = chosenSlot;
		Forecast computed = Forecast.compute(source, model, forecaster, chosenSlot, seriesFirstSlot, seriesLastSlot);
		if (computed == null) {
			problem = LibTexts.Chart.FORECAST_TOO_EARLY;
			forecast = null;
			return;
		}
		problem = null;
		forecast = computed;
	}

	/**
	 * @return The lowest visible value of the forecast, its range and the final
	 *         curve, or NaN if there is none.
	 */
	@Override
	protected double getMinimum() {
		double minimum = Double.NaN;
		if (forecast == null) {
			return minimum;
		}
		long[] slots = forecast.getSlots();
		double[] values = forecast.getValues();
		double[] finals = forecast.getFinals();
		double[] lows = forecast.getLows();
		for (int k = 0; k < slots.length; k++) {
			boolean visible = slots[k] >= firstVisibleSlot && slots[k] <= lastVisibleSlot;
			if (!visible) {
				continue;
			}
			minimum = lower(minimum, values[k]);
			minimum = lower(minimum, finals[k]);
			minimum = lower(minimum, lows[k]);
		}
		return minimum;
	}

	/**
	 * @return The highest visible value of the forecast, its range and the final
	 *         curve, or NaN if there is none.
	 */
	@Override
	protected double getMaximum() {
		double maximum = Double.NaN;
		if (forecast == null) {
			return maximum;
		}
		long[] slots = forecast.getSlots();
		double[] values = forecast.getValues();
		double[] finals = forecast.getFinals();
		double[] highs = forecast.getHighs();
		for (int k = 0; k < slots.length; k++) {
			boolean visible = slots[k] >= firstVisibleSlot && slots[k] <= lastVisibleSlot;
			if (!visible) {
				continue;
			}
			maximum = higher(maximum, values[k]);
			maximum = higher(maximum, finals[k]);
			maximum = higher(maximum, highs[k]);
		}
		return maximum;
	}

	/**
	 * @param current The lowest value so far, or NaN.
	 * @param value   A value, or NaN.
	 * @return The lower of both, ignoring NaN.
	 */
	private static double lower(double current, double value) {
		if (Double.isNaN(value)) {
			return current;
		}
		if (Double.isNaN(current) || value < current) {
			return value;
		}
		return current;
	}

	/**
	 * @param current The highest value so far, or NaN.
	 * @param value   A value, or NaN.
	 * @return The higher of both, ignoring NaN.
	 */
	private static double higher(double current, double value) {
		if (Double.isNaN(value)) {
			return current;
		}
		if (Double.isNaN(current) || value > current) {
			return value;
		}
		return current;
	}

	/**
	 * Draws the periods, if shaded, and the forecast at the bar chosen.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	@Override
	protected void draw(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale) {
		if (shadePeriods && seriesFirstSlot != null) {
			drawPeriods(gc, timeScale);
		}
		if (forecast == null) {
			return;
		}
		double height = gc.getCanvas().getHeight();
		double half = timeScale.getSlotWidth() / 2;
		long[] contextSlots = forecast.getContextSlots();
		double contextLeft = timeScale.slotX(contextSlots[0]) - half;
		double tX = timeScale.slotX(forecast.getSlot());
		gc.setFill(ChartStyle.FORECAST_CONTEXT);
		gc.fillRect(contextLeft, 0, tX + half - contextLeft, height);
		gc.setStroke(ChartStyle.FORECAST.deriveColor(0, 1, 1, ChartStyle.FAINT_OPACITY));
		gc.setLineWidth(1);
		double lineX = Math.floor(tX) + 0.5;
		gc.strokeLine(lineX, 0, lineX, height);

		boolean columns = timeScale.getSlotWidth() < 1;
		drawRange(gc, timeScale, priceScale, columns);
		Color knownColor = ChartStyle.FORECAST.deriveColor(0, 1, 1, ChartStyle.BAND_OPACITY);
		gc.setLineDashes(DASHES);
		drawCurve(gc, timeScale, priceScale, contextSlots, forecast.getKnown(), columns, knownColor);
		gc.setLineDashes((double[]) null);
		Color finalColor = ChartStyle.FORECAST_FINAL.deriveColor(0, 1, 1, ChartStyle.BAND_OPACITY);
		drawCurve(gc, timeScale, priceScale, forecast.getSlots(), forecast.getFinals(), columns, finalColor);
		gc.setLineWidth(FORECAST_WIDTH);
		drawCurve(gc, timeScale, priceScale, forecast.getSlots(), forecast.getValues(), columns, ChartStyle.FORECAST);
		gc.setLineWidth(1);
	}

	/**
	 * Shades the range of the forecast between its ends, drawn faint, if the
	 * model gives one.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 * @param columns    True to reduce the points of each pixel column.
	 */
	private void drawRange(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, boolean columns) {
		long[] slots = forecast.getSlots();
		double[] lows = forecast.getLows();
		double[] highs = forecast.getHighs();
		boolean given = !Double.isNaN(lows[0]);
		if (!given) {
			return;
		}
		// The outline: the high end to the right, then the low end back.
		SlotIndex index = timeScale.getIndex();
		int count = slots.length;
		double[] xs = new double[count * 2];
		double[] ys = new double[count * 2];
		for (int k = 0; k < count; k++) {
			long position = index.positionOf(slots[k]);
			double x = timeScale.toX(position + 0.5);
			int back = count * 2 - 1 - k;
			xs[k] = x;
			ys[k] = priceScale.toY(highs[k]);
			xs[back] = x;
			ys[back] = priceScale.toY(lows[k]);
		}
		Color fill = ChartStyle.FORECAST.deriveColor(0, 1, 1, ChartStyle.RANGE_OPACITY);
		gc.setFill(fill);
		gc.fillPolygon(xs, ys, count * 2);
		Color ends = ChartStyle.FORECAST.deriveColor(0, 1, 1, ChartStyle.FAINT_OPACITY);
		drawCurve(gc, timeScale, priceScale, slots, highs, columns, ends);
		drawCurve(gc, timeScale, priceScale, slots, lows, columns, ends);
	}

	/**
	 * Shades each period of the training across the height of the pane, in the
	 * color of its role, with its name at the top left of its band, or of the
	 * plot band if it starts before.
	 *
	 * @param gc        The graphics context of the canvas.
	 * @param timeScale The time scale.
	 */
	private void drawPeriods(GraphicsContext gc, TimeScale timeScale) {
		Session session = Session.getMaster();
		long period = source.getPeriod().toMillis();
		double height = gc.getCanvas().getHeight();
		double half = timeScale.getSlotWidth() / 2;
		double plotLeft = timeScale.getPlotLeft();
		gc.setFont(ChartStyle.FONT);
		gc.setTextAlign(TextAlignment.LEFT);
		gc.setTextBaseline(VPos.TOP);
		for (ForecastModel.Period range : model.periods()) {
			long firstSlot = Slots.slotOf(range.firstTime(), period);
			long lastSlot = Slots.slotOf(range.lastTime(), period);
			double left = timeScale.slotX(firstSlot) - half;
			double right = timeScale.slotX(lastSlot) + half;
			Color color = range.period().getColor();
			Color fill = color.deriveColor(0, 1, 1, ChartStyle.PERIOD_OPACITY);
			gc.setFill(fill);
			gc.fillRect(left, 0, right - left, height);
			String name = session.getString(range.period().getName());
			double labelX = Math.max(left, plotLeft) + LABEL_MARGIN;
			if (labelX < right - LABEL_MARGIN) {
				gc.setFill(color);
				gc.fillText(name, labelX, LABEL_MARGIN);
			}
		}
	}

	/**
	 * Draws a curve through the centers of the positions of its bars, joining
	 * the values across empty slots by faint curves, broken where there is no
	 * value.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 * @param slots      The slots of the bars.
	 * @param values     The values, NaN where there is none.
	 * @param columns    True to reduce the points of each pixel column.
	 * @param color      The color.
	 */
	private static void drawCurve(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, long[] slots,
			double[] values, boolean columns, Color color) {
		SlotIndex index = timeScale.getIndex();
		LineDrawer drawer = new LineDrawer(gc, columns, color);
		long previous = Long.MIN_VALUE;
		for (int k = 0; k < slots.length; k++) {
			double value = values[k];
			if (Double.isNaN(value)) {
				drawer.gap();
				previous = Long.MIN_VALUE;
				continue;
			}
			long position = index.positionOf(slots[k]);
			double x = timeScale.toX(position + 0.5);
			double y = priceScale.toY(value);
			boolean afterEmpty = previous != Long.MIN_VALUE && position - previous > 1;
			if (afterEmpty) {
				drawer.addAfterEmpty(x, y);
			} else {
				drawer.add(x, y);
			}
			previous = position;
		}
		drawer.finish();
	}
}
