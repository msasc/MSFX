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

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import msfx.app.trx.trading.TradingParameters;
import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.EndReason;
import msfx.app.trx.trading.position.OrdersChange;
import msfx.app.trx.trading.position.Position;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.app.trx.trading.position.TradeReplay;
import msfx.app.trx.trading.position.TradingCosts;
import msfx.app.trx.trading.position.TradingNights;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import test.claude.Check;

/**
 * Tests the rules of a position with prices written by hand. The first ones are
 * the cases of the simulator in Python (python/tests/test_trading.py), with the
 * same bars and numbers, since both have to do the same; the last ones, the
 * orders at prices and their changes, are only here until the agent moves them.
 * Every series has eight bars flat at 100 but those written, and a unit of 1 %.
 *
 * @author Miquel Sas
 */
public class TestTradeReplay {

	/**
	 * The period of the bars, an hour.
	 */
	private static final long PERIOD = 3600000;
	/**
	 * The bars of a series.
	 */
	private static final int SIZE = 8;
	/**
	 * No costs.
	 */
	private static final TradingCosts FREE = new TradingCosts(1, 0, 0, 0, 0, 0);
	/**
	 * Costs easy to follow by hand, without a commission.
	 */
	private static final TradingCosts CHARGED = new TradingCosts(0.1, 0.2, 0.1, 0.05, 0.03, 0);
	/**
	 * To wait.
	 */
	private static final Decision WAIT = new Decision.Wait();
	/**
	 * To close.
	 */
	private static final Decision CLOSE = new Decision.Close();
	/**
	 * To open a long with its orders at 2 and 4 units.
	 */
	private static final Decision LONG = new Decision.OpenAtDistances(Side.LONG, 2, 4);
	/**
	 * To open a short with its orders at 2 and 4 units.
	 */
	private static final Decision SHORT = new Decision.OpenAtDistances(Side.SHORT, 2, 4);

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
		Check.start("Trade replay");
		testEntry();
		testOrders();
		testSlippage();
		testBarOfEntry();
		testClose();
		testSwap();
		testCommission();
		testOpenTrade();
		testNights();
		testCosts();
		testOrdersAtPrices();
		testMoves();
		testRefused();
	}

	/**
	 * The entry pays the spread and the slippage, and the orders are measured from
	 * it.
	 */
	private static void testEntry() {
		Check.section("Entry");
		BarSequence bars = createBars(Map.of(1, bar(100.5, 101, 100, 100.5)));
		Trade bought = playOne(bars, CHARGED, LONG, CLOSE);
		number("Long, entry", bought.entryPrice(), 100.8);
		number("Long, stop loss", bought.stopLoss(), 100.8 * 0.98);
		number("Long, stop profit", bought.stopProfit(), 100.8 * 1.04);
		number("Long, bar of the entry", bought.entryIndex(), 1);
		number("Long, bar of the exit", bought.exitIndex(), 2);
		number("Long, time of the exit", bought.exitTime(), 2 * PERIOD);
		number("Long, exit", bought.exitPrice(), 99.9);
		number("Long, points", bought.points(), -9);
		number("Long, percent", bought.percent(), -90 / 100.8);
		number("Long, spread", bought.spread(), 2);
		number("Long, slippage", bought.slippage(), 2);
		Trade sold = playOne(bars, CHARGED, SHORT, CLOSE);
		number("Short, entry", sold.entryPrice(), 100.2);
		number("Short, stop loss", sold.stopLoss(), 100.2 * 1.02);
		number("Short, stop profit", sold.stopProfit(), 100.2 * 0.96);
		number("Short, exit", sold.exitPrice(), 100.1);
		number("Short, points", sold.points(), 1);
	}

	/**
	 * A stop at its price or at the open beyond it, and the loss first when a bar
	 * reaches both; the sides exchanged for a short.
	 */
	private static void testOrders() {
		Check.section("Orders");
		end("Long, loss reached", LONG, bar(100, 100, 98, 99), 98, EndReason.STOP_LOSS);
		end("Long, opens beyond the loss", LONG, bar(97, 99, 96, 98), 97, EndReason.STOP_LOSS);
		end("Long, through the profit", LONG, bar(100, 104.5, 100, 104), 104, EndReason.STOP_PROFIT);
		end("Long, opens beyond the profit", LONG, bar(106, 107, 105, 106), 106, EndReason.STOP_PROFIT);
		end("Long, both", LONG, bar(100, 105, 97, 104), 98, EndReason.STOP_LOSS);
		end("Short, loss reached", SHORT, bar(100, 102, 100, 101), 102, EndReason.STOP_LOSS);
		end("Short, opens beyond the loss", SHORT, bar(103, 104, 101, 102), 103, EndReason.STOP_LOSS);
		end("Short, through the profit", SHORT, bar(100, 100, 95.5, 96), 96, EndReason.STOP_PROFIT);
		end("Short, opens beyond the profit", SHORT, bar(94, 95, 93, 94), 94, EndReason.STOP_PROFIT);
		end("Short, both", SHORT, bar(100, 103, 95, 96), 102, EndReason.STOP_LOSS);
		BarSequence touched = createBars(Map.of(3, bar(100, 104, 100, 103)));
		TradeReplay replay = play(touched, FREE, LONG);
		number("The profit only touched, trades", replay.getTrades().size(), 0);
	}

	/**
	 * A stop loss slips, within the bar and at an open beyond it; a stop profit
	 * never does.
	 */
	private static void testSlippage() {
		Check.section("Slippage");
		TradingCosts slips = new TradingCosts(1, 0, 0.5, 0, 0, 0);
		Trade within = playOne(createBars(Map.of(3, bar(100, 100, 98, 99))), slips, LONG);
		number("Loss within the bar", within.exitPrice(), 100.5 * 0.98 - 0.5);
		Trade beyond = playOne(createBars(Map.of(3, bar(97, 99, 96, 98))), slips, LONG);
		number("Loss at the open", beyond.exitPrice(), 96.5);
		number("Loss, slippage", beyond.slippage(), 1);
		Trade profit = playOne(createBars(Map.of(3, bar(100, 105, 100, 104))), slips, LONG);
		number("Profit", profit.exitPrice(), 100.5 * 1.04);
		number("Profit, slippage", profit.slippage(), 0.5);
	}

	/**
	 * The orders work from the entry, and another position can be opened from the
	 * close of that bar.
	 */
	private static void testBarOfEntry() {
		Check.section("The bar of the entry");
		BarSequence bars = createBars(Map.of(1, bar(100, 100, 97, 99)));
		TradeReplay replay = play(bars, FREE, LONG, SHORT);
		Trade first = replay.getTrades().get(0);
		Check.equal("It ends the trade", first.reason().name(), "STOP_LOSS");
		number("Its bars", first.getBars(), 1);
		number("The next entry", replay.getPosition().entryIndex(), 2);
	}

	/**
	 * A position closed at an open is not reached by its orders later in the bar.
	 */
	private static void testClose() {
		Check.section("Close");
		BarSequence bars = createBars(Map.of(3, bar(100, 101, 90, 95)));
		Trade trade = playOne(bars, FREE, LONG, WAIT, CLOSE);
		Check.equal("Reason", trade.reason().name(), "CLOSED");
		number("Exit", trade.exitPrice(), 100);
	}

	/**
	 * The nights are charged to the positions that come from the bar before, those
	 * of a weekend together.
	 */
	private static void testSwap() {
		Check.section("Swap");
		BarSequence bars = createBars(Map.of());
		int[] nights = { 0, 1, 1, 0, 3, 0, 0, 0 };
		TradeReplay bought = play(bars, nights, CHARGED, LONG);
		number("Long, swap", bought.getOpenTrade().swap(), 4 * 0.5);
		number("Long, points", bought.getOpenTrade().points(), -(3 + 1 + 2));
		TradeReplay sold = play(bars, nights, CHARGED, SHORT);
		number("Short, swap", sold.getOpenTrade().swap(), 4 * 0.3);
	}

	/**
	 * The commission is paid at the entry and at any exit, the stop profit too, and
	 * moves neither the prices nor the orders.
	 */
	private static void testCommission() {
		Check.section("Commission");
		TradingCosts costs = new TradingCosts(0.1, 0, 0, 0, 0, 0.04);
		BarSequence bars = createBars(Map.of(3, bar(100, 105, 100, 104)));
		Trade profit = playOne(bars, costs, LONG);
		number("Entry", profit.entryPrice(), 100);
		number("Stop loss", profit.stopLoss(), 98);
		number("Exit", profit.exitPrice(), 104);
		number("Commission", profit.commission(), 0.8);
		number("Points, stop profit", profit.points(), 40 - 0.8);
		number("Points, stop loss", playOne(bars, costs, SHORT).points(), -20 - 0.8);
		number("Points, closed", playOne(bars, costs, LONG, CLOSE).points(), -0.8);
		TradeReplay open = play(createBars(Map.of()), costs, LONG);
		number("Points, open", open.getOpenTrade().points(), -0.8);
	}

	/**
	 * A position open is valued at the last close with the slippage of closing it,
	 * and goes on.
	 */
	private static void testOpenTrade() {
		Check.section("Open at the end");
		BarSequence bars = createBars(Map.of(7, bar(100, 103, 100, 102)));
		TradeReplay replay = play(bars, CHARGED, LONG);
		Trade trade = replay.getOpenTrade();
		Check.equal("Reason", trade.reason().name(), "OPEN");
		number("Exit", trade.exitPrice(), 101.9);
		number("Not a trade ended", replay.getTrades().size(), 0);
		Check.report(replay.getPosition() != null, "It goes on", String.valueOf(replay.getPosition()), "a position");
		Check.error("No more bars", IllegalStateException.class, () -> replay.next(WAIT));
		TradeReplay out = play(bars, CHARGED);
		Check.equal("Out, nothing to value", String.valueOf(out.getOpenTrade()), "null");
	}

	/**
	 * A night at 17:00 of New York, in winter and in summer, and three for a
	 * weekend.
	 */
	private static void testNights() {
		Check.section("Nights");
		String[] moments = { "2026-01-14T21:00:00Z", "2026-01-14T22:00:00Z", "2026-01-16T21:00:00Z",
				"2026-01-18T22:00:00Z", "2026-07-14T20:00:00Z", "2026-07-14T21:00:00Z" };
		long first = Instant.parse(moments[0]).toEpochMilli();
		long last = Instant.parse(moments[moments.length - 1]).toEpochMilli();
		int slots = (int) ((last - first) / PERIOD) + 1;
		Bars bars = new Bars(PERIOD, Slots.slotOf(first, PERIOD), slots);
		for (String moment : moments) {
			long time = Instant.parse(moment).toEpochMilli();
			bars.set(time, 100, 100, 100, 100);
		}
		BarSequence sequence = new BarSequence(bars);
		int[] nights = TradingNights.compute(sequence, PERIOD);
		number("First bar", nights[0], 0);
		number("A night in winter", nights[1], 1);
		number("A day later, before the hour", nights[2], 1);
		number("A weekend", nights[3], 3);
		number("A night in summer", nights[5], 1);
	}

	/**
	 * The points of the table become prices, multiplied.
	 */
	private static void testCosts() {
		Check.section("Costs");
		TradingParameters parameters = new TradingParameters("TD", "EURUSD", 0.5, 0.5, 0.4, 0.3, 0.35, 0.0001);
		TradingCosts costs = parameters.createCosts(2);
		number("Point", costs.point(), 0.0001);
		number("Spread", costs.spread(), 0.0001);
		number("Slippage", costs.slippage(), 0.0001);
		number("Swap long", costs.swapLong(), 0.00008);
		number("Swap short", costs.swapShort(), 0.00006);
		number("Commission", costs.commission(), 0.00007);
	}

	/**
	 * The orders placed at prices stay there whatever the entry is, and the
	 * position is not opened if the bar opens beyond one of them.
	 */
	private static void testOrdersAtPrices() {
		Check.section("Orders at prices");
		Decision bought = new Decision.Open(Side.LONG, 99, 102);
		Decision sold = new Decision.Open(Side.SHORT, 101, 98);
		TradeReplay replay = play(createBars(Map.of(1, bar(100.5, 101, 100, 100))), CHARGED, bought);
		Position position = replay.getPosition();
		number("Entry", position.entryPrice(), 100.8);
		number("Stop loss", position.getStopLoss(), 99);
		number("Stop profit", position.getStopProfit(), 102);
		notOpened("Long, opens at the loss", bought, FREE, 99);
		notOpened("Long, opens beyond the loss", bought, FREE, 98);
		notOpened("Long, opens beyond the profit", bought, FREE, 103);
		notOpened("Long, the costs take the entry to the profit", bought, CHARGED, 101.8);
		notOpened("Short, opens beyond the loss", sold, FREE, 102);
		notOpened("Short, opens beyond the profit", sold, FREE, 97);
		Trade ended = playOne(createBars(Map.of(1, bar(99.5, 100, 98.5, 100))), FREE, bought);
		number("Opened and ended in its bar", ended.exitPrice(), 99);
	}

	/**
	 * The orders moved work from the open of the next bar, and every change is
	 * kept.
	 */
	private static void testMoves() {
		Check.section("Moves");
		BarSequence rises = createBars(Map.of(2, bar(100, 103, 100, 103), 3, bar(103, 103, 102, 103), 4,
				bar(103, 103, 101, 102)));
		Decision move = new Decision.Move(101.5, 110);
		Trade trade = playOne(rises, FREE, LONG, WAIT, move);
		number("A loss above the entry protects a profit", trade.exitPrice(), 101.5);
		number("It works after the decision", trade.exitIndex(), 4);
		number("The loss of the entry is kept", trade.stopLoss(), 98);
		number("The profit of the entry is kept", trade.stopProfit(), 104);
		OrdersChange expected = new OrdersChange(3, 3 * PERIOD, 101.5, 110);
		Check.equal("The change", trade.changes().toString(), List.of(expected).toString());

		Trade beyond = playOne(createBars(Map.of(2, bar(100, 103, 100, 103), 3, bar(101, 102, 100, 101))), FREE, LONG,
				WAIT, move);
		number("The bar opens beyond the loss moved", beyond.exitPrice(), 101);
		Trade profit = playOne(createBars(Map.of(3, bar(102, 102, 100, 101))), FREE, LONG, WAIT,
				new Decision.Move(98, 101));
		Check.equal("The bar opens beyond the profit moved", profit.reason().name(), "STOP_PROFIT");
		number("At its open", profit.exitPrice(), 102);

		BarSequence flat = createBars(Map.of());
		TradeReplay same = play(flat, FREE, LONG, new Decision.Move(98, 104));
		number("Orders left where they are, changes", same.getPosition().changes().size(), 0);
		TradeReplay several = play(flat, FREE, SHORT, new Decision.Move(101.5, 90), new Decision.Move(101, 95),
				new Decision.Move(101, 97));
		number("Short, changes", several.getPosition().changes().size(), 3);
		number("Short, stop loss", several.getPosition().getStopLoss(), 101);
		number("Short, stop profit, away and nearer", several.getPosition().getStopProfit(), 97);
		int[] nights = { 0, 0, 1, 0, 0, 0, 0, 0 };
		TradeReplay moved = play(flat, nights, CHARGED, LONG, new Decision.Move(99, 104));
		number("The night of a bar with a change", moved.getOpenTrade().swap(), 0.5);
	}

	/**
	 * What the situation does not offer and the orders that break the rules are
	 * refused, and nothing changes.
	 */
	private static void testRefused() {
		Check.section("Refused");
		TradeReplay out = createReplay(createBars(Map.of()), new int[SIZE], FREE);
		refused("Close when out", out, CLOSE);
		refused("Move when out", out, new Decision.Move(99, 101));
		refused("Long, the loss above", out, new Decision.Open(Side.LONG, 101, 102));
		refused("Long, the profit below", out, new Decision.Open(Side.LONG, 98, 99));
		refused("Short, the loss below", out, new Decision.Open(Side.SHORT, 99, 98));
		refused("Short, the profit above", out, new Decision.Open(Side.SHORT, 102, 101));
		refused("An order without a price", out, new Decision.Open(Side.LONG, Double.NaN, 102));
		refused("A distance of zero", out, new Decision.OpenAtDistances(Side.LONG, 0, 4));
		TradeReplay in = createReplay(createBars(Map.of()), new int[SIZE], FREE);
		in.next(LONG);
		refused("Open in a position", in, SHORT);
		refused("Open at prices in a position", in, new Decision.Open(Side.SHORT, 101, 99));
		refused("The loss away from the price", in, new Decision.Move(97.9, 104));
		refused("The loss beyond the price", in, new Decision.Move(100.5, 104));
		refused("The profit beyond the price", in, new Decision.Move(98, 99.5));
		TradeReplay sold = createReplay(createBars(Map.of()), new int[SIZE], FREE);
		sold.next(SHORT);
		refused("Short, the loss away from the price", sold, new Decision.Move(102.1, 96));
	}

	/**
	 * Checks that a decision is refused and changes nothing.
	 *
	 * @param title    What is checked.
	 * @param replay   The replay.
	 * @param decision The decision.
	 */
	private static void refused(String title, TradeReplay replay, Decision decision) {
		int index = replay.getIndex();
		Position position = replay.getPosition();
		Check.error(title, IllegalArgumentException.class, () -> replay.next(decision));
		boolean same = replay.getIndex() == index && replay.getPosition() == position;
		Check.report(same, title, "The same bar and position: ".concat(String.valueOf(same)), "true");
	}

	/**
	 * Checks that a position is not opened.
	 *
	 * @param title    What is checked.
	 * @param decision The decision.
	 * @param costs    The costs.
	 * @param open     The open of the next bar.
	 */
	private static void notOpened(String title, Decision decision, TradingCosts costs, double open) {
		BarSequence bars = createBars(Map.of(1, bar(open, open, open, open)));
		TradeReplay replay = createReplay(bars, new int[SIZE], costs);
		Trade ended = replay.next(decision);
		boolean out = ended == null && replay.getPosition() == null && replay.getTrades().isEmpty();
		Check.report(out, title, "Out: ".concat(String.valueOf(out)), "true");
		number(title, replay.getIndex(), 1);
	}

	/**
	 * Checks how a bar, the third after the entry, ends a position without costs.
	 *
	 * @param title    What is checked.
	 * @param decision The decision to open.
	 * @param bar      The bar.
	 * @param price    The price of the exit.
	 * @param reason   How it ends.
	 */
	private static void end(String title, Decision decision, double[] bar, double price, EndReason reason) {
		Trade trade = playOne(createBars(Map.of(3, bar)), FREE, decision);
		number(title, trade.exitPrice(), price);
		number(title, trade.exitIndex(), 3);
		Check.equal(title, trade.reason().name(), reason.name());
	}

	/**
	 * Plays a series where there is one trade.
	 *
	 * @param bars      The bars.
	 * @param costs     The costs.
	 * @param decisions The first decisions; then, to wait.
	 * @return The trade.
	 */
	private static Trade playOne(BarSequence bars, TradingCosts costs, Decision... decisions) {
		TradeReplay replay = play(bars, costs, decisions);
		number("One trade", replay.getTrades().size(), 1);
		Trade trade = replay.getTrades().get(0);
		return trade;
	}

	/**
	 * Plays a series without nights to its end.
	 *
	 * @param bars      The bars.
	 * @param costs     The costs.
	 * @param decisions The first decisions; then, to wait.
	 * @return The replay.
	 */
	private static TradeReplay play(BarSequence bars, TradingCosts costs, Decision... decisions) {
		TradeReplay replay = play(bars, new int[SIZE], costs, decisions);
		return replay;
	}

	/**
	 * Plays a series to its end.
	 *
	 * @param bars      The bars.
	 * @param nights    The nights that each bar passes.
	 * @param costs     The costs.
	 * @param decisions The first decisions; then, to wait.
	 * @return The replay.
	 */
	private static TradeReplay play(BarSequence bars, int[] nights, TradingCosts costs, Decision... decisions) {
		TradeReplay replay = createReplay(bars, nights, costs);
		for (int step = 0; replay.hasNext(); step++) {
			Decision decision = step < decisions.length ? decisions[step] : WAIT;
			replay.next(decision);
		}
		return replay;
	}

	/**
	 * @param bars   The bars.
	 * @param nights The nights that each bar passes.
	 * @param costs  The costs.
	 * @return A replay from the first bar, with a unit of 1 %.
	 */
	private static TradeReplay createReplay(BarSequence bars, int[] nights, TradingCosts costs) {
		double[] units = new double[SIZE];
		Arrays.fill(units, 0.01);
		TradeReplay replay = new TradeReplay(bars, PERIOD, units, nights, costs, 0);
		return replay;
	}

	/**
	 * @param open  The open.
	 * @param high  The high.
	 * @param low   The low.
	 * @param close The close.
	 * @return The bar.
	 */
	private static double[] bar(double open, double high, double low, double close) {
		double[] bar = { open, high, low, close };
		return bar;
	}

	/**
	 * @param changes The bars written, by their index.
	 * @return The bars, flat at 100 but those written, from the epoch.
	 */
	private static BarSequence createBars(Map<Integer, double[]> changes) {
		long first = Slots.slotOf(0, PERIOD);
		Bars bars = new Bars(PERIOD, first, SIZE);
		double[] flat = bar(100, 100, 100, 100);
		for (int i = 0; i < SIZE; i++) {
			double[] bar = changes.getOrDefault(i, flat);
			long time = Slots.timeOf(first + i, PERIOD);
			bars.set(time, bar[0], bar[1], bar[2], bar[3]);
		}
		BarSequence sequence = new BarSequence(bars);
		return sequence;
	}

	/**
	 * Checks a number.
	 *
	 * @param title    What is checked.
	 * @param result   The result.
	 * @param expected The number expected.
	 */
	private static void number(String title, double result, double expected) {
		boolean ok = Math.abs(result - expected) < 1e-9;
		Check.report(ok, title, String.valueOf(result), String.valueOf(expected));
	}
}
