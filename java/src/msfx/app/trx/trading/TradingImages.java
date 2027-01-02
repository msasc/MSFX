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
package msfx.app.trx.trading;

import java.util.ArrayList;
import java.util.List;

import msfx.app.trx.TRXTexts;
import msfx.app.trx.trading.image.EntryObject;
import msfx.app.trx.trading.image.GridObject;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.LineObject;
import msfx.app.trx.trading.image.RangeUnit;
import msfx.app.trx.trading.image.RangesObject;
import msfx.app.trx.trading.image.StopLossObject;
import msfx.app.trx.trading.image.StopProfitObject;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;

/**
 * The images of the trading agent: the list of their objects, the only place
 * where one is added or removed.
 *
 * @author Miquel Sas
 */
public final class TradingImages {
	private TradingImages() { }

	/**
	 * Creates the painter of the images of a series without the position, those of
	 * the player.
	 *
	 * @param bars     The bars of the series.
	 * @param count    The bars of an image.
	 * @param interval The interval between the lines of the grid, as a fraction of
	 *                 the last close: 0.01 is 1 %.
	 * @return The painter.
	 */
	public static ImagePainter createMarketPainter(BarSequence bars, int count, double interval) {
		List<ImageObject> market = createMarket(bars);
		ImageObject grid = new GridObject(TRXTexts.Player.GRID, interval);
		List<ImageObject> objects = new ArrayList<>(market);
		objects.add(grid);
		ImagePainter painter = createPainter(bars, objects, count);
		return painter;
	}

	/**
	 * Creates the painter of the whole images of a series, with the sheets of the
	 * position: those of the agent, and of the person who trades in its place.
	 *
	 * @param bars     The bars of the series.
	 * @param count    The bars of an image.
	 * @param interval The interval between the lines of the grid, as a fraction of
	 *                 the last close: 0.01 is 1 %.
	 * @return The painter.
	 */
	public static ImagePainter createPainter(BarSequence bars, int count, double interval) {
		List<ImageObject> market = createMarket(bars);
		ImageObject entry = new EntryObject(TRXTexts.Player.ENTRY);
		ImageObject stopLoss = new StopLossObject(TRXTexts.Player.STOP_LOSS);
		ImageObject stopProfit = new StopProfitObject(TRXTexts.Player.STOP_PROFIT);
		ImageObject grid = new GridObject(TRXTexts.Player.GRID, interval);
		List<ImageObject> objects = new ArrayList<>(market);
		objects.addAll(List.of(entry, stopLoss, stopProfit, grid));
		ImagePainter painter = createPainter(bars, objects, count);
		return painter;
	}

	/**
	 * @param bars The bars of the series.
	 * @return The objects of the market: the prices and the averages.
	 */
	private static List<ImageObject> createMarket(BarSequence bars) {
		AverageIndicator fastAverage = TradingAverages.FAST.createIndicator();
		AverageIndicator slowAverage = TradingAverages.SLOW.createIndicator();
		ImageObject closes = new LineObject(TRXTexts.Player.CLOSES, bars);
		ImageObject ranges = new RangesObject(TRXTexts.Player.RANGES, bars);
		ImageObject fast = new LineObject(TRXTexts.Player.FAST, bars, fastAverage);
		ImageObject slow = new LineObject(TRXTexts.Player.SLOW, bars, slowAverage);
		List<ImageObject> objects = List.of(closes, ranges, fast, slow);
		return objects;
	}

	/**
	 * @param bars    The bars of the series.
	 * @param objects The objects of the images.
	 * @param count   The bars of an image.
	 * @return The painter.
	 */
	private static ImagePainter createPainter(BarSequence bars, List<ImageObject> objects, int count) {
		double[] units = RangeUnit.compute(bars);
		ImagePainter painter = new ImagePainter(bars, units, objects, count);
		return painter;
	}
}
