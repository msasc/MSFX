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

package test.claude.ui;

import static test.claude.Check.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.stream.LongStream;

import msfx.lib.app.Text;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Value;
import msfx.lib.trade.forecast.Forecast;
import msfx.lib.trade.forecast.ForecastInput;
import msfx.lib.trade.forecast.ForecastModel;
import msfx.lib.trade.forecast.ForecastValues;
import msfx.lib.trade.forecast.Forecaster;
import msfx.lib.trade.indicator.Indicator;
import msfx.lib.trade.indicator.IndicatorData;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.indicator.averages.AverageIndicator;
import msfx.lib.trade.indicator.averages.ExponentialMovingAverage;
import msfx.lib.trade.indicator.averages.LeastSquaresMovingAverage;
import msfx.lib.trade.indicator.averages.ShiftedWeightedMovingAverage;
import msfx.lib.trade.indicator.averages.SimpleMovingAverage;
import msfx.lib.trade.indicator.averages.TrendSpine;
import msfx.lib.trade.indicator.averages.WeightedMovingAverage;
import msfx.lib.trade.market.BarSequence;
import msfx.lib.trade.market.BarSource;
import msfx.lib.trade.market.Bars;
import msfx.lib.trade.market.BarsAround;
import msfx.lib.trade.market.CachedBarSource;
import msfx.lib.trade.market.Slots;
import msfx.lib.trade.ui.chart.PriceScale;
import msfx.lib.trade.ui.chart.RulerMeasure;
import msfx.lib.trade.ui.chart.SlotIndex;
import msfx.lib.trade.ui.chart.Ticks;
import msfx.lib.trade.ui.chart.TimeScale;
import msfx.lib.trade.ui.chart.TimeTicks;
import msfx.lib.trade.ui.chart.drawings.Drawing;
import msfx.lib.trade.ui.chart.drawings.DrawingHit;
import msfx.lib.trade.ui.chart.drawings.DrawingKind;
import msfx.lib.util.Dates;
import test.claude.Check;

/**
 * Tests the parts of the chart without JavaFX: {@link Slots}, {@link Bars},
 * {@link CachedBarSource}, {@link TimeScale} and {@link PriceScale}. The
 * drawing is tried in TRXApp.
 *
 * @author Miquel Sas
 */
public class TestChart {

	/**
	 * One hour, in milliseconds.
	 */
	private static final long HOUR = 60L * 60 * 1000;
	/**
	 * One week, in milliseconds.
	 */
	private static final long WEEK = 7L * 24 * HOUR;

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestChart");
		slots();
		slotIndex();
		bars();
		cache();
		timeScale();
		priceScale();
		ticks();
		timeTicks();
		indicators();
		ruler();
		drawings();
	}

	/**
	 * Checks the drawings: the points each kind keeps from the points where it
	 * was placed, and the description of each, the row of the objects of the
	 * chart.
	 */
	private static void drawings() {
		section("Drawings");
		long from = Slots.slotOf(millis("2026-12-14T09:00"), HOUR);
		long to = from + 5;
		StringBuilder kinds = new StringBuilder();
		for (DrawingKind kind : DrawingKind.values()) {
			Drawing drawing = Drawing.of(kind, from, 1.1, to, 1.2);
			kinds.append(kind.isDragged() ? "D" : "C");
			kinds.append(drawing.getToSlot() - drawing.getFromSlot());
			kinds.append(drawing.getToPrice() == 1.1 ? "=" : "+");
			kinds.append(" ");
		}
		equal("Clicked or dragged, bars and price of the second point by kind", kinds.toString().strip(),
				"C0= D0+ C0= C0= D5= D5+ D0+ D5= D5+");

		StringBuilder described = new StringBuilder();
		for (DrawingKind kind : DrawingKind.values()) {
			Drawing drawing = Drawing.of(kind, from, 1.1, to, 1.2);
			described.append(drawing.describe(HOUR, 5));
			described.append(" | ");
		}
		StringBuilder expected = new StringBuilder();
		expected.append("26/12/14 09:00 | ");
		expected.append("26/12/14 09:00 1.10000 - 1.20000 | ");
		expected.append("1.10000 | ");
		expected.append("1.10000 26/12/14 09:00 | ");
		expected.append("1.10000 26/12/14 09:00 - 26/12/14 14:00 | ");
		expected.append("26/12/14 09:00 1.10000 - 26/12/14 14:00 1.20000 | ");
		expected.append("26/12/14 09:00 1.10000 - 1.20000 | ");
		expected.append("1.10000 26/12/14 09:00 - 26/12/14 14:00 | ");
		expected.append("26/12/14 09:00 1.10000 - 26/12/14 14:00 1.20000 | ");
		equal("Descriptions of the points by kind", described.toString(), expected.toString());

		Drawing hidden = Drawing.of(DrawingKind.TREND_LINE, from, 1.1, to, 1.2);
		hidden.setShown(false);
		Drawing same = Drawing.of(DrawingKind.TREND_LINE, from, 1.1, to, 1.2);
		StringBuilder shown = new StringBuilder();
		shown.append(hidden.isShown());
		shown.append(" ");
		shown.append(same.isShown());
		equal("A drawing hidden, another with the same points shown", shown.toString(), "false true");
		drawingSelection();
		drawingProperties();
	}

	/**
	 * Checks the properties of the drawings: the bars and the prices each kind
	 * tells, and a drawing at new prices, as typed in its dialog.
	 */
	private static void drawingProperties() {
		StringBuilder counts = new StringBuilder();
		for (DrawingKind kind : DrawingKind.values()) {
			counts.append(kind.getBarCount());
			counts.append(kind.getPriceCount());
			counts.append(" ");
		}
		equal("Bars and prices of each kind in its properties", counts.toString().strip(),
				"10 12 01 11 21 22 12 21 22");

		Drawing level = Drawing.of(DrawingKind.HORIZONTAL_SEGMENT, 10, 1.4, 20, 1.4).withPrices(1.45, 9, true);
		Drawing trend = Drawing.of(DrawingKind.TREND_LINE, 10, 1.2, 50, 1.8).withPrices(1.25, 1.75, false);
		Drawing vertical = Drawing.of(DrawingKind.VERTICAL_LINE, 10, 1.4, 10, 1.4).withPrices(2, 3, true);
		StringBuilder changed = new StringBuilder();
		changed.append(pointsText(level));
		changed.append(" | ");
		changed.append(pointsText(trend));
		changed.append(" ");
		changed.append(trend.isShown());
		changed.append(" | ");
		changed.append(pointsText(vertical));
		equal("New prices: one for both points, two, none kept; bars kept", changed.toString(),
				"10 1.45 20 1.45 | 10 1.25 50 1.75 false | 10 1.4 10 1.4");
	}

	/**
	 * Checks the selection of the drawings: the part of a drawing under the
	 * mouse by its shape, the drawing found among several, and the points moved
	 * along what each kind leaves free. A pane of 1000 by 400 pixels, a slot of
	 * six pixels from slot 0 at the left of the plot band, and a linear price
	 * scale from 1 to 2.
	 */
	private static void drawingSelection() {
		TimeScale timeScale = new TimeScale();
		timeScale.setWidth(1000);
		PriceScale priceScale = new PriceScale();
		priceScale.setType(PriceScale.Type.LINEAR);
		priceScale.setHeight(400);
		priceScale.setRange(1, 2);

		Drawing trend = Drawing.of(DrawingKind.TREND_LINE, 10, 1.2, 50, 1.8);
		double fromX = timeScale.slotX(10);
		double fromY = priceScale.toY(1.2);
		double toX = timeScale.slotX(50);
		double toY = priceScale.toY(1.8);
		double middleX = (fromX + toX) / 2;
		double middleY = (fromY + toY) / 2;
		StringBuilder trendParts = new StringBuilder();
		trendParts.append(DrawingHit.hit(trend, timeScale, priceScale, middleX, middleY + 2));
		trendParts.append(" ");
		trendParts.append(DrawingHit.hit(trend, timeScale, priceScale, fromX + 3, fromY - 3));
		trendParts.append(" ");
		trendParts.append(DrawingHit.hit(trend, timeScale, priceScale, toX, toY));
		trendParts.append(" ");
		trendParts.append(DrawingHit.hit(trend, timeScale, priceScale, middleX, middleY + 10));
		equal("Trend line: near its line, at its first point, at its second, away", trendParts.toString(),
				"BODY FROM TO NONE");

		Drawing fromBar = Drawing.of(DrawingKind.HORIZONTAL_LINE_FROM_BAR, 60, 1.5, 60, 1.5);
		double barX = timeScale.slotX(60);
		double levelY = priceScale.toY(1.5);
		Drawing segment = Drawing.of(DrawingKind.VERTICAL_SEGMENT, 30, 1.3, 30, 1.7);
		double segmentX = timeScale.slotX(30);
		double segmentY = priceScale.toY(1.5);
		double beyondY = priceScale.toY(1.7) - 10;
		StringBuilder shapes = new StringBuilder();
		shapes.append(DrawingHit.hit(fromBar, timeScale, priceScale, barX - 20, levelY));
		shapes.append(" ");
		shapes.append(DrawingHit.hit(fromBar, timeScale, priceScale, barX + 300, levelY + 3));
		shapes.append(" ");
		shapes.append(DrawingHit.hit(fromBar, timeScale, priceScale, barX, levelY));
		shapes.append(" ");
		shapes.append(DrawingHit.hit(segment, timeScale, priceScale, segmentX + 3, segmentY));
		shapes.append(" ");
		shapes.append(DrawingHit.hit(segment, timeScale, priceScale, segmentX, beyondY));
		equal("Line from bar: before it, far right, at its point; vertical segment: on it, beyond its end",
				shapes.toString(), "NONE BODY BODY BODY NONE");

		Drawing rectangle = Drawing.of(DrawingKind.RECTANGLE, 20, 1.3, 40, 1.6);
		double leftX = timeScale.slotX(20);
		double rightX = timeScale.slotX(40);
		double bottomY = priceScale.toY(1.3);
		double topY = priceScale.toY(1.6);
		double centerX = (leftX + rightX) / 2;
		double centerY = (bottomY + topY) / 2;
		StringBuilder box = new StringBuilder();
		box.append(DrawingHit.hit(rectangle, timeScale, priceScale, rightX + 2, centerY));
		box.append(" ");
		box.append(DrawingHit.hit(rectangle, timeScale, priceScale, centerX, topY - 3));
		box.append(" ");
		box.append(DrawingHit.hit(rectangle, timeScale, priceScale, centerX, centerY));
		box.append(" ");
		box.append(DrawingHit.hit(rectangle, timeScale, priceScale, rightX, topY));
		box.append(" ");
		box.append(DrawingHit.hit(rectangle, timeScale, priceScale, rightX + 20, centerY));
		equal("Rectangle: its right side, its top, its inside, its second corner, outside", box.toString(),
				"BODY BODY NONE TO NONE");

		Drawing level = Drawing.of(DrawingKind.HORIZONTAL_LINE, 0, 1.5, 0, 1.5);
		Drawing hidden = Drawing.of(DrawingKind.HORIZONTAL_LINE, 0, 1.5, 0, 1.5);
		hidden.setShown(false);
		List<Drawing> drawings = List.of(fromBar, level, hidden);
		DrawingHit.Found last = DrawingHit.find(drawings, null, timeScale, priceScale, barX + 300, levelY);
		DrawingHit.Found handle = DrawingHit.find(List.of(level, trend), trend, timeScale, priceScale, fromX, fromY);
		DrawingHit.Found none = DrawingHit.find(drawings, null, timeScale, priceScale, barX, levelY + 50);
		StringBuilder found = new StringBuilder();
		found.append(last.drawing() == level);
		found.append(" ");
		found.append(handle.part());
		found.append(" ");
		found.append(none == null);
		equal("Found: the last shown drawn wins, the handle of the selected first, none away", found.toString(),
				"true FROM true");

		Drawing vertical = segment.movePoint(true, 40, 1.1);
		Drawing horizontal = Drawing.of(DrawingKind.HORIZONTAL_SEGMENT, 10, 1.4, 20, 1.4).movePoint(false, 70, 1.9);
		Drawing free = trend.movePoint(false, 70, 1.9);
		Drawing line = Drawing.of(DrawingKind.VERTICAL_LINE, 10, 1.4, 10, 1.4).movePoint(true, 15, 1.6);
		hidden.setShown(false);
		Drawing movedHidden = hidden.moveTo(5, 1.5, 5, 1.5);
		StringBuilder moved = new StringBuilder();
		moved.append(pointsText(vertical));
		moved.append(" | ");
		moved.append(pointsText(horizontal));
		moved.append(" | ");
		moved.append(pointsText(free));
		moved.append(" | ");
		moved.append(pointsText(line));
		moved.append(" | ");
		moved.append(movedHidden.isShown());
		equal("Points moved: vertical keeps its bar, horizontal its price, trend free, one point whole, hidden kept",
				moved.toString(), "30 1.1 30 1.7 | 10 1.4 70 1.4 | 10 1.2 70 1.9 | 15 1.6 15 1.6 | false");
	}

	/**
	 * @param drawing A drawing.
	 * @return Its slots and prices, the first point and then the second,
	 *         separated by spaces.
	 */
	private static String pointsText(Drawing drawing) {
		StringBuilder text = new StringBuilder();
		text.append(drawing.getFromSlot());
		text.append(" ");
		text.append(drawing.getFromPrice());
		text.append(" ");
		text.append(drawing.getToSlot());
		text.append(" ");
		text.append(drawing.getToPrice());
		return text.toString();
	}

	/**
	 * Checks the bars counted between two slots and the measure of the ruler:
	 * its values from one point to another across a weekend, both ways, and
	 * their texts by the period of the chart.
	 */
	private static void ruler() {
		section("Ruler");
		SlotIndex index = SlotIndex.barSlots(new long[] { 10, 11, 15, 20 });
		StringBuilder counted = new StringBuilder();
		counted.append(index.barsBetween(10, 20));
		counted.append(" ");
		counted.append(index.barsBetween(20, 10));
		counted.append(" ");
		counted.append(index.barsBetween(12, 20));
		counted.append(" ");
		counted.append(index.barsBetween(11, 11));
		counted.append(" ");
		counted.append(index.barsBetween(0, 30));
		equal("Bars between slots: forward, backward, from an empty slot, none, beyond the bars", counted.toString(),
				"3 -3 2 0 4");
		error("Bars of the index of all the slots", IllegalStateException.class,
				() -> SlotIndex.allSlots().barsBetween(0, 10));

		// Hourly bars from Friday 18:00 to 21:00 and from Monday 00:00 to 08:00;
		// from Friday 20:00 to Monday 08:00 there are ten bars: Friday 21:00 and
		// the nine of Monday.
		long friday = Slots.slotOf(millis("2026-12-11T18:00"), HOUR);
		long monday = Slots.slotOf(millis("2026-12-14T00:00"), HOUR);
		long[] barSlots = new long[13];
		for (int i = 0; i < 4; i++) {
			barSlots[i] = friday + i;
		}
		for (int i = 0; i < 9; i++) {
			barSlots[4 + i] = monday + i;
		}
		SlotIndex bars = SlotIndex.barSlots(barSlots);
		RulerMeasure.Units units = new RulerMeasure.Units("w", "d", "h", "m");
		RulerMeasure forward = RulerMeasure.of(friday + 2, monday + 8, HOUR, bars);
		equal("Across the weekend: bars and calendar time", measureText(forward, units), "10 bars 2d 12h");
		RulerMeasure backward = RulerMeasure.of(monday + 8, friday + 2, HOUR, bars);
		equal("The same points backwards, negative", measureText(backward, units), "-10 bars -2d 12h");
		RulerMeasure next = RulerMeasure.of(monday, monday + 1, HOUR, bars);
		equal("The next bar", measureText(next, units), "1 bar 1h");
		RulerMeasure noBars = RulerMeasure.of(monday, monday + 1, HOUR, null);
		equal("A series without bars counts none", noBars.barsText("bar", "bars"), "0 bars");

		equal("A row going up: start, end, change and percentage", rowText(1.1, 1.12024),
				"1.10000 1.12024 +0.02024 +1.84%");
		equal("A row going down", rowText(1.12024, 1.1), "1.12024 1.10000 -0.02024 -1.81%");
		equal("A row unchanged", rowText(1.1, 1.1), "1.10000 1.10000 0.00000 0.00%");
		equal("A row without the first value", rowText(Double.NaN, 1.1), "— 1.10000 — —");
		equal("A row from zero: no percentage", rowText(0, 1.1), "0.00000 1.10000 +1.10000 —");

		long minute = 60L * 1000;
		long day = 24 * HOUR;
		StringBuilder times = new StringBuilder();
		times.append(new RulerMeasure(2 * day + 135 * minute, 0).timeText(5 * minute, units));
		times.append(" ; ");
		times.append(new RulerMeasure(0, 0).timeText(5 * minute, units));
		times.append(" ; ");
		times.append(new RulerMeasure(0, 0).timeText(HOUR, units));
		times.append(" ; ");
		times.append(new RulerMeasure(3 * day, 0).timeText(HOUR, units));
		times.append(" ; ");
		times.append(new RulerMeasure(23 * day, 0).timeText(day, units));
		times.append(" ; ");
		times.append(new RulerMeasure(-21 * day, 0).timeText(WEEK, units));
		equal("Time by the period: minutes, nothing, nothing hourly, whole days, daily, weekly", times.toString(),
				"2d 2h 15m ; 0m ; 0h ; 3d ; 23d ; -3w");
	}

	/**
	 * @param measure A measure of the ruler.
	 * @param units   The names of the units of the time.
	 * @return Its bars and its time on an hourly chart, separated by a space.
	 */
	private static String measureText(RulerMeasure measure, RulerMeasure.Units units) {
		StringBuilder text = new StringBuilder();
		text.append(measure.barsText("bar", "bars"));
		text.append(" ");
		text.append(measure.timeText(HOUR, units));
		return text.toString();
	}

	/**
	 * @param from The value at the first point.
	 * @param to   The value at the second point.
	 * @return The texts of a row of values of the ruler, with five decimals:
	 *         the start, the end, the change and the percentage, separated by
	 *         spaces.
	 */
	private static String rowText(double from, double to) {
		StringBuilder text = new StringBuilder();
		text.append(RulerMeasure.valueText(from, 5));
		text.append(" ");
		text.append(RulerMeasure.valueText(to, 5));
		text.append(" ");
		text.append(RulerMeasure.changeText(from, to, 5));
		text.append(" ");
		text.append(RulerMeasure.percentText(from, to));
		return text.toString();
	}

	/**
	 * A source of hourly bars made in the test, from slot 0: a bar in the slots
	 * whose remainder by ten is less than a density, the rest empty, as week
	 * ends; each price of a bar is its slot.
	 */
	private static class TestSource implements BarSource {
		/**
		 * The slots with a bar in every ten.
		 */
		private final int density;

		/**
		 * @param density The slots with a bar in every ten.
		 */
		TestSource(int density) {
			this.density = density;
		}

		/**
		 * @return One hour.
		 */
		@Override
		public Duration getPeriod() {
			return Duration.ofHours(1);
		}

		/**
		 * @return No decimals: the prices are the slots.
		 */
		@Override
		public int getPriceDecimals() {
			return 0;
		}

		/**
		 * @return The start of slot 0.
		 */
		@Override
		public long getFirstTime() {
			return Slots.timeOf(0, HOUR);
		}

		/**
		 * @return The start of slot 999.
		 */
		@Override
		public long getLastTime() {
			return Slots.timeOf(999, HOUR);
		}

		/**
		 * @return The start times of the slots with a bar, from 0 to 999.
		 */
		@Override
		public long[] readTimes() {
			LongStream.Builder times = LongStream.builder();
			for (long slot = 0; slot <= 999; slot++) {
				if (slot % 10 < density) {
					times.add(Slots.timeOf(slot, HOUR));
				}
			}
			LongStream stream = times.build();
			long[] array = stream.toArray();
			return array;
		}

		/**
		 * Sets the bars of the range in the slots with a bar.
		 *
		 * @param bars The bars, empty, that give the range.
		 */
		@Override
		public void readBars(Bars bars) {
			long first = bars.getFirstSlot();
			for (int i = 0; i < bars.size(); i++) {
				long slot = first + i;
				if (slot >= 0 && slot % 10 < density) {
					bars.set(Slots.timeOf(slot, HOUR), slot, slot, slot, slot);
				}
			}
		}
	}

	/**
	 * A source over the test source with density 7 that counts its reads and
	 * keeps the range of the last read of bars.
	 */
	private static class CountingSource implements BarSource {
		/**
		 * The source read.
		 */
		private final TestSource source = new TestSource(7);
		/**
		 * The reads of bars.
		 */
		private int reads = 0;
		/**
		 * The reads of the first and the last time.
		 */
		private int timeReads = 0;
		/**
		 * The first slot of the last read of bars.
		 */
		private long lastFrom;
		/**
		 * The last slot of the last read of bars.
		 */
		private long lastTo;

		/**
		 * @return One hour.
		 */
		@Override
		public Duration getPeriod() {
			return source.getPeriod();
		}

		/**
		 * @return The decimals of the test source.
		 */
		@Override
		public int getPriceDecimals() {
			return source.getPriceDecimals();
		}

		/**
		 * @return The start of slot 0, counted.
		 */
		@Override
		public long getFirstTime() {
			timeReads++;
			return source.getFirstTime();
		}

		/**
		 * @return The start of slot 999, counted.
		 */
		@Override
		public long getLastTime() {
			timeReads++;
			return source.getLastTime();
		}

		/**
		 * @return The start times of the slots with a bar.
		 */
		@Override
		public long[] readTimes() {
			return source.readTimes();
		}

		/**
		 * Counts the read, keeps its range and sets the bars.
		 *
		 * @param bars The bars, empty, that give the range.
		 */
		@Override
		public void readBars(Bars bars) {
			reads++;
			lastFrom = bars.getFirstSlot();
			lastTo = lastFrom + bars.size() - 1;
			source.readBars(bars);
		}

		/**
		 * @return The number of reads of bars and the first and last slots of
		 *         the last one, separated by spaces.
		 */
		String lastRead() {
			StringBuilder b = new StringBuilder();
			b.append(reads);
			b.append(" ");
			b.append(lastFrom);
			b.append(" ");
			b.append(lastTo);
			return b.toString();
		}
	}

	/**
	 * Checks the cache of bars: blocks read once, consecutive missing blocks in
	 * one read, the times read once, and the limit of blocks.
	 */
	private static void cache() {
		section("Cache of bars");
		CountingSource counted = new CountingSource();
		CachedBarSource cache = new CachedBarSource(counted);
		try {
			Bars first = read(cache, 100, 109);
			equal("A range read first: its whole block, in one read", counted.lastRead(), "1 0 1023");
			equal("The bars of the source", String.valueOf(same(first, direct(100, 109))), "true");
			read(cache, 500, 600);
			equal("A range in a block kept: no read", String.valueOf(counted.reads), "1");
			read(cache, 1000, 3000);
			equal("The missing blocks after a kept one, in one read", counted.lastRead(), "2 1024 3071");
			read(cache, 5120, 5130);
			Bars across = read(cache, 2000, 6000);
			equal("Only the missing blocks between kept ones", counted.lastRead(), "4 3072 5119");
			equal("Across blocks, the bars of the source", String.valueOf(same(across, direct(2000, 6000))), "true");
			cache.getFirstTime();
			cache.getFirstTime();
			cache.getLastTime();
			cache.getLastTime();
			equal("The first and the last time read once", String.valueOf(counted.timeReads), "2");

			int block = CachedBarSource.BLOCK_SLOTS;
			CountingSource small = new CountingSource();
			CachedBarSource limited = new CachedBarSource(small, 2);
			read(limited, 0, 0);
			read(limited, block, block);
			read(limited, 2 * block, 2 * block);
			read(limited, 2 * block, 2 * block);
			equal("At the limit, a block used last is kept", String.valueOf(small.reads), "3");
			read(limited, 0, 0);
			equal("Beyond the limit, the least recently used is dropped", String.valueOf(small.reads), "4");
			CachedBarSource narrow = new CachedBarSource(new CountingSource(), 2);
			Bars wide = read(narrow, 0, 5 * block - 1);
			equal("A run of missing blocks longer than the limit, the bars of the source",
					String.valueOf(same(wide, direct(0, 5 * block - 1))), "true");
		} catch (Exception exc) {
			equal("Cache of bars", exc.getMessage(), "no exception");
		}
		error("A cache of no blocks", IllegalArgumentException.class, () -> new CachedBarSource(counted, 0));
	}

	/**
	 * @param source The source.
	 * @param from   The first slot.
	 * @param to     The last slot.
	 * @return The bars of the slots, read from the source.
	 * @throws Exception If the bars can not be read.
	 */
	private static Bars read(BarSource source, long from, long to) throws Exception {
		Bars bars = new Bars(HOUR, from, (int) (to - from + 1));
		source.readBars(bars);
		return bars;
	}

	/**
	 * @param from The first slot.
	 * @param to   The last slot.
	 * @return The bars of the slots, read from the test source with density 7.
	 */
	private static Bars direct(long from, long to) {
		Bars bars = new Bars(HOUR, from, (int) (to - from + 1));
		new TestSource(7).readBars(bars);
		return bars;
	}

	/**
	 * @param a Some bars.
	 * @param b Other bars.
	 * @return True if both have the same slots and the same prices, the empty
	 *         slots in the same places.
	 */
	private static boolean same(Bars a, Bars b) {
		if (a.getFirstSlot() != b.getFirstSlot() || a.size() != b.size()) {
			return false;
		}
		for (int i = 0; i < a.size(); i++) {
			boolean equal = Double.compare(a.getOpen(i), b.getOpen(i)) == 0
					&& Double.compare(a.getHigh(i), b.getHigh(i)) == 0
					&& Double.compare(a.getLow(i), b.getLow(i)) == 0
					&& Double.compare(a.getClose(i), b.getClose(i)) == 0;
			if (!equal) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Checks the sequence of bars, the moving average and the reading of the
	 * bars back.
	 */
	private static void indicators() {
		section("Indicators");
		TestSource weekly = new TestSource(7);
		Bars bars = new Bars(HOUR, 0, 20);
		weekly.readBars(bars);
		BarSequence sequence = new BarSequence(bars);
		equal("Sequence without the empty slots", String.valueOf(sequence.size()), "14");
		equal("The bar after a gap keeps its slot", String.valueOf(sequence.getSlot(7)), "10");
		StringBuilder found = new StringBuilder();
		found.append(sequence.indexOf(10));
		found.append(" ");
		found.append(sequence.indexOf(8));
		equal("Index of the bar of a slot, -1 for an empty slot", found.toString(), "7 -1");
		BarSequence part = sequence.range(6, 9);
		StringBuilder range = new StringBuilder();
		range.append(part.size());
		range.append(" ");
		range.append(part.getSlot(0));
		range.append(" ");
		range.append(part.getClose(2));
		equal("A part of the sequence: size, first slot, last close", range.toString(), "3 6 11.0");

		SimpleMovingAverage average = new SimpleMovingAverage(3, 1, false, 2.0);
		equal("Bars back of an average of 3", String.valueOf(average.getBarsBack()), "2");
		IndicatorData data = new IndicatorData(average.getLineCount(), sequence.size());
		average.compute(sequence, data);
		StringBuilder values = new StringBuilder();
		for (int i = 0; i < 8; i++) {
			if (i > 0) {
				values.append(" ");
			}
			values.append(data.get(0, i));
		}
		equal("Average of 3 bars, across the gap", values.toString(), "NaN NaN 1.0 2.0 3.0 4.0 5.0 7.0");
		error("An average of no bars", IllegalArgumentException.class, () -> new SimpleMovingAverage(0, 1, false, 2.0));
		error("A band of no deviations", IllegalArgumentException.class, () -> new SimpleMovingAverage(3, 1, true, 0));

		ColumnList parameters = IndicatorKind.SMA.getParameters();
		StringBuilder described = new StringBuilder();
		for (Column column : parameters) {
			if (!described.isEmpty()) {
				described.append(", ");
			}
			described.append(column.getLabel());
			described.append(" ");
			described.append(column.getType());
			described.append(" ");
			described.append(column.getDefaultValue());
		}
		equal("Parameters of the average, as metadata", described.toString(),
				"Period INTEGER 34, Smoothing INTEGER 1, Band BOOLEAN false, Deviations DOUBLE 2.0");
		Record zero = new Record(parameters,
				new Value[] { new Value(0), new Value(1), new Value(false), new Value(2.0) });
		Text problem = IndicatorKind.SMA.validate(zero);
		equal("A period of 0 is a problem", problem == null ? "none" : problem.english(),
				"The period must be at least 1");
		Record noDeviations = new Record(parameters,
				new Value[] { new Value(34), new Value(1), new Value(true), new Value(0.0) });
		problem = IndicatorKind.SMA.validate(noDeviations);
		equal("No deviations is a problem", problem == null ? "none" : problem.english(),
				"The deviations must be greater than 0");
		Record hundred = new Record(parameters,
				new Value[] { new Value(100), new Value(1), new Value(false), new Value(2.0) });
		equal("A period of 100 is valid", String.valueOf(IndicatorKind.SMA.validate(hundred)), "null");
		SimpleMovingAverage created = (SimpleMovingAverage) IndicatorKind.SMA.create(hundred);
		equal("Average created from the values", String.valueOf(created.getPeriod()), "100");
		String name = IndicatorKind.displayName(IndicatorKind.SMA.getName().english(), hundred);
		equal("Name of an installed average", name, "Simple moving average 100");
		band();

		String from;
		try {
			Bars read = BarsAround.read(weekly, 100, 109, 20, 0, 0, 999);
			from = String.valueOf(read.getFirstSlot());
		} catch (Exception exc) {
			from = exc.getMessage();
		}
		equal("Bars back found in the first window, twice the bars back", from, "60");
		try {
			TestSource sparse = new TestSource(2);
			Bars read = BarsAround.read(sparse, 100, 109, 10, 0, 0, 999);
			from = String.valueOf(read.getFirstSlot());
		} catch (Exception exc) {
			from = exc.getMessage();
		}
		equal("Sparse bars: the window doubles until it holds enough", from, "20");
		try {
			Bars read = BarsAround.read(weekly, 5, 20, 20, 0, 0, 999);
			from = String.valueOf(read.getFirstSlot());
		} catch (Exception exc) {
			from = exc.getMessage();
		}
		equal("Near the start, back to the first bar of the series", from, "0");
		String to;
		try {
			Bars read = BarsAround.read(weekly, 100, 109, 0, 20, 0, 999);
			to = String.valueOf(read.getFirstSlot() + read.size() - 1);
		} catch (Exception exc) {
			to = exc.getMessage();
		}
		equal("Bars ahead found in the first window, twice the bars ahead", to, "149");
		try {
			TestSource sparse = new TestSource(2);
			Bars read = BarsAround.read(sparse, 100, 109, 0, 10, 0, 999);
			to = String.valueOf(read.getFirstSlot() + read.size() - 1);
		} catch (Exception exc) {
			to = exc.getMessage();
		}
		equal("Sparse bars ahead: the window doubles until it holds enough", to, "189");
		try {
			Bars read = BarsAround.read(weekly, 980, 990, 0, 20, 0, 999);
			to = String.valueOf(read.getFirstSlot() + read.size() - 1);
		} catch (Exception exc) {
			to = exc.getMessage();
		}
		equal("Near the end, up to the last bar of the series", to, "999");
		trendSpine();
		movingAverages();
	}

	/**
	 * Checks the exponential, weighted and least-squares moving averages: each
	 * against its direct formula on a wavy series, the lag of each on a straight
	 * line, the window of the exponential one and the effect of where its
	 * reading starts, the values as known at a bar, the band and the kinds.
	 */
	private static void movingAverages() {
		section("Moving averages");
		int size = 400;
		Bars wavy = new Bars(HOUR, 0, size);
		Bars line = new Bars(HOUR, 0, size);
		for (int slot = 0; slot < size; slot++) {
			double close = 100 + 10 * Math.sin(slot / 15.0) + 3 * Math.cos(slot / 4.0);
			wavy.set(Slots.timeOf(slot, HOUR), close, close, close, close);
			line.set(Slots.timeOf(slot, HOUR), slot, slot, slot, slot);
		}
		BarSequence wavySequence = new BarSequence(wavy);
		BarSequence lineSequence = new BarSequence(line);
		int n = 7;

		// The weighted average: the period for the last close down to one for
		// the oldest, over the sum of the weights.
		WeightedMovingAverage wma = new WeightedMovingAverage(n, 1, false, 2.0);
		IndicatorData wmaData = compute(wma, wavySequence);
		double wmaError = 0;
		for (int i = n - 1; i < size; i++) {
			double weighted = 0;
			for (int k = 0; k < n; k++) {
				weighted += (n - k) * wavySequence.getClose(i - k);
			}
			double direct = weighted / (n * (n + 1) / 2.0);
			wmaError = Math.max(wmaError, Math.abs(wmaData.get(0, i) - direct));
		}
		equal("WMA: the running sums give the direct formula", String.valueOf(wmaError < 1e-9), "true");
		StringBuilder wmaStart = new StringBuilder();
		wmaStart.append(wmaData.get(0, n - 2));
		wmaStart.append(" ");
		wmaStart.append(Double.isNaN(wmaData.get(0, n - 1)) ? "NaN" : "value");
		equal("WMA: no value before the first full window", wmaStart.toString(), "NaN value");
		IndicatorData wmaLine = compute(wma, lineSequence);
		equal("WMA: on a straight line, a lag of a third of the period less one", rounded(100 - wmaLine.get(0, 100)),
				"2.0");

		// The least-squares average: the regression line of the window, by
		// ordinary least squares, read at its last bar.
		LeastSquaresMovingAverage lsma = new LeastSquaresMovingAverage(n, 1, false, 2.0);
		IndicatorData lsmaData = compute(lsma, wavySequence);
		double lsmaError = 0;
		for (int i = n - 1; i < size; i++) {
			double meanX = 0;
			double meanY = 0;
			for (int k = 0; k < n; k++) {
				meanX += i - k;
				meanY += wavySequence.getClose(i - k);
			}
			meanX /= n;
			meanY /= n;
			double sxy = 0;
			double sxx = 0;
			for (int k = 0; k < n; k++) {
				double dx = (i - k) - meanX;
				sxy += dx * (wavySequence.getClose(i - k) - meanY);
				sxx += dx * dx;
			}
			double slope = sxy / sxx;
			double direct = meanY + slope * (i - meanX);
			lsmaError = Math.max(lsmaError, Math.abs(lsmaData.get(0, i) - direct));
		}
		equal("LSMA: three WMA less two SMA is the regression line at the last bar",
				String.valueOf(lsmaError < 1e-9), "true");
		IndicatorData lsmaLine = compute(lsma, lineSequence);
		equal("LSMA: on a straight line, no lag", rounded(100 - lsmaLine.get(0, 100)), "0.0");
		LeastSquaresMovingAverage lsmaOne = new LeastSquaresMovingAverage(1, 1, false, 2.0);
		IndicatorData lsmaOneData = compute(lsmaOne, wavySequence);
		equal("LSMA of one bar: the close", rounded(lsmaOneData.get(0, 50) - wavySequence.getClose(50)), "0.0");

		// The exponential average: the classic recursion from the first close,
		// its window where the weight of that close falls below a thousandth.
		ExponentialMovingAverage ema = new ExponentialMovingAverage(34, 1, false, 2.0);
		equal("EMA 34: bars back where the start weighs less than a thousandth", String.valueOf(ema.getBarsBack()),
				"118");
		double alpha = 2.0 / 35;
		double left = Math.pow(1 - alpha, ema.getBarsBack());
		double before = Math.pow(1 - alpha, ema.getBarsBack() - 1);
		equal("EMA 34: below a thousandth at the window, not one bar before",
				String.valueOf(left < 0.001 && before >= 0.001), "true");
		IndicatorData emaData = compute(ema, wavySequence);
		double average = wavySequence.getClose(0);
		double emaError = 0;
		for (int i = 1; i < size; i++) {
			average = alpha * wavySequence.getClose(i) + (1 - alpha) * average;
			emaError = Math.max(emaError, Math.abs(emaData.get(0, i) - average));
		}
		equal("EMA: the recursion from the first close", String.valueOf(emaError < 1e-9), "true");
		equal("EMA: a value from the first bar", rounded(emaData.get(0, 0) - wavySequence.getClose(0)), "0.0");
		IndicatorData emaLine = compute(ema, lineSequence);
		equal("EMA: on a straight line, a lag of half the period less one", rounded(300 - emaLine.get(0, 300)),
				"16.5");
		equal("EMA of one bar: no window", String.valueOf(new ExponentialMovingAverage(1, 1, false, 2.0).getBarsBack()),
				"0");

		// Reading from another bar: the exponential average starts at another
		// close, and differs by less than a thousandth of the gap between that
		// close and the average; the others give the same values.
		int t = 350;
		int from = t - ema.getBarsBack();
		BarSequence part = wavySequence.range(from, size);
		IndicatorData partData = compute(ema, part);
		double gap = Math.abs(wavySequence.getClose(from) - emaData.get(0, from));
		double moved = Math.abs(partData.get(0, t - from) - emaData.get(0, t));
		equal("EMA read from its bars back: moved less than a thousandth of the gap",
				String.valueOf(moved < 0.001 * gap), "true");
		equal("WMA known at a bar: the same values", knownAtMatches(wma, wavySequence, t), "true");
		equal("LSMA known at a bar: the same values", knownAtMatches(lsma, wavySequence, t), "true");

		// The band: the weights of each average.
		ExponentialMovingAverage emaBand = new ExponentialMovingAverage(34, 1, true, 2.0);
		WeightedMovingAverage wmaBand = new WeightedMovingAverage(n, 1, true, 2.0);
		LeastSquaresMovingAverage lsmaBand = new LeastSquaresMovingAverage(n, 1, true, 2.0);
		StringBuilder bands = new StringBuilder();
		bands.append(bandOk(emaBand, wavySequence, 300));
		bands.append(" ");
		bands.append(bandOk(wmaBand, wavySequence, 300));
		bands.append(" ");
		bands.append(bandOk(lsmaBand, wavySequence, 300));
		equal("A band of positive width, symmetric, for each average", bands.toString(), "true true true");
		IndicatorData lsmaBandLine = compute(lsmaBand, lineSequence);
		equal("LSMA on a straight line: a band of no width",
				rounded(lsmaBandLine.get(1, 100) - lsmaBandLine.get(2, 100)), "0.0");

		// The kinds.
		IndicatorKind[] kinds = { IndicatorKind.EMA, IndicatorKind.WMA, IndicatorKind.LSMA };
		StringBuilder created = new StringBuilder();
		StringBuilder names = new StringBuilder();
		StringBuilder problems = new StringBuilder();
		for (IndicatorKind kind : kinds) {
			ColumnList parameters = kind.getParameters();
			Record values = new Record(parameters,
					new Value[] { new Value(55), new Value(1), new Value(false), new Value(2.0) });
			AverageIndicator indicator = (AverageIndicator) kind.create(values);
			created.append(indicator.getClass().getSimpleName());
			created.append(" ");
			String name = IndicatorKind.displayName(kind.getName().english(), values);
			names.append(name);
			names.append(" | ");
			Record zero = new Record(parameters,
					new Value[] { new Value(0), new Value(1), new Value(false), new Value(2.0) });
			Text problem = kind.validate(zero);
			problems.append(problem == null ? "none" : problem.english());
			problems.append(" | ");
		}
		equal("The classes created by the kinds", created.toString().strip(),
				"ExponentialMovingAverage WeightedMovingAverage LeastSquaresMovingAverage");
		equal("The names of the kinds", names.toString(),
				"Exponential moving average 55 | Weighted moving average 55 | Least-squares moving average 55 | ");
		equal("A period of 0 is a problem for each", problems.toString(),
				"The period must be at least 1 | The period must be at least 1 | The period must be at least 1 | ");
		smoothing(wavySequence, lineSequence);
		shifted(wavySequence, lineSequence);
		smoothShifted(wavySequence, lineSequence);
		weights(wavySequence);
		forecast();
	}

	/**
	 * Checks the shifted average: its first line against the weighted average,
	 * the second against the direct formula, their first values, the lag removed
	 * by the factor, the values as known at a bar, its parameters and its name.
	 *
	 * @param wavy The wavy sequence of the closes.
	 * @param line The closes on a straight line, the slot.
	 */
	private static void shifted(BarSequence wavy, BarSequence line) {
		section("Shifted weighted moving average");
		int n = 7;
		int m = 4;
		int p = 5;
		double factor = 0.5;
		int size = wavy.size();
		WeightedMovingAverage plain = new WeightedMovingAverage(n, m, false, 2.0);
		ShiftedWeightedMovingAverage shifted = new ShiftedWeightedMovingAverage(n, m, p, factor);
		IndicatorData plainData = compute(plain, wavy);
		IndicatorData data = compute(shifted, wavy);
		int back = shifted.getBarsBack();
		equal("Bars back: those of the average and of the shift", String.valueOf(back), "13");
		double averageError = 0;
		double shiftedError = 0;
		for (int i = back; i < size; i++) {
			double sum = 0;
			for (int k = 0; k < p; k++) {
				sum += wavy.getClose(i - k) - plainData.get(0, i - k);
			}
			double direct = plainData.get(0, i) + factor * sum / p;
			averageError = Math.max(averageError, Math.abs(data.get(0, i) - plainData.get(0, i)));
			shiftedError = Math.max(shiftedError, Math.abs(data.get(1, i) - direct));
		}
		equal("The first line is the weighted average", String.valueOf(averageError == 0), "true");
		equal("The second, the average plus the factor of the mean difference", String.valueOf(shiftedError < 1e-9),
				"true");
		StringBuilder first = new StringBuilder();
		first.append(Double.isNaN(data.get(1, back - 1)) ? "NaN" : "value");
		first.append(" ");
		first.append(Double.isNaN(data.get(1, back)) ? "NaN" : "value");
		equal("No shifted value before a full shift period", first.toString(), "NaN value");
		IndicatorData half = compute(shifted, line);
		IndicatorData whole = compute(new ShiftedWeightedMovingAverage(n, m, p, 1), line);
		StringBuilder lags = new StringBuilder();
		lags.append(rounded(100 - half.get(0, 100)));
		lags.append(" ");
		lags.append(rounded(100 - half.get(1, 100)));
		lags.append(" ");
		lags.append(rounded(100 - whole.get(1, 100)));
		equal("On a straight line, the lag: the average, half of it removed, all of it", lags.toString(),
				"3.0 1.5 0.0");
		int t = 350;
		BarSequence window = wavy.range(t - back, t + 1);
		double known = compute(shifted, window).get(1, back);
		equal("Known at a bar with its bars back: the same value",
				String.valueOf(Math.abs(known - data.get(1, t)) < 1e-9), "true");

		error("A shift period of 0", IllegalArgumentException.class,
				() -> new ShiftedWeightedMovingAverage(n, m, 0, factor));
		error("A factor of 0", IllegalArgumentException.class, () -> new ShiftedWeightedMovingAverage(n, m, p, 0));
		IndicatorKind kind = IndicatorKind.SHIFTED_WMA;
		ColumnList parameters = kind.getParameters();
		StringBuilder defaults = new StringBuilder();
		for (int i = 0; i < parameters.size(); i++) {
			Column column = parameters.get(i);
			defaults.append(column.getLabel());
			defaults.append(" ");
			defaults.append(column.getDefaultValue());
			defaults.append(" | ");
		}
		equal("The parameters and their defaults", defaults.toString(),
				"Period 377 | Smoothing 1 | Shift period 89 | Factor 0.5 | ");
		Record noShift = new Record(parameters,
				new Value[] { new Value(377), new Value(1), new Value(0), new Value(0.5) });
		Record noFactor = new Record(parameters,
				new Value[] { new Value(377), new Value(1), new Value(89), new Value(0.0) });
		Record values = new Record(parameters,
				new Value[] { new Value(377), new Value(1), new Value(89), new Value(0.5) });
		Text shiftProblem = kind.validate(noShift);
		Text factorProblem = kind.validate(noFactor);
		StringBuilder problems = new StringBuilder();
		problems.append(shiftProblem == null ? "none" : shiftProblem.english());
		problems.append(" | ");
		problems.append(factorProblem == null ? "none" : factorProblem.english());
		problems.append(" | ");
		problems.append(kind.validate(values));
		equal("A shift period and a factor of 0 are problems, the defaults are valid", problems.toString(),
				"The shift period must be at least 1 | The factor must be greater than 0 | null");
		Indicator created = kind.create(values);
		equal("Bars back of the one created by the kind", String.valueOf(created.getBarsBack()), "464");
		String name = IndicatorKind.displayName(kind.getName().english(), values);
		equal("Its name", name, "Shifted weighted moving average 377, 89 × 0.5");
	}

	/**
	 * Checks the shifted average with the differences taken from a fast average:
	 * against the direct formula, the fast average itself with a shift period
	 * and a factor of one, the lag left, the values as known at a bar, its
	 * parameters and its name.
	 *
	 * @param wavy The wavy sequence of the closes.
	 * @param line The closes on a straight line, the slot.
	 */
	private static void smoothShifted(BarSequence wavy, BarSequence line) {
		section("Shifted weighted moving average from a fast one");
		int n = 19;
		int fastN = 7;
		int fastM = 4;
		int p = 5;
		double factor = 0.5;
		int size = wavy.size();
		ShiftedWeightedMovingAverage shifted = new ShiftedWeightedMovingAverage(n, 1, fastN, fastM, p, factor);
		WeightedMovingAverage slow = new WeightedMovingAverage(n, 1, false, 2.0);
		WeightedMovingAverage fast = new WeightedMovingAverage(fastN, fastM, false, 2.0);
		IndicatorData slowData = compute(slow, wavy);
		IndicatorData fastData = compute(fast, wavy);
		IndicatorData data = compute(shifted, wavy);
		IndicatorData itself = compute(new ShiftedWeightedMovingAverage(n, 1, fastN, fastM, 1, 1), wavy);
		int back = shifted.getBarsBack();
		double error = 0;
		double itselfError = 0;
		for (int i = back; i < size; i++) {
			double sum = 0;
			for (int k = 0; k < p; k++) {
				sum += fastData.get(0, i - k) - slowData.get(0, i - k);
			}
			double direct = slowData.get(0, i) + factor * sum / p;
			error = Math.max(error, Math.abs(data.get(1, i) - direct));
			itselfError = Math.max(itselfError, Math.abs(itself.get(1, i) - fastData.get(0, i)));
		}
		equal("The average plus the factor of the mean difference with the fast one", String.valueOf(error < 1e-9),
				"true");
		equal("A shift period and a factor of one: the fast average", String.valueOf(itselfError < 1e-9), "true");
		StringBuilder backs = new StringBuilder();
		backs.append(back);
		backs.append(" ");
		backs.append(new ShiftedWeightedMovingAverage(5, 1, fastN, fastM, p, factor).getBarsBack());
		equal("Bars back: those of the longer average and of the shift", backs.toString(), "22 13");
		StringBuilder first = new StringBuilder();
		first.append(Double.isNaN(data.get(1, back - 1)) ? "NaN" : "value");
		first.append(" ");
		first.append(Double.isNaN(data.get(1, back)) ? "NaN" : "value");
		equal("No shifted value before a full shift period", first.toString(), "NaN value");
		IndicatorData whole = compute(new ShiftedWeightedMovingAverage(n, 1, fastN, fastM, p, 1), line);
		equal("On a straight line, with a factor of one, the lag of the fast average", rounded(100 - whole.get(1, 100)),
				"3.0");
		int t = 350;
		BarSequence window = wavy.range(t - back, t + 1);
		double known = compute(shifted, window).get(1, back);
		equal("Known at a bar with its bars back: the same value",
				String.valueOf(Math.abs(known - data.get(1, t)) < 1e-9), "true");

		IndicatorKind kind = IndicatorKind.SMOOTH_SHIFTED_WMA;
		ColumnList parameters = kind.getParameters();
		StringBuilder defaults = new StringBuilder();
		for (int i = 0; i < parameters.size(); i++) {
			Column column = parameters.get(i);
			defaults.append(column.getLabel());
			defaults.append(" ");
			defaults.append(column.getDefaultValue());
			defaults.append(" | ");
		}
		equal("The parameters and their defaults", defaults.toString(),
				"Period 377 | Smoothing 1 | Fast period 89 | Fast smoothing 55 | Shift period 89 | Factor 1.0 | ");
		int[][] fasts = { { 0, 55 }, { 89, 0 }, { 89, 55 } };
		StringBuilder problems = new StringBuilder();
		for (int[] pair : fasts) {
			Record values = new Record(parameters, new Value[] { new Value(377), new Value(1), new Value(pair[0]),
					new Value(pair[1]), new Value(89), new Value(1.0) });
			Text problem = kind.validate(values);
			problems.append(problem == null ? "none" : problem.english());
			problems.append(" | ");
		}
		equal("A fast period and a fast smoothing of 0 are problems, the defaults are valid", problems.toString(),
				"The fast period must be at least 1 | The fast smoothing must be at least 1 | none | ");
		Record values = new Record(parameters, new Value[] { new Value(377), new Value(1), new Value(89), new Value(55),
				new Value(89), new Value(1.0) });
		Indicator created = kind.create(values);
		equal("Bars back of the one created by the kind", String.valueOf(created.getBarsBack()), "464");
		String name = IndicatorKind.displayName(kind.getName().english(), values);
		equal("Its name", name, "Smooth shifted weighted moving average 377, WMA89S55, 89 × 1.0");
	}

	/**
	 * Checks the weights of the closes in the averages, what a model forecasts
	 * them with: against their direct formula, their sum, and that the closes by
	 * them give the values known at a bar, with and without smoothing.
	 *
	 * @param wavy The wavy sequence of the closes.
	 */
	private static void weights(BarSequence wavy) {
		section("Weights of the averages");
		double[] sma = new SimpleMovingAverage(4, 1, false, 2.0).getWeights();
		equal("SMA of 4: a quarter each", weightsText(sma), "0.2500 0.2500 0.2500 0.2500");
		double[] wma = new WeightedMovingAverage(4, 1, false, 2.0).getWeights();
		equal("WMA of 4: four tenths for the bar itself, one for the oldest", weightsText(wma),
				"0.4000 0.3000 0.2000 0.1000");
		double[] lsma = new LeastSquaresMovingAverage(4, 1, false, 2.0).getWeights();
		equal("LSMA of 4: three WMA less two SMA, negative at the oldest", weightsText(lsma),
				"0.7000 0.4000 0.1000 -0.2000");
		double[] smoothed = new WeightedMovingAverage(2, 2, false, 2.0).getWeights();
		equal("WMA of 2 smoothed by 2: both windows combined", weightsText(smoothed), "0.4444 0.4444 0.1111");
		AverageIndicator[] averages = { new SimpleMovingAverage(34, 5, false, 2.0),
				new ExponentialMovingAverage(34, 1, false, 2.0), new ExponentialMovingAverage(34, 5, false, 2.0),
				new WeightedMovingAverage(34, 5, false, 2.0), new LeastSquaresMovingAverage(34, 5, false, 2.0) };
		int t = 350;
		for (AverageIndicator average : averages) {
			double[] weights = average.getWeights();
			double total = 0;
			double value = 0;
			for (int k = 0; k < weights.length; k++) {
				total += weights[k];
				value += weights[k] * wavy.getClose(t - k);
			}
			int back = average.getBarsBack();
			BarSequence window = wavy.range(t - back, t + 1);
			double known = compute(average, window).get(0, back);
			boolean ok = weights.length == average.getBarsBack() + 1 && Math.abs(total - 1) < 1e-12
					&& Math.abs(value - known) < 1e-9;
			StringBuilder name = new StringBuilder();
			name.append(average.getClass().getSimpleName());
			name.append(" smoothed by ");
			name.append(average.getSmoothing());
			name.append(": they add up to one and give the value known at a bar");
			equal(name.toString(), String.valueOf(ok), "true");
		}
	}

	/**
	 * @param weights The weights.
	 * @return The weights with four decimals.
	 */
	private static String weightsText(double[] weights) {
		StringBuilder text = new StringBuilder();
		for (double weight : weights) {
			if (!text.isEmpty()) {
				text.append(" ");
			}
			text.append(String.format(Locale.ROOT, "%.4f", weight));
		}
		return text.toString();
	}

	/**
	 * Checks what a model is given at a bar and what comes back of it: the
	 * closes and the time of the bar, the curve of the context, the range, and
	 * the bars after the last one of the series.
	 */
	private static void forecast() {
		section("Forecast at a bar");
		SimpleMovingAverage curve = new SimpleMovingAverage(3, 1, false, 2.0);
		ForecastModel.Measures measures = new ForecastModel.Measures(0, 0, 0, 0);
		ForecastModel model = new ForecastModel("test", curve, 5, 2, List.of(), measures);
		ForecastInput[] given = new ForecastInput[1];
		Forecaster ranged = input -> {
			given[0] = input;
			ForecastValues answer = new ForecastValues(new double[] { 1, 2 }, new double[] { 0, 1 },
					new double[] { 2, 3 });
			return answer;
		};
		Forecaster unranged = input -> ForecastValues.withoutRange(new double[] { 1, 2 });
		TestSource source = new TestSource(10);
		Forecast inside;
		Forecast atEnd;
		Forecast early;
		Forecast plain;
		try {
			inside = Forecast.compute(source, model, ranged, 500, 0, 999);
			atEnd = Forecast.compute(source, model, ranged, 5000, 0, 999);
			early = Forecast.compute(source, model, ranged, 3, 0, 999);
			plain = Forecast.compute(source, model, unranged, 500, 0, 999);
			Forecast.compute(source, model, ranged, 500, 0, 999);
		} catch (Exception exc) {
			equal("The forecast", String.valueOf(exc), "computed");
			return;
		}
		ForecastInput input = given[0];
		Bars expected = new Bars(HOUR, 496, 5);
		source.readBars(expected);
		boolean closes = input.closes().length == 5;
		for (int k = 0; k < 5; k++) {
			closes &= input.closes()[k] == expected.getClose(k);
		}
		equal("Given the closes of the context, the bar the last one", String.valueOf(closes), "true");
		double mean = (expected.getClose(2) + expected.getClose(3) + expected.getClose(4)) / 3;
		boolean same = Math.abs(inside.getKnown()[4] - mean) < 1e-9;
		equal("The curve of the context, up to the bar", String.valueOf(same), "true");
		equal("Given the time of the bar", String.valueOf(input.time()), String.valueOf(Slots.timeOf(500, HOUR)));
		StringBuilder range = new StringBuilder();
		range.append(inside.getValues()[1]);
		range.append(" ");
		range.append(inside.getLows()[1]);
		range.append(" ");
		range.append(inside.getHighs()[1]);
		range.append(" at ");
		range.append(inside.getSlots()[1]);
		equal("The line and its range, from the bar after", range.toString(), "2.0 1.0 3.0 at 502");
		equal("Without a range", String.valueOf(plain.getLows()[0]), "NaN");
		StringBuilder end = new StringBuilder();
		end.append(atEnd.getSlots()[0]);
		end.append(" ");
		end.append(atEnd.getFinals()[0]);
		equal("After the last bar, the next slots without a final curve", end.toString(), "1000 NaN");
		equal("Too few bars for the context", String.valueOf(early), "null");
	}

	/**
	 * Checks the smoothing of the moving averages, a weighted average of their
	 * values: against the direct formula, its first value, its lag, its bars
	 * back, the values as known at a bar, the band with the weights of the fit
	 * and the smoothing combined, its parameter and the name.
	 *
	 * @param wavy The wavy sequence of the closes.
	 * @param line The closes on a straight line, the slot.
	 */
	private static void smoothing(BarSequence wavy, BarSequence line) {
		section("Smoothing of the averages");
		int n = 7;
		int m = 4;
		int size = wavy.size();
		WeightedMovingAverage plain = new WeightedMovingAverage(n, 1, false, 2.0);
		WeightedMovingAverage smoothed = new WeightedMovingAverage(n, m, false, 2.0);
		IndicatorData plainData = compute(plain, wavy);
		IndicatorData smoothedData = compute(smoothed, wavy);
		double error = 0;
		for (int i = n + m - 2; i < size; i++) {
			double weighted = 0;
			for (int s = 0; s < m; s++) {
				weighted += (m - s) * plainData.get(0, i - s);
			}
			double direct = weighted / (m * (m + 1) / 2.0);
			error = Math.max(error, Math.abs(smoothedData.get(0, i) - direct));
		}
		equal("A WMA of the values of the WMA", String.valueOf(error < 1e-12), "true");
		StringBuilder first = new StringBuilder();
		first.append(Double.isNaN(smoothedData.get(0, n + m - 3)) ? "NaN" : "value");
		first.append(" ");
		first.append(Double.isNaN(smoothedData.get(0, n + m - 2)) ? "NaN" : "value");
		equal("The first value after the windows of both", first.toString(), "NaN value");
		StringBuilder back = new StringBuilder();
		back.append(smoothed.getBarsBack());
		back.append(" ");
		back.append(new WeightedMovingAverage(n, m, true, 2.0).getBarsBack());
		equal("Bars back: those of both windows, twice with the band", back.toString(), "9 18");

		IndicatorData wmaLine = compute(smoothed, line);
		IndicatorData lsmaLine = compute(new LeastSquaresMovingAverage(n, m, false, 2.0), line);
		IndicatorData emaLine = compute(new ExponentialMovingAverage(34, 13, false, 2.0), line);
		StringBuilder lags = new StringBuilder();
		lags.append(rounded(100 - wmaLine.get(0, 100)));
		lags.append(" ");
		lags.append(rounded(100 - lsmaLine.get(0, 100)));
		lags.append(" ");
		lags.append(rounded(300 - emaLine.get(0, 300)));
		equal("On a straight line, a third of the smoothing less one added to the lag: WMA, LSMA, EMA",
				lags.toString(), "3.0 1.0 20.5");
		equal("Known at a bar: the same values", knownAtMatches(smoothed, wavy, 350), "true");

		// The band: the residuals against the smoothed curve, weighted by how
		// much each close counts in it, the weights of the WMA combined with
		// those of the smoothing.
		WeightedMovingAverage banded = new WeightedMovingAverage(n, m, true, 2.0);
		IndicatorData bandData = compute(banded, wavy);
		int i = 300;
		int curveBack = n + m - 2;
		double sum = 0;
		double weightSum = 0;
		for (int offset = -curveBack; offset <= 0; offset++) {
			double weight = 0;
			for (int s = 0; s < m; s++) {
				int fitOffset = offset + s;
				if (fitOffset < -(n - 1) || fitOffset > 0) {
					continue;
				}
				weight += (m - s) * (n + fitOffset);
			}
			double residual = wavy.getClose(i + offset) - bandData.get(0, i + offset);
			sum += weight * residual * residual;
			weightSum += weight;
		}
		double expected = bandData.get(0, i) + 2 * Math.sqrt(sum / weightSum);
		equal("Band: the weights of the fit and the smoothing combined",
				String.valueOf(Math.abs(bandData.get(1, i) - expected) < 1e-12), "true");

		error("A smoothing of 0", IllegalArgumentException.class, () -> new WeightedMovingAverage(n, 0, false, 2.0));
		ColumnList parameters = IndicatorKind.WMA.getParameters();
		Record zero = new Record(parameters,
				new Value[] { new Value(377), new Value(0), new Value(false), new Value(2.0) });
		Text problem = IndicatorKind.WMA.validate(zero);
		equal("A smoothing of 0 is a problem", problem == null ? "none" : problem.english(),
				"The smoothing must be at least 1");
		Record values = new Record(parameters,
				new Value[] { new Value(377), new Value(13), new Value(false), new Value(2.0) });
		WeightedMovingAverage created = (WeightedMovingAverage) IndicatorKind.WMA.create(values);
		equal("Smoothing given by the kind", String.valueOf(created.getSmoothing()), "13");
		String name = IndicatorKind.displayName(IndicatorKind.WMA.getName().english(), values);
		equal("Name with the smoothing", name, "Weighted moving average 377, 13");
		Record none = new Record(parameters,
				new Value[] { new Value(377), new Value(1), new Value(false), new Value(2.0) });
		name = IndicatorKind.displayName(IndicatorKind.WMA.getName().english(), none);
		equal("Name without smoothing", name, "Weighted moving average 377");
	}

	/**
	 * @param indicator The indicator.
	 * @param sequence  The sequence of bars.
	 * @return The values of the indicator over the sequence.
	 */
	private static IndicatorData compute(Indicator indicator, BarSequence sequence) {
		IndicatorData data = new IndicatorData(indicator.getLineCount(), sequence.size());
		indicator.compute(sequence, data);
		return data;
	}

	/**
	 * @param indicator The indicator.
	 * @param sequence  The sequence of bars.
	 * @param t         The bar.
	 * @return Whether the values of the last 50 bars up to the bar, as known at
	 *         it, are those computed over the whole sequence, as a text.
	 */
	private static String knownAtMatches(AverageIndicator indicator, BarSequence sequence, int t) {
		IndicatorData all = compute(indicator, sequence);
		int from = t - 49 - indicator.getBarsBack();
		BarSequence upTo = sequence.range(from, t + 1);
		IndicatorData known = compute(indicator, upTo);
		double error = 0;
		for (int k = 0; k < 50; k++) {
			double difference = Math.abs(known.get(0, t - 49 + k - from) - all.get(0, t - 49 + k));
			error = Math.max(error, difference);
		}
		return String.valueOf(error < 1e-9);
	}

	/**
	 * @param indicator The indicator, with the band.
	 * @param sequence  The sequence of bars.
	 * @param i         The bar.
	 * @return Whether the band at the bar has a positive width and is symmetric
	 *         around the curve, as a text.
	 */
	private static String bandOk(AverageIndicator indicator, BarSequence sequence, int i) {
		IndicatorData data = compute(indicator, sequence);
		double up = data.get(1, i) - data.get(0, i);
		double down = data.get(0, i) - data.get(2, i);
		boolean ok = up > 0 && Math.abs(up - down) < 1e-12;
		return String.valueOf(ok);
	}

	/**
	 * Checks the band of the averages: the residuals of a known series against
	 * a moving average, the bars back and the provisional bars it adds, a band
	 * of no width on a straight line, and its symmetry.
	 */
	private static void band() {
		section("Band");
		// Closes 1, 3, 2, 4, 3, 5 and an average of 2: averages 2, 2.5, 3, 3.5
		// and 4 from the second bar, residuals 1, -0.5, 1, -0.5, 1. At the last
		// bar the mean of the last two squared residuals is 0.625.
		double[] closes = { 1, 3, 2, 4, 3, 5 };
		Bars bars = new Bars(HOUR, 0, closes.length);
		for (int slot = 0; slot < closes.length; slot++) {
			double close = closes[slot];
			bars.set(Slots.timeOf(slot, HOUR), close, close, close, close);
		}
		BarSequence sequence = new BarSequence(bars);
		SimpleMovingAverage average = new SimpleMovingAverage(2, 1, true, 2.0);
		equal("Three lines with the band", String.valueOf(average.getLineCount()), "3");
		StringBuilder lineNames = new StringBuilder();
		for (int line = 0; line < average.getLineCount(); line++) {
			if (!lineNames.isEmpty()) {
				lineNames.append(" ");
			}
			lineNames.append(average.getLineName(line).english());
		}
		equal("The names of the lines", lineNames.toString(), "Curve Upper Lower");
		IndicatorData data = new IndicatorData(average.getLineCount(), sequence.size());
		average.compute(sequence, data);
		double expected = 4 + 2 * Math.sqrt(0.625);
		equal("Upper line: the average plus two deviations of the residuals", rounded(data.get(1, 5)),
				rounded(expected));
		boolean symmetric = Math.abs((data.get(1, 5) - data.get(0, 5)) - (data.get(0, 5) - data.get(2, 5))) < 1e-12;
		equal("The band is symmetric around the curve", String.valueOf(symmetric), "true");
		equal("Twice the bars back with the band",
				String.valueOf(new SimpleMovingAverage(34, 1, true, 2.0).getBarsBack()), "66");

		TrendSpine spine = new TrendSpine(34, true, 2.0);
		StringBuilder spineWindow = new StringBuilder();
		spineWindow.append(spine.getBarsBack());
		spineWindow.append(" ");
		spineWindow.append(spine.getBarsAhead());
		spineWindow.append(" ");
		spineWindow.append(spine.getProvisionalBars(0));
		spineWindow.append(" ");
		spineWindow.append(spine.getProvisionalBars(1));
		equal("Spine with the band: bars back, ahead, provisional of the curve and of the band",
				spineWindow.toString(), "34 34 17 34");
		Bars line = new Bars(HOUR, 0, 100);
		for (int slot = 0; slot < 100; slot++) {
			line.set(Slots.timeOf(slot, HOUR), slot, slot + 3, slot, slot + 3);
		}
		BarSequence lineSequence = new BarSequence(line);
		IndicatorData lineData = new IndicatorData(spine.getLineCount(), lineSequence.size());
		spine.compute(lineSequence, lineData);
		double width = lineData.get(1, 50) - lineData.get(2, 50);
		equal("A straight line: a band of no width", rounded(width), "0.0");

		Record values = new Record(IndicatorKind.TREND_SPINE.getParameters(),
				new Value[] { new Value(34), new Value(true), new Value(2.5) });
		String name = IndicatorKind.displayName(IndicatorKind.TREND_SPINE.getName().english(), values);
		equal("Name with the band", name, "Trend spine 34 ± 2.5σ");
	}

	/**
	 * Checks the trend spine: its window, the fit of a straight line of the mean
	 * of the open, high, low and close, the cut window at the ends and its
	 * parameters.
	 */
	private static void trendSpine() {
		section("Trend spine");
		TrendSpine spine = new TrendSpine(40, false, 2.0);
		StringBuilder window = new StringBuilder();
		window.append(spine.getBarsBack());
		window.append(" ");
		window.append(spine.getBarsAhead());
		equal("Bars back and ahead of a period of 40", window.toString(), "20 20");
		TrendSpine odd = new TrendSpine(41, false, 2.0);
		equal("An odd period, the same half width", String.valueOf(odd.getBarsBack()), "20");
		error("A period of 2", IllegalArgumentException.class, () -> new TrendSpine(2, false, 2.0));

		// A straight line: the open and the low of each bar its slot, the high
		// and the close its slot plus three, so the mean of the four is the slot
		// plus one and a half.
		Bars line = new Bars(HOUR, 0, 100);
		for (int slot = 0; slot < 100; slot++) {
			line.set(Slots.timeOf(slot, HOUR), slot, slot + 3, slot, slot + 3);
		}
		BarSequence sequence = new BarSequence(line);
		IndicatorData data = new IndicatorData(1, sequence.size());
		spine.compute(sequence, data);
		equal("A straight line of the mean of the four prices is fitted by itself", rounded(data.get(0, 50)),
				"51.5");
		boolean inside = data.get(0, 0) > 1.5 && data.get(0, 99) < 100.5;
		equal("At the ends the cut window leans inside", String.valueOf(inside), "true");

		ColumnList parameters = IndicatorKind.TREND_SPINE.getParameters();
		Column period = parameters.get(IndicatorKind.PERIOD);
		StringBuilder described = new StringBuilder();
		described.append(parameters.size());
		described.append(" ");
		described.append(period.getDefaultValue().getInteger());
		equal("Parameters of the trend spine: period, band and deviations", described.toString(), "3 34");
		Record tooShort = new Record(parameters, new Value[] { new Value(2), new Value(false), new Value(2.0) });
		Text problem = IndicatorKind.TREND_SPINE.validate(tooShort);
		equal("A period of 2 is a problem", problem == null ? "none" : problem.english(),
				"The period must be at least 3");
		Record values = new Record(parameters, new Value[] { new Value(60), new Value(false), new Value(2.0) });
		TrendSpine created = (TrendSpine) IndicatorKind.TREND_SPINE.create(values);
		equal("Trend spine created from the values", String.valueOf(created.getPeriod()), "60");
		String name = IndicatorKind.displayName(IndicatorKind.TREND_SPINE.getName().english(), values);
		equal("Name of an installed trend spine", name, "Trend spine 60");
	}

	/**
	 * Checks the labels of the time axis.
	 */
	private static void timeTicks() {
		section("Time ticks");
		SlotIndex all = SlotIndex.allSlots();
		long minutes5 = 5 * 60 * 1000L;
		long day = 24 * HOUR;
		StringBuilder kinds = new StringBuilder();
		kinds.append(TimeTicks.kindOf(minutes5));
		kinds.append(" ");
		kinds.append(TimeTicks.kindOf(day));
		kinds.append(" ");
		kinds.append(TimeTicks.kindOf(WEEK));
		equal("Kinds by the period", kinds.toString(), "INTRADAY DAILY WEEKLY");

		long first = Slots.slotOf(millis("2026-12-11T09:50"), minutes5);
		long last = Slots.slotOf(millis("2026-12-11T12:10"), minutes5);
		List<TimeTicks.Tick> ticks = TimeTicks.ticks(first, last, minutes5, 6, 70, all);
		equal("Intraday, hourly labels, the day on the first one", ticks(ticks),
				"12/11 10:00 ; 11:00 ; 12:00");

		first = Slots.slotOf(millis("2026-09-30T10:00"), HOUR);
		last = Slots.slotOf(millis("2026-10-01T14:00"), HOUR);
		ticks = TimeTicks.ticks(first, last, HOUR, 6, 70, all);
		equal("Intraday, 12 hours, the year on the first day of a quarter", ticks(ticks),
				"09/30 12:00 ; 26/10/01 00:00 ; 12:00");

		first = Slots.slotOf(millis("2026-01-15T00:00"), day);
		last = Slots.slotOf(millis("2026-05-15T00:00"), day);
		ticks = TimeTicks.ticks(first, last, day, 3, 70, all);
		equal("Daily, monthly labels", ticks(ticks), "02/01 ; 03/01 ; 26/04/01 ; 05/01");

		first = Slots.slotOf(millis("2025-11-03T00:00"), WEEK);
		last = Slots.slotOf(millis("2026-07-27T00:00"), WEEK);
		ticks = TimeTicks.ticks(first, last, WEEK, 6, 70, all);
		equal("Weekly, quarterly labels of year and month", ticks(ticks), "26/01 ; 26/04 ; 26/07");
		long firstTickSlot = ticks.get(0).slot();
		equal("Weekly, at the first week starting in the month", time(Slots.timeOf(firstTickSlot, WEEK)),
				"2026-01-05T00:00");

		// Hourly bars from Friday 18:00 to 21:00 and from Monday 01:00 to 05:00,
		// the weekend removed: the boundaries of the weekend go to the first bar
		// of Monday, labelled with its time.
		long friday = Slots.slotOf(millis("2026-12-11T18:00"), HOUR);
		long monday = Slots.slotOf(millis("2026-12-14T01:00"), HOUR);
		long[] barSlots = { friday, friday + 1, friday + 2, friday + 3, monday, monday + 1, monday + 2, monday + 3,
				monday + 4 };
		SlotIndex gapless = SlotIndex.barSlots(barSlots);
		ticks = TimeTicks.ticks(friday, monday + 4, HOUR, 20, 70, gapless);
		equal("Without the weekend, the first label of Monday at its first bar", ticks(ticks),
				"12/11 20:00 ; 12/14 01:00 ; 04:00");

		long slot = Slots.slotOf(millis("2026-12-11T21:00"), HOUR);
		equal("Mouse label, intraday", String.join(" ", TimeTicks.cursorLines(slot, HOUR)), "26/12/11 21:00");
		long daySlot = Slots.slotOf(millis("2026-12-11T00:00"), day);
		equal("Mouse label, daily", String.join(" ", TimeTicks.cursorLines(daySlot, day)), "26/12/11");
		equal("Bar time, intraday", TimeTicks.barTime(slot, HOUR), "26/12/11 21:00");
		equal("Bar time, daily", TimeTicks.barTime(daySlot, day), "26/12/11");
		equal("Day name", TimeTicks.dayName(slot, HOUR, Locale.ENGLISH), "Fri");
		equal("Day names from Monday", String.join(" ", TimeTicks.dayNames(Locale.ENGLISH)),
				"Mon Tue Wed Thu Fri Sat Sun");
	}

	/**
	 * @param ticks Labels of the time axis.
	 * @return Their texts, the date and the time of each, separated by " ; ".
	 */
	private static String ticks(List<TimeTicks.Tick> ticks) {
		StringBuilder b = new StringBuilder();
		for (TimeTicks.Tick tick : ticks) {
			if (!b.isEmpty()) {
				b.append(" ; ");
			}
			StringBuilder one = new StringBuilder();
			one.append(tick.date());
			if (!tick.date().isEmpty() && !tick.time().isEmpty()) {
				one.append(" ");
			}
			one.append(tick.time());
			b.append(one);
		}
		return b.toString();
	}

	/**
	 * Checks the values of the labels of an axis.
	 */
	private static void ticks() {
		section("Ticks");
		equal("Step of 1 in ten parts", String.valueOf(Ticks.step(1, 10)), "0.1");
		equal("Raw step 2.3 rounded to 2.5", String.valueOf(Ticks.step(23, 10)), "2.5");
		equal("Raw step 1.4 rounded to 2", String.valueOf(Ticks.step(14, 10)), "2.0");
		equal("Raw step 0.00734 rounded to 0.01", String.valueOf(Ticks.step(0.0734, 10)), "0.01");
		equal("Decimals of 0.25", String.valueOf(Ticks.decimals(0.25)), "2");
		equal("Decimals of 0.01", String.valueOf(Ticks.decimals(0.01)), "2");
		equal("Decimals of 500", String.valueOf(Ticks.decimals(500)), "0");
		List<Double> values = Ticks.values(1.0832, 1.0875, 0.001);
		StringBuilder labels = new StringBuilder();
		for (double value : values) {
			if (!labels.isEmpty()) {
				labels.append(" ");
			}
			labels.append(Ticks.format(value, 3));
		}
		equal("Multiples of the step within the range", labels.toString(), "1.084 1.085 1.086 1.087");
		equal("Format without decimals", Ticks.format(25000, 0), "25000");
		equal("Format rounds the binary error", Ticks.format(0.1 + 0.2, 1), "0.3");
	}

	/**
	 * Checks the slots of the time axis.
	 */
	private static void slots() {
		section("Slots");
		equal("The origin is a Monday at midnight", time(Slots.ORIGIN), "1970-01-05T00:00");
		long barTime = millis("2026-12-11T21:00");
		long slot = Slots.slotOf(barTime, HOUR);
		equal("Hourly slot and back to its time", time(Slots.timeOf(slot, HOUR)), "2026-12-11T21:00");
		long inside = millis("2026-12-11T21:30");
		equal("A time inside a slot falls in it", String.valueOf(Slots.slotOf(inside, HOUR)), String.valueOf(slot));
		long thursday = millis("2026-12-10T12:00");
		long week = Slots.slotOf(thursday, WEEK);
		equal("Weekly slots start on Mondays", time(Slots.timeOf(week, WEEK)), "2026-12-07T00:00");
		equal("The epoch, before the origin", String.valueOf(Slots.slotOf(0, HOUR)), "-96");
		long beforeEpoch = millis("1969-12-31T23:30");
		equal("Half an hour before the epoch, floored", String.valueOf(Slots.slotOf(beforeEpoch, HOUR)), "-97");
	}

	/**
	 * Checks the positions of the time axis: all the slots, and only the slots
	 * with a bar, alone and in a time scale.
	 */
	private static void slotIndex() {
		section("Slot index");
		SlotIndex all = SlotIndex.allSlots();
		StringBuilder identity = new StringBuilder();
		identity.append(all.slotAt(7));
		identity.append(" ");
		identity.append(all.positionOf(-3));
		equal("All the slots: a position is its slot", identity.toString(), "7 -3");

		SlotIndex index = SlotIndex.barSlots(new long[] { 10, 11, 15, 20 });
		StringBuilder slots = new StringBuilder();
		for (long position = -2; position <= 5; position++) {
			if (!slots.isEmpty()) {
				slots.append(" ");
			}
			slots.append(index.slotAt(position));
		}
		equal("Slots of positions -2 to 5, one by one beyond the bars", slots.toString(), "8 9 10 11 15 20 21 22");
		StringBuilder positions = new StringBuilder();
		positions.append(index.positionOf(8));
		positions.append(" ");
		positions.append(index.positionOf(15));
		positions.append(" ");
		positions.append(index.positionOf(12));
		positions.append(" ");
		positions.append(index.positionOf(25));
		equal("Positions: before, a bar, an empty slot at the next bar, after", positions.toString(), "-2 2 2 8");
		error("No slots", IllegalArgumentException.class, () -> SlotIndex.barSlots(new long[0]));

		// The bars of the test source with density 7, 700 bars in slots 0 to
		// 999, in a pane of 600 pixels: a band from 12 to 588 of 96 positions of
		// 6 pixels.
		long[] times = new TestSource(7).readTimes();
		long[] barSlots = new long[times.length];
		for (int i = 0; i < times.length; i++) {
			barSlots[i] = Slots.slotOf(times[i], HOUR);
		}
		SlotIndex gapless = SlotIndex.barSlots(barSlots);
		TimeScale scale = new TimeScale();
		scale.setWidth(600);
		scale.setIndex(gapless);
		scale.setSeries(gapless.positionOf(0), gapless.positionOf(996));
		scale.showLast();
		StringBuilder visible = new StringBuilder();
		visible.append(scale.getFirstVisibleSlot());
		visible.append(" ");
		visible.append(scale.getLastVisibleSlot());
		equal("Without the empty slots, the visible slots", visible.toString(), "862 997");
		equal("The last bar at the right edge of the band", String.valueOf(scale.slotX(996)), "585.0");
		boolean together = scale.slotX(970) - scale.slotX(966) == 6;
		equal("The bars before and after a gap side by side", String.valueOf(together), "true");
		equal("An empty slot at the position of the next bar", String.valueOf(scale.slotX(968) == scale.slotX(970)),
				"true");
		scale.zoom(0.000001, 300);
		equal("Fully zoomed out, 700 positions fill the band", rounded(scale.getSlotWidth()), "0.822857");
	}

	/**
	 * Checks the bars of a range of slots.
	 */
	private static void bars() {
		section("Bars");
		long first = Slots.slotOf(millis("2026-12-11T10:00"), HOUR);
		Bars bars = new Bars(HOUR, first, 3);
		equal("Size", String.valueOf(bars.size()), "3");
		equal("From time, the start of the first slot", time(bars.getFromTime()), "2026-12-11T10:00");
		equal("To time, the start of the slot after the last", time(bars.getToTime()), "2026-12-11T13:00");
		equal("Created empty", String.valueOf(bars.isEmpty(0) && bars.isEmpty(1) && bars.isEmpty(2)), "true");
		bars.set(millis("2026-12-11T11:00"), 1.1, 1.3, 1.0, 1.2);
		equal("Bar set in its slot", String.valueOf(bars.isEmpty(1)), "false");
		StringBuilder values = new StringBuilder();
		values.append(bars.getOpen(1));
		values.append(" ");
		values.append(bars.getHigh(1));
		values.append(" ");
		values.append(bars.getLow(1));
		values.append(" ");
		values.append(bars.getClose(1));
		equal("Open, high, low and close", values.toString(), "1.1 1.3 1.0 1.2");
		equal("The other slots stay empty", String.valueOf(bars.isEmpty(0) && bars.isEmpty(2)), "true");
		long before = millis("2026-12-11T09:00");
		error("A time before the range", IllegalArgumentException.class, () -> bars.set(before, 1, 1, 1, 1));
		long after = millis("2026-12-11T13:00");
		error("A time after the range", IllegalArgumentException.class, () -> bars.set(after, 1, 1, 1, 1));
		error("A period not positive", IllegalArgumentException.class, () -> new Bars(0, 0, 1));
	}

	/**
	 * Checks the time scale.
	 */
	private static void timeScale() {
		section("Time scale");
		TimeScale unknown = new TimeScale();
		unknown.setWidth(600);
		unknown.zoom(0.000001, 0);
		equal("Zoom out, series not known: ten slots per pixel", String.valueOf(unknown.getSlotWidth()), "0.1");

		// A width of 600 keeps 12 pixels at each side, a plot band from 12 to 588
		// of 96 slots of 6 pixels; the series has slots 0 to 999.
		TimeScale scale = new TimeScale();
		scale.setWidth(600);
		scale.setSeries(0, 999);
		StringBuilder band = new StringBuilder();
		band.append(scale.getPlotLeft());
		band.append(" ");
		band.append(scale.getPlotRight());
		equal("Plot band", band.toString(), "12.0 588.0");
		scale.showLast();
		equal("Last bar at the right of the band: first visible slot", String.valueOf(scale.getFirstVisibleSlot()),
				"904");
		equal("Last visible slot", String.valueOf(scale.getLastVisibleSlot()), "1000");
		equal("End of the last bar at the right edge of the band", String.valueOf(scale.toX(1000)), "588.0");
		scale.pan(60);
		equal("A drag to the right shows earlier slots", String.valueOf(scale.getFirstVisibleSlot()), "894");
		equal("The left edge of the band is the first visible slot", String.valueOf(scale.toPosition(12)), "894.0");
		scale.pan(-360);
		equal("The pan goes past the last bar, 50 empty slots after it", String.valueOf(scale.toX(1000)), "288.0");
		equal("Past the last bar, the position stays at the end", rounded(scale.getPosition()), "1.0");
		equal("The visible slots go on after the last bar", String.valueOf(scale.getLastVisibleSlot()), "1050");
		scale.zoom(0.5, 300);
		equal("A zoom out keeps the empty space it had, around the mouse", String.valueOf(scale.toPosition(300)),
				String.valueOf(954 + 288 / 6.0));
		scale.zoom(2, 300);
		double spaceBefore = scale.getPlotRight() - scale.toX(1000);
		scale.setWidth(540);
		double spaceAfter = scale.getPlotRight() - scale.toX(1000);
		equal("A narrower pane keeps the space after the last bar", rounded(spaceAfter), rounded(spaceBefore));
		scale.setWidth(600);
		scale.setPosition(1);
		scale.setWidth(540);
		equal("With the last bar at the right edge, it stays there", rounded(scale.toX(1000)),
				rounded(scale.getPlotRight()));
		scale.setWidth(600);
		scale.pan(-600);
		equal("The pan stops with the last bar at the left edge of the band", String.valueOf(scale.toX(999)),
				"12.0");
		scale.setPosition(1);
		equal("Position 1 brings the last bar back to the right edge", String.valueOf(scale.toX(1000)), "588.0");
		scale.pan(100000);
		equal("The pan stops at the left edge of the band", String.valueOf(scale.toX(0)), "12.0");
		scale.pan(-100000);
		equal("Visible fraction, 96 slots of 1000", rounded(scale.getVisibleFraction()), "0.096");
		equal("Position at the end of the series", rounded(scale.getPosition()), "1.0");
		scale.setPosition(0);
		equal("Position 0, the first bar at the left edge of the band", String.valueOf(scale.toX(0)), "12.0");
		scale.setPosition(0.5);
		equal("Position 0.5, halfway", String.valueOf(scale.getFirstVisibleSlot()), "452");
		equal("Position read back", rounded(scale.getPosition()), "0.5");
		scale.setPosition(1);
		scale.zoom(2, 300);
		equal("Zoom in doubles the slot width", String.valueOf(scale.getSlotWidth()), "12.0");
		equal("The slot under the mouse stays", String.valueOf(scale.toPosition(300)), "952.0");
		scale.zoom(1000, 0);
		equal("Zoom in up to the largest slot width", String.valueOf(scale.getSlotWidth()), "60.0");
		scale.zoom(0.000001, 300);
		equal("Zoom out until the whole series fits", String.valueOf(scale.getSlotWidth()), "0.576");
		long left = Math.round(scale.toX(0));
		long right = Math.round(scale.toX(1000));
		StringBuilder fitted = new StringBuilder();
		fitted.append(left);
		fitted.append(" ");
		fitted.append(right);
		equal("Fully zoomed out, the series fills the band", fitted.toString(), "12 588");
		equal("Fully zoomed out, all of it visible", rounded(scale.getVisibleFraction()), "1.0");
		equal("Fully zoomed out, the position is the end", rounded(scale.getPosition()), "1.0");
		scale.setSeries(0, 4);
		equal("A short series never limits beyond the largest width", String.valueOf(scale.getMinSlotWidth()),
				"60.0");
	}

	/**
	 * Checks the price scale.
	 */
	private static void priceScale() {
		section("Price scale");
		PriceScale scale = new PriceScale();
		equal("Logarithmic by default", String.valueOf(scale.getType()), "LOGARITHMIC");

		// A height of 200 keeps 10 pixels at the top and at the bottom.
		scale.setType(PriceScale.Type.LINEAR);
		scale.setHeight(200);
		scale.setRange(100, 200);
		equal("Highest price at the top space", String.valueOf(scale.toY(200)), "10.0");
		equal("Lowest price at the bottom space", String.valueOf(scale.toY(100)), "190.0");
		equal("Middle", String.valueOf(scale.toY(150)), "100.0");
		equal("Price of the middle", String.valueOf(scale.toPrice(100)), "150.0");
		equal("Price of the top space", String.valueOf(scale.toPrice(10)), "200.0");
		scale.setRange(50, 50);
		boolean widened = scale.getMinimum() < 50 && scale.getMaximum() > 50;
		equal("A single price is widened around it", String.valueOf(widened), "true");

		// Logarithmic, from 10 to 1000: 100 is in the middle.
		PriceScale log = new PriceScale();
		log.setHeight(200);
		log.setRange(10, 1000);
		equal("Logarithmic: highest price at the top space", rounded(log.toY(1000)), "10.0");
		equal("Logarithmic: lowest price at the bottom space", rounded(log.toY(10)), "190.0");
		equal("Logarithmic: equal ratios, equal heights", rounded(log.toY(100)), "100.0");
		equal("Logarithmic: price of the middle", rounded(log.toPrice(100)), "100.0");
		error("Logarithmic: a price not positive", IllegalArgumentException.class, () -> log.setRange(0, 10));
	}

	/**
	 * @param value A value.
	 * @return The value rounded to six decimals, as text.
	 */
	private static String rounded(double value) {
		double rounded = Math.round(value * 1000000) / 1000000.0;
		return String.valueOf(rounded);
	}

	/**
	 * @param text A date-time in UTC, as 2026-12-11T21:00.
	 * @return Its milliseconds since the epoch.
	 */
	private static long millis(String text) {
		LocalDateTime time = LocalDateTime.parse(text);
		long millis = Dates.toEpochMilli(time);
		return millis;
	}

	/**
	 * @param millis Milliseconds since the epoch.
	 * @return The date-time in UTC, as 2026-12-11T21:00.
	 */
	private static String time(long millis) {
		LocalDateTime time = Dates.fromEpochMilli(millis);
		return time.toString();
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		summary();
	}
}
