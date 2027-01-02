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
package msfx.lib.trade.ui.chart.indicators;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.md.Record;
import msfx.lib.trade.indicator.Indicator;
import msfx.lib.trade.indicator.IndicatorData;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.market.BarSequence;
import msfx.lib.trade.market.BarSource;
import msfx.lib.trade.market.Bars;
import msfx.lib.trade.market.BarsAround;
import msfx.lib.trade.market.Slots;
import msfx.lib.trade.ui.chart.ChartLayer;
import msfx.lib.trade.ui.chart.ChartStyle;
import msfx.lib.trade.ui.chart.LineDrawer;
import msfx.lib.trade.ui.chart.PriceScale;
import msfx.lib.trade.ui.chart.SlotIndex;
import msfx.lib.trade.ui.chart.TimeScale;

/**
 * The layer of an indicator over the bars of a series, on top of the series
 * layer in the same pane. On each redraw it reads the visible bars and the bars
 * back and ahead the indicator needs, computes the indicator and draws each of
 * its lines through the values at the centers of their slots, joined across
 * the empty slots by faint curves and broken where there is no value. The values of the last
 * bars ahead, provisional at the end of the series, are drawn fainter. The
 * visible values take part in fitting the price scale.
 *
 * @author Miquel Sas
 */
public class IndicatorLayer extends ChartLayer {

	/**
	 * The source of the bars.
	 */
	private final BarSource source;
	/**
	 * The kind of the indicator.
	 */
	private final IndicatorKind kind;
	/**
	 * The values of the parameters of the indicator.
	 */
	private final Record values;
	/**
	 * The indicator.
	 */
	private final Indicator indicator;
	/**
	 * The color of the lines.
	 */
	private final Color color;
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
	 * The first visible slot of the last read.
	 */
	private long firstVisibleSlot;
	/**
	 * The last visible slot of the last read.
	 */
	private long lastVisibleSlot;
	/**
	 * The bars of the last read, or null before the first read.
	 */
	private BarSequence bars;
	/**
	 * The values of the last read, or null before the first read.
	 */
	private IndicatorData data;

	/**
	 * Creates the layer of an indicator of a kind, created from the values of
	 * its parameters.
	 *
	 * @param source The source of the bars.
	 * @param kind   The kind of the indicator.
	 * @param values The values of its parameters, already checked.
	 * @param color  The color of the lines.
	 */
	public IndicatorLayer(BarSource source, IndicatorKind kind, Record values, Color color) {
		this.source = source;
		this.kind = kind;
		this.values = values;
		this.indicator = kind.create(values);
		this.color = color;
	}

	/**
	 * @return The name of the indicator in the language of the session, the
	 *         name of its kind followed by the values of its parameters.
	 */
	public String getName() {
		Session session = Session.getMaster();
		Text kindName = kind.getName();
		String name = session.getString(kindName);
		String displayName = IndicatorKind.displayName(name, values);
		return displayName;
	}

	/**
	 * @return The color of the lines.
	 */
	public Color getColor() {
		return color;
	}

	/**
	 * @return The number of lines of the indicator.
	 */
	public int getLineCount() {
		int lines = indicator.getLineCount();
		return lines;
	}

	/**
	 * @param line The line.
	 * @return The name of the line.
	 */
	public Text getLineName(int line) {
		Text name = indicator.getLineName(line);
		return name;
	}

	/**
	 * Returns the value of a line at the bar of a slot, from the values computed
	 * at the last read, which cover the visible slots.
	 *
	 * @param line The line.
	 * @param slot The slot.
	 * @return The value, or NaN if the slot has no bar among those read or the
	 *         bar has no value.
	 */
	public double getValue(int line, long slot) {
		if (data == null) {
			return Double.NaN;
		}
		int index = bars.indexOf(slot);
		if (index < 0) {
			return Double.NaN;
		}
		double value = data.get(line, index);
		return value;
	}

	/**
	 * Tells whether the value of a line at the bar of a slot is provisional, by
	 * the same rule as the drawing: the last provisional bars of the line among
	 * those read, which are after the visible slots except at the end of the
	 * series.
	 *
	 * @param line The line.
	 * @param slot The slot.
	 * @return True if the value is provisional.
	 */
	public boolean isProvisional(int line, long slot) {
		if (data == null) {
			return false;
		}
		int index = bars.indexOf(slot);
		int provisional = indicator.getProvisionalBars(line);
		boolean last = index >= 0 && index >= data.size() - provisional;
		return last;
	}

	/**
	 * Reads the visible bars and the bars back and ahead, and computes the
	 * indicator. Without bars in the series, there is nothing to compute.
	 *
	 * @param firstSlot The first visible slot.
	 * @param lastSlot  The last visible slot.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	protected void read(long firstSlot, long lastSlot) throws Exception {
		if (seriesFirstSlot == null) {
			long period = source.getPeriod().toMillis();
			long firstTime = source.getFirstTime();
			long first = firstSlot;
			if (firstTime >= 0) {
				first = Slots.slotOf(firstTime, period);
			}
			long lastTime = source.getLastTime();
			long last = lastSlot;
			if (lastTime >= 0) {
				last = Slots.slotOf(lastTime, period);
			}
			seriesFirstSlot = first;
			seriesLastSlot = last;
		}
		int barsBack = indicator.getBarsBack();
		int barsAhead = indicator.getBarsAhead();
		Bars read = BarsAround.read(source, firstSlot, lastSlot, barsBack, barsAhead, seriesFirstSlot, seriesLastSlot);
		BarSequence sequence = new BarSequence(read);
		int lines = indicator.getLineCount();
		IndicatorData values = new IndicatorData(lines, sequence.size());
		indicator.compute(sequence, values);
		firstVisibleSlot = firstSlot;
		lastVisibleSlot = lastSlot;
		bars = sequence;
		data = values;
	}

	/**
	 * @return The lowest visible value of the lines, or NaN if there is none.
	 */
	@Override
	protected double getMinimum() {
		double minimum = Double.NaN;
		if (data == null) {
			return minimum;
		}
		for (int line = 0; line < data.getLineCount(); line++) {
			for (int i = 0; i < data.size(); i++) {
				long slot = bars.getSlot(i);
				double value = data.get(line, i);
				boolean visible = slot >= firstVisibleSlot && slot <= lastVisibleSlot && !Double.isNaN(value);
				if (visible && (Double.isNaN(minimum) || value < minimum)) {
					minimum = value;
				}
			}
		}
		return minimum;
	}

	/**
	 * @return The highest visible value of the lines, or NaN if there is none.
	 */
	@Override
	protected double getMaximum() {
		double maximum = Double.NaN;
		if (data == null) {
			return maximum;
		}
		for (int line = 0; line < data.getLineCount(); line++) {
			for (int i = 0; i < data.size(); i++) {
				long slot = bars.getSlot(i);
				double value = data.get(line, i);
				boolean visible = slot >= firstVisibleSlot && slot <= lastVisibleSlot && !Double.isNaN(value);
				if (visible && (Double.isNaN(maximum) || value > maximum)) {
					maximum = value;
				}
			}
		}
		return maximum;
	}

	/**
	 * Draws each line through its values, reduced by pixel column with slots
	 * narrower than a pixel: the firm values in the color of the indicator, the
	 * lines of a band in a fainter shade of it, and the provisional values of
	 * each line, its own last bars, fainter still, joined to the last firm one.
	 * The provisional bars matter only at the end of the series; before it they
	 * lie after the visible range, so drawing them fainter is not seen.
	 * Across empty slots the values are joined by faint curves.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	@Override
	protected void draw(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale) {
		if (data == null) {
			return;
		}
		double slotWidth = timeScale.getSlotWidth();
		boolean columns = slotWidth < 1;
		int size = data.size();
		gc.setLineWidth(1);
		for (int line = 0; line < data.getLineCount(); line++) {
			boolean band = indicator.isBand(line);
			Color lineColor = band ? color.deriveColor(0, 1, 1, ChartStyle.BAND_OPACITY) : color;
			Color faint = lineColor.deriveColor(0, 1, 1, ChartStyle.FAINT_OPACITY);
			int provisional = indicator.getProvisionalBars(line);
			int firm = Math.max(0, size - provisional);
			drawStretch(gc, timeScale, priceScale, line, 0, firm, columns, lineColor);
			if (firm < size) {
				int from = Math.max(0, firm - 1);
				drawStretch(gc, timeScale, priceScale, line, from, size, columns, faint);
			}
		}
	}

	/**
	 * Draws a stretch of a line, joining the values across empty slots by
	 * faint curves.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 * @param line       The line.
	 * @param from       The index of the first bar, included.
	 * @param to         The index of the last bar, not included.
	 * @param columns    True to reduce the points of each pixel column.
	 * @param stroke     The color of the stretch.
	 */
	private void drawStretch(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, int line, int from,
			int to, boolean columns, Color stroke) {
		SlotIndex index = timeScale.getIndex();
		LineDrawer drawer = new LineDrawer(gc, columns, stroke);
		long previous = Long.MIN_VALUE;
		for (int i = from; i < to; i++) {
			double value = data.get(line, i);
			if (Double.isNaN(value)) {
				drawer.gap();
				previous = Long.MIN_VALUE;
				continue;
			}
			long slot = bars.getSlot(i);
			long position = index.positionOf(slot);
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
