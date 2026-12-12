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
package msfx.lib.ui.chart;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * The layer of the bars of a series: each bar a vertical line from the low to
 * the high, with the open as a tick on the left and the close on the right
 * when the slots are wide enough, in one color for the bars that close at or
 * above the open and another for those that close below. All the bars of a
 * color are one path, stroked once.
 * <p>
 * With slots narrower than a pixel, the slots of each pixel column are drawn
 * as a single line, from their lowest low to their highest high, so the cost
 * depends on the width of the pane and not on the number of bars.
 * <p>
 * The lines are drawn at the middle of the pixels, so that a line of one pixel
 * is sharp.
 *
 * @author Miquel Sas
 */
class BarLayer extends ChartLayer {

	/**
	 * The color of the bars that close at or above the open.
	 */
	private static final Color UP = Color.rgb(38, 166, 154);
	/**
	 * The color of the bars that close below the open.
	 */
	private static final Color DOWN = Color.rgb(239, 83, 80);
	/**
	 * The smallest slot width, in pixels, that shows the ticks of the open and
	 * the close.
	 */
	private static final double MIN_TICK_SLOT_WIDTH = 3;
	/**
	 * The length of a tick, as a fraction of the slot width.
	 */
	private static final double TICK_FRACTION = 0.4;

	/**
	 * The source of the bars.
	 */
	private final BarSource source;
	/**
	 * The period of the bars, in milliseconds.
	 */
	private final long period;
	/**
	 * The bars of the visible slots, or null before the first read.
	 */
	private Bars bars;

	/**
	 * @param source The source of the bars.
	 */
	BarLayer(BarSource source) {
		this.source = source;
		this.period = source.getPeriod().toMillis();
	}

	/**
	 * Reads the bars of the visible slots from the source.
	 *
	 * @param firstSlot The first visible slot.
	 * @param lastSlot  The last visible slot.
	 * @throws Exception If the bars can not be read.
	 */
	@Override
	void read(long firstSlot, long lastSlot) throws Exception {
		int size = (int) (lastSlot - firstSlot + 1);
		Bars read = new Bars(period, firstSlot, size);
		source.readBars(read);
		bars = read;
	}

	/**
	 * @return The lowest low of the bars read, or NaN if there are none.
	 */
	@Override
	double getMinimum() {
		double minimum = Double.NaN;
		if (bars == null) {
			return minimum;
		}
		for (int i = 0; i < bars.size(); i++) {
			double low = bars.getLow(i);
			if (Double.isNaN(minimum) || low < minimum) {
				minimum = low;
			}
		}
		return minimum;
	}

	/**
	 * @return The highest high of the bars read, or NaN if there are none.
	 */
	@Override
	double getMaximum() {
		double maximum = Double.NaN;
		if (bars == null) {
			return maximum;
		}
		for (int i = 0; i < bars.size(); i++) {
			double high = bars.getHigh(i);
			if (Double.isNaN(maximum) || high > maximum) {
				maximum = high;
			}
		}
		return maximum;
	}

	/**
	 * Draws the bars read, the up ones first and then the down ones, bar by bar
	 * or by pixel column depending on the slot width.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	@Override
	void draw(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale) {
		if (bars == null) {
			return;
		}
		gc.setLineWidth(1);
		double slotWidth = timeScale.getSlotWidth();
		if (slotWidth >= 1) {
			drawBars(gc, timeScale, priceScale, true);
			drawBars(gc, timeScale, priceScale, false);
		} else {
			drawColumns(gc, timeScale, priceScale, true);
			drawColumns(gc, timeScale, priceScale, false);
		}
	}

	/**
	 * Draws the bars of one direction, one per slot, as a single path.
	 *
	 * @param gc         The graphics context.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale.
	 * @param up         True for the bars that close at or above the open, false
	 *                   for the rest.
	 */
	private void drawBars(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, boolean up) {
		double slotWidth = timeScale.getSlotWidth();
		boolean ticks = slotWidth >= MIN_TICK_SLOT_WIDTH;
		double tick = Math.floor(slotWidth * TICK_FRACTION);
		long firstSlot = bars.getFirstSlot();
		gc.setStroke(up ? UP : DOWN);
		gc.beginPath();
		for (int i = 0; i < bars.size(); i++) {
			boolean empty = bars.isEmpty(i);
			if (empty) {
				continue;
			}
			double open = bars.getOpen(i);
			double close = bars.getClose(i);
			boolean barUp = close >= open;
			if (barUp != up) {
				continue;
			}
			double high = bars.getHigh(i);
			double low = bars.getLow(i);
			double center = timeScale.toX(firstSlot + i + 0.5);
			double x = crisp(center);
			addLine(gc, priceScale, x, high, low);
			if (ticks) {
				double yOpen = crisp(priceScale.toY(open));
				double yClose = crisp(priceScale.toY(close));
				gc.moveTo(x - tick, yOpen);
				gc.lineTo(x, yOpen);
				gc.moveTo(x, yClose);
				gc.lineTo(x + tick, yClose);
			}
		}
		gc.stroke();
	}

	/**
	 * Draws the pixel columns of one direction, with slots narrower than a
	 * pixel, as a single path: the slots whose centers fall in a column make one
	 * line from their lowest low to their highest high, up if the close of the
	 * last one is at or above the open of the first one.
	 *
	 * @param gc         The graphics context.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale.
	 * @param up         True for the columns that go up, false for the rest.
	 */
	private void drawColumns(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale, boolean up) {
		long firstSlot = bars.getFirstSlot();
		gc.setStroke(up ? UP : DOWN);
		gc.beginPath();
		boolean started = false;
		double column = 0;
		double open = 0;
		double high = 0;
		double low = 0;
		double close = 0;
		for (int i = 0; i < bars.size(); i++) {
			boolean empty = bars.isEmpty(i);
			if (empty) {
				continue;
			}
			double slotOpen = bars.getOpen(i);
			double slotHigh = bars.getHigh(i);
			double slotLow = bars.getLow(i);
			double slotClose = bars.getClose(i);
			double center = timeScale.toX(firstSlot + i + 0.5);
			double slotColumn = Math.floor(center);
			if (started && slotColumn == column) {
				high = Math.max(high, slotHigh);
				low = Math.min(low, slotLow);
				close = slotClose;
				continue;
			}
			if (started && (close >= open) == up) {
				addLine(gc, priceScale, column + 0.5, high, low);
			}
			started = true;
			column = slotColumn;
			open = slotOpen;
			high = slotHigh;
			low = slotLow;
			close = slotClose;
		}
		if (started && (close >= open) == up) {
			addLine(gc, priceScale, column + 0.5, high, low);
		}
		gc.stroke();
	}

	/**
	 * Adds to the path the vertical line of a bar or a column, from the high to
	 * the low, at least one pixel long.
	 *
	 * @param gc         The graphics context.
	 * @param priceScale The price scale.
	 * @param x          The x coordinate, at the middle of a pixel.
	 * @param high       The high price.
	 * @param low        The low price.
	 */
	private static void addLine(GraphicsContext gc, PriceScale priceScale, double x, double high, double low) {
		double yHigh = crisp(priceScale.toY(high));
		double yLow = crisp(priceScale.toY(low));
		if (yLow - yHigh < 1) {
			yLow = yHigh + 1;
		}
		gc.moveTo(x, yHigh);
		gc.lineTo(x, yLow);
	}

	/**
	 * Returns the middle of the pixel of a coordinate, where a line of one pixel
	 * is sharp.
	 *
	 * @param coordinate The coordinate.
	 * @return The middle of its pixel.
	 */
	private static double crisp(double coordinate) {
		double middle = Math.floor(coordinate) + 0.5;
		return middle;
	}
}
