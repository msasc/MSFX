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
package test.claude.trading;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;

import msfx.app.trx.TRXTexts;
import msfx.app.trx.trading.ImageParameters;
import msfx.app.trx.trading.TradingImages;
import msfx.app.trx.trading.image.GridObject;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.ImagePosition;
import msfx.app.trx.trading.image.ImageScale;
import msfx.app.trx.trading.image.Level;
import msfx.app.trx.trading.image.LineObject;
import msfx.app.trx.trading.image.RangeUnit;
import msfx.app.trx.trading.image.RangesObject;
import msfx.app.trx.trading.image.Sheet;
import msfx.app.trx.training.TrainingAverage;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;
import msfx.lib.ui.chart.indicators.averages.TrendSpine;
import test.claude.Check;

/**
 * Tests the images that the trading agent sees and their unit, without JavaFX and
 * without the database.
 *
 * @author Miquel Sas
 */
public class TestTradingImages {

	/**
	 * The images of the tests: 100 bars, and the averages proposed.
	 */
	private static final ImageParameters PARAMETERS = new ImageParameters(100, BigDecimal.ONE,
			ImageParameters.PROPOSED.average1(), ImageParameters.PROPOSED.average2());

	/**
	 * The period of the bars, an hour.
	 */
	private static final long PERIOD = 3600000;

	/**
	 * Entry point, to run only these tests.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		Check.summary();
	}

	/**
	 * Runs the tests.
	 */
	public static void run() {
		Check.start("Trading images");
		testUnit();
		testFlat();
		testSize();
		testLevels();
		testMirror();
		testAverage();
		testWhole();
		testPosition();
	}

	/**
	 * The unit, with the same bars and numbers as the test of the Python module
	 * (test_the_unit_of_java), which uses it for the orders: both have to give the
	 * same.
	 */
	private static void testUnit() {
		Check.section("Unit");
		double[][] prices = new double[700][];
		for (int i = 0; i < prices.length; i++) {
			double close = 100 + (i * 37 % 101) / 10.0;
			double high = close + (i * 13 % 7) / 10.0 + 0.1;
			double low = close - (i * 29 % 11) / 10.0 - 0.1;
			prices[i] = new double[] { close, high, low, close };
		}
		BarSequence bars = createBars(prices);
		double[] units = RangeUnit.compute(bars);
		boolean unknown = Double.isNaN(units[478]);
		Check.report(unknown, "Unknown before 480 bars", String.valueOf(units[478]), "NaN");
		checkUnit(units, 479, 0.10628212725348292);
		checkUnit(units, 555, 0.10662035813664494);
		checkUnit(units, 699, 0.10802824262038753);
	}

	/**
	 * @param units    The units.
	 * @param index    The bar.
	 * @param expected Its unit.
	 */
	private static void checkUnit(double[] units, int index, double expected) {
		StringBuilder title = new StringBuilder();
		title.append("Unit of the bar ");
		title.append(index);
		boolean ok = Math.abs(units[index] - expected) < 1e-12;
		Check.report(ok, title.toString(), String.valueOf(units[index]), String.valueOf(expected));
	}

	/**
	 * Bars all alike, whose rows are known: from the low to the high there is a
	 * unit, and the last close is in the row 20 of 41. In the middle of its bar,
	 * the image reaches a unit and a half, so a unit is 13 rows; when the last bar
	 * closes at its high, two units, 10 rows each.
	 */
	private static void testFlat() {
		Check.section("Rows");
		double[][] prices = new double[500][];
		for (int i = 0; i < prices.length; i++) {
			prices[i] = new double[] { 100, 101, 99, 100 };
		}
		int last = prices.length - 1;
		BarSequence bars = createBars(prices);
		List<Sheet> sheets = drawSimple(bars, last, 20);
		Check.equal("Close", getRows(sheets.get(0), 19), "20");
		Check.equal("High to low", getRows(sheets.get(1), 19), "13 14 15 16 17 18 19 20 21 22 23 24 25 26 27");
		Check.equal("Grid, a column with dots", getRows(sheets.get(2), 0), "0 7 13 20 27 33 40");
		Check.equal("Grid, a column without dots", getRows(sheets.get(2), 1), "20");

		prices[last][3] = 101;
		bars = createBars(prices);
		sheets = drawSimple(bars, last, 20);
		Check.equal("First close", getRows(sheets.get(0), 0), "25");
		Check.equal("Line to the last close, its first half", getRows(sheets.get(0), 18), "23 24 25");
		Check.equal("Line to the last close, the rest", getRows(sheets.get(0), 19), "20 21 22");
		Check.equal("Grid through the last close", getRows(sheets.get(2), 8), "0 5 10 15 20 25 30 35 40");
	}

	/**
	 * Draws an image of 20 bars, 41 rows high, with the closes, the ranges and a grid
	 * of 1 %.
	 *
	 * @param bars  The bars.
	 * @param index The bar.
	 * @param width The width of the image.
	 * @return The sheets.
	 */
	private static List<Sheet> drawSimple(BarSequence bars, int index, int width) {
		ImageObject closes = new LineObject(TRXTexts.Player.CLOSES, bars);
		ImageObject ranges = new RangesObject(TRXTexts.Player.RANGES, bars);
		ImageObject grid = new GridObject(TRXTexts.Player.GRID, 0.01);
		List<ImageObject> objects = List.of(closes, ranges, grid);
		double[] units = RangeUnit.compute(bars);
		ImagePainter painter = new ImagePainter(bars, units, objects, 20);
		List<Sheet> sheets = painter.draw(index, width, 41);
		return sheets;
	}

	/**
	 * At any width a bar is one pixel wide, at the center of its share, and a flat
	 * line one pixel high.
	 */
	private static void testSize() {
		Check.section("Size");
		double[][] prices = new double[500][];
		for (int i = 0; i < prices.length; i++) {
			prices[i] = new double[] { 100, 101, 99, 100 };
		}
		BarSequence bars = createBars(prices);
		List<Sheet> sheets = drawSimple(bars, prices.length - 1, 100);
		StringBuilder columns = new StringBuilder();
		for (int column = 0; column < 20; column++) {
			String rows = getRows(sheets.get(1), column);
			columns.append(rows.isEmpty() ? '.' : '|');
		}
		Check.equal("Five pixels a bar", columns.toString(), "..|....|....|....|..");
		Check.equal("Between two bars, the line of the closes", getRows(sheets.get(0), 5), "20");
		sheets = drawSimple(bars, prices.length - 1, 10);
		Check.equal("Two bars in a pixel", getRows(sheets.get(1), 9), "13 14 15 16 17 18 19 20 21 22 23 24 25 26 27");
	}

	/**
	 * The numbers of the grid, at the rows of its lines, from the last close outwards,
	 * round and the same up and down. The other objects have none.
	 */
	private static void testLevels() {
		Check.section("Numbers of the grid");
		double[][] prices = new double[500][];
		for (int i = 0; i < prices.length; i++) {
			prices[i] = new double[] { 100, 101, 99, 100 };
		}
		BarSequence bars = createBars(prices);
		ImageObject ranges = new RangesObject(TRXTexts.Player.RANGES, bars);
		ImageObject grid = new GridObject(TRXTexts.Player.GRID, 0.01);
		double[] units = RangeUnit.compute(bars);
		ImagePainter painter = new ImagePainter(bars, units, List.of(ranges, grid), 20);
		ImageScale scale = painter.createScale(prices.length - 1, null, 20, 41);
		StringBuilder text = new StringBuilder();
		for (Level level : grid.getLevels(scale)) {
			long change = Math.round(level.change() * 1000000);
			text.append(text.isEmpty() ? "" : " ");
			text.append(level.row());
			text.append(":");
			text.append(change);
		}
		Check.equal("Row and change, in millionths", text.toString(), "20:0 13:10000 27:-10000 7:20000 33:-20000 0:30000 40:-30000");
		Check.Action none = () -> new GridObject(TRXTexts.Player.GRID, 0);
		Check.error("A grid without interval", IllegalArgumentException.class, none);
		int others = ranges.getLevels(scale).size();
		Check.equal("The ranges, without numbers", String.valueOf(others), "0");
	}

	/**
	 * The same moves turned over, up instead of down, give the same image turned
	 * over: the agent sees a long and a short alike.
	 */
	private static void testMirror() {
		Check.section("Up and down alike");
		double[][] prices = createRandom(600);
		double[][] inverse = new double[prices.length][];
		for (int i = 0; i < prices.length; i++) {
			double[] bar = prices[i];
			inverse[i] = new double[] { 1 / bar[0], 1 / bar[2], 1 / bar[1], 1 / bar[3] };
		}
		int last = prices.length - 1;
		List<Sheet> sheets = drawSimple(createBars(prices), last, 50);
		List<Sheet> turned = drawSimple(createBars(inverse), last, 50);
		boolean mirror = true;
		// Not the grid, the last one: 1 % down is a little more than 1 % up.
		for (int i = 0; i < sheets.size() - 1; i++) {
			Sheet sheet = sheets.get(i);
			Sheet other = turned.get(i);
			for (int row = 0; row < sheet.getHeight(); row++) {
				for (int column = 0; column < sheet.getWidth(); column++) {
					boolean drawn = sheet.isDrawn(column, row);
					mirror &= drawn == other.isDrawn(column, sheet.getHeight() - 1 - row);
				}
			}
		}
		Check.report(mirror, "The image turned over", String.valueOf(mirror), "true");
	}

	/**
	 * @param size The number of bars.
	 * @return The open, high, low and close of bars at random, always the same.
	 */
	private static double[][] createRandom(int size) {
		Random random = new Random(7);
		double[][] prices = new double[size][];
		double close = 1.1;
		for (int i = 0; i < size; i++) {
			double open = close;
			close = open * Math.exp(random.nextGaussian() * 0.001);
			double high = Math.max(open, close) * (1 + random.nextDouble() * 0.001);
			double low = Math.min(open, close) * (1 - random.nextDouble() * 0.001);
			prices[i] = new double[] { open, high, low, close };
		}
		return prices;
	}

	/**
	 * An average that comes from prices before the image, higher than all it shows,
	 * is not cut; one that looks ahead is not admitted.
	 */
	private static void testAverage() {
		Check.section("Averages");
		int size = 700;
		int width = 60;
		double[][] prices = new double[size][];
		for (int i = 0; i < size; i++) {
			double price = i < size - width ? 120 : 100;
			prices[i] = new double[] { price, price + 1, price - 1, price };
		}
		BarSequence bars = createBars(prices);
		TrainingAverage average = new TrainingAverage(IndicatorKind.WMA, 50, 1);
		AverageIndicator indicator = average.createIndicator();
		ImageObject ranges = new RangesObject(TRXTexts.Player.RANGES, bars);
		ImageObject line = new LineObject(TRXTexts.Player.AVERAGE_1, bars, indicator);
		double[] units = RangeUnit.compute(bars);
		ImagePainter painter = new ImagePainter(bars, units, List.of(ranges, line), width);
		List<Sheet> sheets = painter.draw(size - 1, width, 100);
		int highest = getFirstRow(sheets.get(0), 0);
		boolean whole = true;
		for (int column = 0; column < width; column++) {
			whole &= getFirstRow(sheets.get(1), column) > 0;
		}
		int start = getFirstRow(sheets.get(1), 0);
		Check.report(whole, "In every column, inside the margin", String.valueOf(whole), "true");
		Check.report(start < highest, "Above the prices", String.valueOf(start), "less than the row of the highs");

		AverageIndicator spine = new TrendSpine(21, false, 2);
		Check.Action ahead = () -> new LineObject(TRXTexts.Player.AVERAGE_1, bars, spine);
		Check.error("An average that looks ahead", IllegalArgumentException.class, ahead);
	}

	/**
	 * The images of the agent over random prices: they depend only on the moves, not
	 * on the price, and on nothing that comes after their bar.
	 */
	private static void testWhole() {
		Check.section("Images of the agent");
		int size = 700;
		int index = 640;
		double[][] prices = createRandom(size);
		double[][] dearer = new double[size][];
		double[][] changed = new double[size][];
		for (int i = 0; i < size; i++) {
			double[] bar = prices[i];
			double factor = i > index ? 1.5 : 1;
			dearer[i] = new double[] { bar[0] * 137, bar[1] * 137, bar[2] * 137, bar[3] * 137 };
			changed[i] = new double[] { bar[0] * factor, bar[1] * factor, bar[2] * factor, bar[3] * factor };
		}
		BarSequence bars = createBars(prices);
		ImagePainter painter = TradingImages.createMarketPainter(bars, PARAMETERS);
		Check.equal("First bar with an image", String.valueOf(painter.getFirst()), "479");
		Check.equal("Last bar with an image", String.valueOf(painter.getLast()), "699");
		String image = getText(painter, index);
		int count = painter.draw(index, 100, 80).size();
		Check.equal("Sheets", String.valueOf(count), "5");

		boolean middle = true;
		boolean seen = true;
		for (int i = painter.getFirst(); i <= painter.getLast(); i++) {
			List<Sheet> sheets = painter.draw(i, 100, 80);
			middle &= sheets.get(0).isDrawn(99, 39) && sheets.get(4).isDrawn(0, 39);
			for (int column = 0; column < 100; column++) {
				for (int sheet = 0; sheet < 4; sheet++) {
					seen &= getFirstRow(sheets.get(sheet), column) > 0;
					seen &= !sheets.get(sheet).isDrawn(column, 78);
				}
			}
		}
		Check.report(middle, "The last close always in the same row", String.valueOf(middle), "true");
		Check.report(seen, "Everything seen, inside the margin", String.valueOf(seen), "true");

		BarSequence dearerBars = createBars(dearer);
		ImagePainter dearerPainter = TradingImages.createMarketPainter(dearerBars, PARAMETERS);
		boolean same = getText(dearerPainter, index).equals(image);
		Check.report(same, "The same at another price", String.valueOf(same), "true");

		BarSequence changedBars = createBars(changed);
		ImagePainter changedPainter = TradingImages.createMarketPainter(changedBars, PARAMETERS);
		same = getText(changedPainter, index).equals(image);
		Check.report(same, "Nothing after its bar", String.valueOf(same), "true");
		boolean other = !getText(changedPainter, index + 1).equals(getText(painter, index + 1));
		Check.report(other, "The next one is another", String.valueOf(other), "true");

		TrainingAverage one = PARAMETERS.average1();
		TrainingAverage two = PARAMETERS.average2();
		ImageParameters swapped = new ImageParameters(100, BigDecimal.ONE, two, one);
		ImagePainter swappedPainter = TradingImages.createMarketPainter(bars, swapped);
		same = getText(swappedPainter, index).equals(image);
		Check.report(same, "The averages in any order, the slowest the last one", String.valueOf(same), "true");
		ImageParameters longer = new ImageParameters(200, BigDecimal.ONE, one, two);
		ImagePainter longerPainter = TradingImages.createMarketPainter(bars, longer);
		Check.equal("First bar with more bars back", String.valueOf(longerPainter.getFirst()), "575");
		TrainingAverage slower = new TrainingAverage(IndicatorKind.WMA, 377, 50);
		ImageParameters smoothed = new ImageParameters(200, BigDecimal.ONE, one, slower);
		ImagePainter smoothedPainter = TradingImages.createMarketPainter(bars, smoothed);
		Check.equal("First bar with a slower average", String.valueOf(smoothedPainter.getFirst()), "624");

		Check.Action before = () -> painter.draw(478, 100, 80);
		Check.error("Before the first image", IllegalArgumentException.class, before);
		BarSequence few = bars.range(0, 300);
		ImagePainter fewPainter = TradingImages.createMarketPainter(few, PARAMETERS);
		boolean none = fewPainter.getFirst() > fewPainter.getLast();
		Check.report(none, "No image with too few bars", String.valueOf(none), "true");
	}

	/**
	 * The sheets of the position: three levels, seen however far they are, with a
	 * circle at the bar of the entry, and nothing when out.
	 */
	private static void testPosition() {
		Check.section("Sheets of the position");
		int index = 640;
		BarSequence bars = createBars(createRandom(700));
		ImagePainter painter = TradingImages.createPainter(bars, PARAMETERS);
		List<Sheet> out = painter.draw(index, 100, 81);
		Check.equal("Sheets", String.valueOf(out.size()), "8");
		for (int sheet = 4; sheet < 7; sheet++) {
			Check.equal("Out, empty", String.valueOf(countDrawn(out.get(sheet))), "0");
		}
		double close = bars.getClose(index);
		ImagePosition position = new ImagePosition(index - 50, close * 0.97, close * 0.9, close * 1.2);
		List<Sheet> in = painter.draw(index, position, 100, 81);
		ImageScale scale = painter.createScale(index, position, 100, 81);
		double[] levels = { position.entry(), position.stopLoss(), position.stopProfit() };
		for (int i = 0; i < levels.length; i++) {
			int row = (int) scale.heightOf(levels[i]);
			String drawn = getRows(in.get(4 + i), 99);
			Check.equal("A line at its price, inside", drawn, String.valueOf(row));
			double back = scale.priceAt(scale.heightOf(levels[i]));
			boolean same = Math.abs(back / levels[i] - 1) < 1e-12;
			Check.report(same, "From the price to its height and back", String.valueOf(back), String.valueOf(levels[i]));
		}
		Check.report(in.get(0).isDrawn(99, 40), "The last close in the middle", "true", "true");
		boolean circle = countDrawn(in.get(4)) > 100;
		Check.report(circle, "The entry, with its circle", String.valueOf(countDrawn(in.get(4))), "more than 100");
		Check.equal("The stop loss, only its line", String.valueOf(countDrawn(in.get(5))), "100");
		ImagePosition old = new ImagePosition(index - 200, close * 0.97, close * 0.9, close * 1.2);
		List<Sheet> later = painter.draw(index, old, 100, 81);
		Check.equal("An entry before the image, only its line", String.valueOf(countDrawn(later.get(4))), "100");
	}

	/**
	 * @param sheet The sheet.
	 * @return The pixels drawn.
	 */
	private static int countDrawn(Sheet sheet) {
		int count = 0;
		for (int row = 0; row < sheet.getHeight(); row++) {
			for (int column = 0; column < sheet.getWidth(); column++) {
				count += sheet.isDrawn(column, row) ? 1 : 0;
			}
		}
		return count;
	}

	/**
	 * @param prices The open, high, low and close of each bar.
	 * @return The bars, one after another.
	 */
	private static BarSequence createBars(double[][] prices) {
		long first = Slots.slotOf(0, PERIOD);
		Bars bars = new Bars(PERIOD, first, prices.length);
		for (int i = 0; i < prices.length; i++) {
			double[] bar = prices[i];
			long time = Slots.timeOf(first + i, PERIOD);
			bars.set(time, bar[0], bar[1], bar[2], bar[3]);
		}
		BarSequence sequence = new BarSequence(bars);
		return sequence;
	}

	/**
	 * @param sheet  The sheet.
	 * @param column The column.
	 * @return The rows drawn, separated by spaces.
	 */
	private static String getRows(Sheet sheet, int column) {
		StringBuilder rows = new StringBuilder();
		for (int row = 0; row < sheet.getHeight(); row++) {
			if (sheet.isDrawn(column, row)) {
				rows.append(rows.isEmpty() ? "" : " ");
				rows.append(row);
			}
		}
		return rows.toString();
	}

	/**
	 * @param sheet  The sheet.
	 * @param column The column.
	 * @return The first row drawn, or -1.
	 */
	private static int getFirstRow(Sheet sheet, int column) {
		for (int row = 0; row < sheet.getHeight(); row++) {
			if (sheet.isDrawn(column, row)) {
				return row;
			}
		}
		return -1;
	}

	/**
	 * @param painter The painter.
	 * @param index   The bar.
	 * @return Its image as text, to compare it with another.
	 */
	private static String getText(ImagePainter painter, int index) {
		StringBuilder text = new StringBuilder();
		for (Sheet sheet : painter.draw(index, 100, 80)) {
			for (int row = 0; row < sheet.getHeight(); row++) {
				for (int column = 0; column < sheet.getWidth(); column++) {
					text.append(sheet.isDrawn(column, row) ? '#' : '.');
				}
				text.append('\n');
			}
		}
		return text.toString();
	}
}
