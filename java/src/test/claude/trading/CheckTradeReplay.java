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

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import msfx.app.trx.trading.TradingParameters;
import msfx.app.trx.trading.image.RangeUnit;
import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.Position;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.app.trx.trading.position.TradeReplay;
import msfx.app.trx.trading.position.TradingCosts;
import msfx.app.trx.trading.position.TradingNights;
import msfx.app.trx.training.TrainingAverage;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.IndicatorData;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.averages.AverageIndicator;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * Checks the rules of a position in Java against those of the simulator in
 * Python, trade by trade: plays again a run of the simple rules with its
 * settings, over the bars of its dataset, and compares each trade with the one
 * the run wrote. Always long, always short and the crossing of the averages,
 * whose rules are written only here; the trades at random can not be compared,
 * since the random numbers are different. Manual: the arguments are the root of
 * the training data and the name of the folder of the run.
 *
 * @author Miquel Sas
 */
public class CheckTradeReplay {

	/**
	 * The periods of a run.
	 */
	private static final String[] PERIODS = { "training", "validation" };
	/**
	 * The bars before the first unit.
	 */
	private static final int UNIT_BACK = 479;
	/**
	 * To wait.
	 */
	private static final Decision WAIT = new Decision.Wait();

	/**
	 * The run.
	 */
	private final File run;
	/**
	 * The folder of its dataset.
	 */
	private final File dataset;
	/**
	 * The period of the bars, in milliseconds.
	 */
	private final long period;
	/**
	 * The bars.
	 */
	private final BarSequence bars;
	/**
	 * The unit of each bar.
	 */
	private final double[] units;
	/**
	 * The nights of each bar.
	 */
	private final int[] nights;
	/**
	 * The costs.
	 */
	private final TradingCosts costs;
	/**
	 * The distance of the stop loss, in units.
	 */
	private final double stopLoss;
	/**
	 * The distance of the stop profit, in units.
	 */
	private final double stopProfit;
	/**
	 * The side of the fast average at each bar: 1 above the slow one, -1 below.
	 */
	private final double[] sides;
	/**
	 * The first bar where all is known.
	 */
	private final int warm;
	/**
	 * The trades that differ.
	 */
	private int different = 0;
	/**
	 * The trades compared.
	 */
	private int compared = 0;

	/**
	 * Entry point.
	 *
	 * @param args The root of the training data and the name of the run.
	 * @throws IOException If a file can not be read.
	 */
	public static void main(String[] args) throws IOException {
		CheckTradeReplay check = new CheckTradeReplay(args[0], args[1]);
		check.compareAll();
	}

	/**
	 * Reads the run and its dataset.
	 *
	 * @param root The root of the training data.
	 * @param name The name of the folder of the run.
	 * @throws IOException If a file can not be read.
	 */
	private CheckTradeReplay(String root, String name) throws IOException {
		run = new File(root, "runs/trading/".concat(name));
		JSONObject content = read(new File(run, "settings.json"));
		String datasetName = content.get("dataset").getString();
		dataset = new File(root, "datasets/prices/".concat(datasetName));
		period = content.get("series").getObject().get("periodMillis").getNumber().longValue();
		bars = readBars();
		units = RangeUnit.compute(bars);
		nights = TradingNights.compute(bars, period);
		JSONObject settings = content.get("settings").getObject();
		stopLoss = getDouble(settings, "stopLoss");
		stopProfit = getDouble(settings, "stopProfit");
		double multiplier = getDouble(settings, "multiplier");
		costs = readCosts(content.get("costs").getObject(), multiplier);
		AverageIndicator fast = readAverage(content.get("fast").getObject());
		AverageIndicator slow = readAverage(content.get("slow").getObject());
		double[] fastCurve = compute(fast);
		double[] slowCurve = compute(slow);
		sides = new double[bars.size()];
		for (int i = 0; i < sides.length; i++) {
			sides[i] = Math.signum(fastCurve[i] - slowCurve[i]);
		}
		int back = Math.max(fast.getBarsBack(), slow.getBarsBack());
		warm = Math.max(back, UNIT_BACK);
	}

	/**
	 * Compares the rules in both periods and prints the outcome.
	 *
	 * @throws IOException If a file can not be read.
	 */
	private void compareAll() throws IOException {
		JSONObject manifest = read(new File(dataset, "manifest.json"));
		JSONObject cut = manifest.get("cut").getObject();
		Function<TradeReplay, Decision> alwaysLong = replay -> decideAlways(replay, Side.LONG);
		Function<TradeReplay, Decision> alwaysShort = replay -> decideAlways(replay, Side.SHORT);
		Function<TradeReplay, Decision> cross = replay -> decideCross(replay);
		for (String name : PERIODS) {
			JSONObject limits = cut.get(name).getObject();
			int from = limits.get("fromIndex").getNumber().intValue();
			int to = limits.get("toIndex").getNumber().intValue();
			int first = Math.max(from, warm);
			compare(name, "always_long", first, to, alwaysLong);
			compare(name, "always_short", first, to, alwaysShort);
			compare(name, "averages_cross", first, to, cross);
		}
		System.out.println(String.format(Locale.ROOT, "Trades compared: %d, different: %d", compared, different));
		System.exit(different == 0 && compared > 0 ? 0 : 1);
	}

	/**
	 * Plays a rule in a period and compares its trades with those of the run.
	 *
	 * @param name  The name of the period.
	 * @param rule  The name of the rule.
	 * @param first The bar of the first decision.
	 * @param end   The index after the last bar.
	 * @param rules Who decides.
	 * @throws IOException If the trades of the run can not be read.
	 */
	private void compare(String name, String rule, int first, int end, Function<TradeReplay, Decision> rules)
			throws IOException {
		TradeReplay replay = new TradeReplay(bars, period, units, nights, costs, first);
		while (replay.getIndex() < end - 1) {
			Decision decision = rules.apply(replay);
			replay.next(decision);
		}
		List<Trade> trades = new ArrayList<>(replay.getTrades());
		Trade open = replay.getOpenTrade();
		if (open != null) {
			trades.add(open);
		}
		String file = String.format("trades-%s-%s.json", name, rule);
		JSONArray expected = read(new File(run, file)).get("trades").getArray();
		int before = different;
		if (trades.size() != expected.size()) {
			different++;
			System.out.println(String.format("%s: %d trades, %d in Python", file, trades.size(), expected.size()));
		}
		int count = Math.min(trades.size(), expected.size());
		double total = 0;
		for (int i = 0; i < count; i++) {
			Trade trade = trades.get(i);
			JSONObject other = expected.get(i).getObject();
			String difference = findDifference(trade, other);
			compared++;
			total += trade.percent();
			if (difference != null) {
				different++;
				System.out.println(String.format("%s, trade %d: %s", file, i, difference));
			}
		}
		String line = String.format(Locale.ROOT, "%-10s %-15s %4d trades, result %7.2f %%, different %d", name,
				rule, trades.size(), total, different - before);
		System.out.println(line);
	}

	/**
	 * Compares a trade with that of Python. Its numbers are written rounded, so
	 * they may differ in what the rounding takes.
	 *
	 * @param trade The trade.
	 * @param other The trade of Python.
	 * @return The first value that differs, or null if none does.
	 */
	private static String findDifference(Trade trade, JSONObject other) {
		String side = trade.side().name().toLowerCase(Locale.ROOT);
		String reason = trade.reason().name().toLowerCase(Locale.ROOT);
		if (!side.equals(other.get("side").getString()) || !reason.equals(other.get("reason").getString())) {
			return String.format("%s %s, %s", side, reason, other);
		}
		String[] names = { "entryTime", "exitTime", "bars", "entryPrice", "stopLoss", "stopProfit", "exitPrice",
				"spread", "slippage", "swap", "commission", "points", "percent" };
		double[] values = { trade.entryTime(), trade.exitTime(), trade.getBars(), trade.entryPrice(), trade.stopLoss(),
				trade.stopProfit(), trade.exitPrice(), trade.spread(), trade.slippage(), trade.swap(),
				trade.commission(), trade.points(), trade.percent() };
		double[] margins = { 0, 0, 0, 6e-9, 6e-9, 6e-9, 6e-9, 6e-5, 6e-5, 6e-5, 6e-5, 6e-5, 6e-7 };
		for (int i = 0; i < names.length; i++) {
			double expected = getDouble(other, names[i]);
			if (!(Math.abs(values[i] - expected) <= margins[i])) {
				return String.format(Locale.ROOT, "%s %s, %s in Python", names[i], values[i], expected);
			}
		}
		return null;
	}

	/**
	 * Is always on a side.
	 *
	 * @param replay The replay.
	 * @param side   The side.
	 * @return To open when out.
	 */
	private Decision decideAlways(TradeReplay replay, Side side) {
		boolean out = replay.getPosition() == null;
		Decision decision = out ? new Decision.OpenAtDistances(side, stopLoss, stopProfit) : WAIT;
		return decision;
	}

	/**
	 * Is on the side of the fast average, and closes when it changes.
	 *
	 * @param replay The replay.
	 * @return The decision.
	 */
	private Decision decideCross(TradeReplay replay) {
		double wanted = sides[replay.getIndex()];
		Position position = replay.getPosition();
		if (position != null) {
			boolean crossed = wanted == -position.side().getSign();
			Decision holding = crossed ? new Decision.Close() : WAIT;
			return holding;
		}
		if (wanted == 0) {
			return WAIT;
		}
		Side side = wanted > 0 ? Side.LONG : Side.SHORT;
		Decision opening = new Decision.OpenAtDistances(side, stopLoss, stopProfit);
		return opening;
	}

	/**
	 * @param average An average.
	 * @return Its value at each bar.
	 */
	private double[] compute(AverageIndicator average) {
		int size = bars.size();
		IndicatorData data = new IndicatorData(average.getLineCount(), size);
		average.compute(bars, data);
		double[] values = new double[size];
		for (int i = 0; i < size; i++) {
			values[i] = data.get(0, i);
		}
		return values;
	}

	/**
	 * @param content The average of the request of the run.
	 * @return Its indicator.
	 */
	private static AverageIndicator readAverage(JSONObject content) {
		IndicatorKind kind = IndicatorKind.valueOf(content.get("kind").getString());
		int length = content.get("period").getNumber().intValue();
		int smoothing = content.get("smoothing").getNumber().intValue();
		TrainingAverage average = new TrainingAverage(kind, length, smoothing);
		AverageIndicator indicator = average.createIndicator();
		return indicator;
	}

	/**
	 * @param content    The costs of the request of the run.
	 * @param multiplier Their multiplier.
	 * @return The costs.
	 */
	private static TradingCosts readCosts(JSONObject content, double multiplier) {
		double spread = getDouble(content, "spread");
		double slippage = getDouble(content, "slippage");
		double swapLong = getDouble(content, "swapLong");
		double swapShort = getDouble(content, "swapShort");
		double commission = getDouble(content, "commission");
		double point = getDouble(content, "point");
		TradingParameters parameters = new TradingParameters("", "", spread, slippage, swapLong, swapShort, commission,
				point);
		TradingCosts costs = parameters.createCosts(multiplier);
		return costs;
	}

	/**
	 * Reads the bars of the dataset.
	 *
	 * @return The bars.
	 * @throws IOException If a file can not be read.
	 */
	private BarSequence readBars() throws IOException {
		ByteBuffer times = readNumPy(new File(dataset, "time.npy"), "<i8");
		ByteBuffer prices = readNumPy(new File(dataset, "bars.npy"), "<f8");
		int size = times.remaining() / Long.BYTES;
		int start = times.position();
		long first = Slots.slotOf(times.getLong(start), period);
		long last = Slots.slotOf(times.getLong(start + (size - 1) * Long.BYTES), period);
		Bars slots = new Bars(period, first, (int) (last - first + 1));
		for (int i = 0; i < size; i++) {
			long time = times.getLong();
			double open = prices.getDouble();
			double high = prices.getDouble();
			double low = prices.getDouble();
			double close = prices.getDouble();
			slots.set(time, open, high, low, close);
		}
		BarSequence sequence = new BarSequence(slots);
		return sequence;
	}

	/**
	 * Reads a NumPy file of version 1.0.
	 *
	 * @param file The file.
	 * @param type The type of its elements.
	 * @return Its elements, from the position of the buffer.
	 * @throws IOException If it can not be read, or is of another type.
	 */
	private static ByteBuffer readNumPy(File file, String type) throws IOException {
		byte[] content = Files.readAllBytes(file.toPath());
		ByteBuffer buffer = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
		int length = buffer.getShort(8);
		String header = new String(content, 10, length, StandardCharsets.US_ASCII);
		if (content[6] != 1 || !header.contains(type)) {
			throw new IOException("Not the NumPy file expected: ".concat(file.getName()));
		}
		buffer.position(10 + length);
		return buffer;
	}

	/**
	 * @param object An object.
	 * @param name   The name of a number.
	 * @return The number.
	 */
	private static double getDouble(JSONObject object, String name) {
		JSONEntry entry = object.get(name);
		double value = entry.getNumber().doubleValue();
		return value;
	}

	/**
	 * @param file A JSON file.
	 * @return Its object.
	 * @throws IOException If it can not be read.
	 */
	private static JSONObject read(File file) throws IOException {
		try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
			JSONObject content = JSONObject.parse(reader);
			return content;
		}
	}
}
