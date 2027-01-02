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

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import msfx.app.trx.trading.MonkeyTrader;
import msfx.app.trx.trading.PracticeSession;
import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.EndReason;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.app.trx.trading.position.TradingCosts;
import msfx.lib.trade.market.BarSequence;
import msfx.lib.trade.market.Bars;
import msfx.lib.trade.market.Slots;
import test.claude.Check;

/**
 * Tests the trader that decides at random over prices at random, without JavaFX
 * and without the database: when it opens, where its orders are, how long it
 * holds and how long it waits.
 *
 * @author Miquel Sas
 */
public class TestMonkeyTrader {

	/**
	 * The period of the bars, an hour.
	 */
	private static final long PERIOD = 3600000;
	/**
	 * The bars of the series.
	 */
	private static final int SIZE = 60000;
	/**
	 * The bar where the sessions start.
	 */
	private static final int START = 10;
	/**
	 * The unit of every bar.
	 */
	private static final double UNIT = 0.005;
	/**
	 * The distance of the stop loss, in units, other than the usual one.
	 */
	private static final double STOP_LOSS = 1.5;
	/**
	 * The distance of the stop profit, in units, other than the usual one.
	 */
	private static final double STOP_PROFIT = 2.5;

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
		Check.start("Monkey trader");
		BarSequence bars = createBars();
		testSession(bars);
		testWait(bars, 0);
		testWait(bars, 0.5);
		testWait(bars, 3.5);
		testSeeds(bars);
		testNotOpened();
	}

	/**
	 * A whole session: each rule in each of its trades.
	 *
	 * @param bars The bars.
	 */
	private static void testSession(BarSequence bars) {
		Check.section("A session");
		PracticeSession session = play(bars, 1);
		List<Trade> trades = session.getTrades();
		List<PracticeSession.Taken> decisions = session.getDecisions();
		int count = trades.size();
		Check.report(count > 200, "Enough trades to judge", String.valueOf(count), "more than 200");
		Check.equal("The first decision, at the first close", String.valueOf(decisions.get(0).index()),
				String.valueOf(START));

		boolean onlyOpens = true;
		boolean atUnits = true;
		for (PracticeSession.Taken taken : decisions) {
			onlyOpens &= taken.decision() instanceof Decision.Open;
			if (taken.decision() instanceof Decision.Open open) {
				double close = bars.getClose(taken.index());
				int sign = open.side().getSign();
				double loss = close * (1 - sign * STOP_LOSS * UNIT);
				double profit = close * (1 + sign * STOP_PROFIT * UNIT);
				atUnits &= Math.abs(open.stopLoss() - loss) < 1e-12 && Math.abs(open.stopProfit() - profit) < 1e-12;
			}
		}
		Check.report(onlyOpens, "It only opens, never closes nor moves", String.valueOf(onlyOpens), "true");
		Check.report(atUnits, "The orders at the units given, from the close", String.valueOf(atUnits), "true");

		boolean byOrders = true;
		boolean inRange = true;
		boolean none = false;
		double waited = 0;
		double held = 0;
		int longs = 0;
		for (int i = 0; i < count; i++) {
			Trade trade = trades.get(i);
			EndReason reason = trade.reason();
			byOrders &= reason == EndReason.STOP_LOSS || reason == EndReason.STOP_PROFIT;
			longs += trade.side() == Side.LONG ? 1 : 0;
			if (i == count - 1) {
				break;
			}
			// The bar of the next entry, without waiting, is the one after the exit.
			int wait = trades.get(i + 1).entryIndex() - trade.exitIndex() - 1;
			inRange &= wait >= 0 && wait <= 2 * trade.getBars();
			none |= wait == 0;
			waited += wait;
			held += trade.getBars();
		}
		Check.report(byOrders, "Every trade ended by an order", String.valueOf(byOrders), "true");
		Check.report(inRange, "It waits from none to twice the bars of the trade", String.valueOf(inRange), "true");
		Check.report(none, "Sometimes it does not wait", String.valueOf(none), "true");
		double ratio = waited / held;
		Check.report(ratio > 0.85 && ratio < 1.15, "On average, as long as it held", String.valueOf(ratio), "near 1");
		double share = (double) longs / count;
		Check.report(share > 0.4 && share < 0.6, "As many longs as shorts", String.valueOf(share), "near 0.5");
	}

	/**
	 * The wait with another factor: never beyond it, and half of it on average.
	 *
	 * @param bars       The bars.
	 * @param waitFactor The longest wait, in times the bars of the trade.
	 */
	private static void testWait(BarSequence bars, double waitFactor) {
		StringBuilder section = new StringBuilder();
		section.append("A wait of up to ");
		section.append(waitFactor);
		section.append(" times the trade");
		Check.section(section.toString());
		PracticeSession session = play(bars, waitFactor, 1);
		List<Trade> trades = session.getTrades();
		boolean inRange = true;
		double waited = 0;
		double held = 0;
		for (int i = 0; i < trades.size() - 1; i++) {
			Trade trade = trades.get(i);
			int wait = trades.get(i + 1).entryIndex() - trade.exitIndex() - 1;
			long most = Math.round(waitFactor * trade.getBars());
			inRange &= wait >= 0 && wait <= most;
			waited += wait;
			held += trade.getBars();
		}
		Check.report(inRange, "Never beyond the factor", String.valueOf(inRange), "true");
		double ratio = waited / held;
		double expected = waitFactor / 2;
		boolean near = Math.abs(ratio - expected) <= 0.15 * expected;
		Check.report(near, "Half the factor on average", String.valueOf(ratio), String.valueOf(expected));
	}

	/**
	 * The same seed does the same, and another seed something else.
	 *
	 * @param bars The bars.
	 */
	private static void testSeeds(BarSequence bars) {
		Check.section("Seeds");
		List<Trade> one = play(bars, 5).getTrades();
		boolean same = one.equals(play(bars, 5).getTrades());
		Check.report(same, "The same seed", String.valueOf(same), "true");
		boolean other = !one.equals(play(bars, 6).getTrades());
		Check.report(other, "Another seed", String.valueOf(other), "true");
		Check.Action none = () -> new MonkeyTrader(null, 0, 4, MonkeyTrader.WAIT_FACTOR, 1);
		Check.error("An order without distance", IllegalArgumentException.class, none);
		Check.Action negative = () -> new MonkeyTrader(null, 2, 4, -1, 1);
		Check.error("A negative wait", IllegalArgumentException.class, negative);
	}

	/**
	 * A position not opened, because the bar opens beyond its orders, is tried again
	 * at the next close.
	 */
	private static void testNotOpened() {
		Check.section("Not opened");
		int size = 20;
		long first = Slots.slotOf(0, PERIOD);
		Bars all = new Bars(PERIOD, first, size);
		for (int i = 0; i < size; i++) {
			// It opens beyond the orders of a long and of a short, and comes back.
			double open = i == START + 1 ? 110 : 100;
			long time = Slots.timeOf(first + i, PERIOD);
			all.set(time, open, open, 100, 100);
		}
		PracticeSession session = createSession(new BarSequence(all));
		MonkeyTrader monkey = new MonkeyTrader(session, STOP_LOSS, STOP_PROFIT, MonkeyTrader.WAIT_FACTOR, 1);
		Check.equal("Nothing advanced at the start", String.valueOf(session.getProgress()), "0.0");
		monkey.next();
		double advanced = 1.0 / (size - 1 - START);
		Check.equal("Advanced one bar", String.valueOf(session.getProgress()), String.valueOf(advanced));
		boolean out = session.getPosition() == null && session.getTrades().isEmpty();
		Check.report(out, "Out after it", String.valueOf(out), "true");
		monkey.next();
		boolean in = session.getPosition() != null;
		Check.report(in, "In after the next bar", String.valueOf(in), "true");
	}

	/**
	 * Lets a monkey play a whole session, with the wait proposed.
	 *
	 * @param bars The bars.
	 * @param seed Its seed.
	 * @return The session, ended.
	 */
	private static PracticeSession play(BarSequence bars, long seed) {
		return play(bars, MonkeyTrader.WAIT_FACTOR, seed);
	}

	/**
	 * Lets a monkey play a whole session.
	 *
	 * @param bars       The bars.
	 * @param waitFactor Its longest wait, in times the bars of the trade.
	 * @param seed       Its seed.
	 * @return The session, ended.
	 */
	private static PracticeSession play(BarSequence bars, double waitFactor, long seed) {
		PracticeSession session = createSession(bars);
		MonkeyTrader monkey = new MonkeyTrader(session, STOP_LOSS, STOP_PROFIT, waitFactor, seed);
		while (session.hasNext()) {
			monkey.next();
		}
		return session;
	}

	/**
	 * @param bars The bars.
	 * @return A session over them, to the last one.
	 */
	private static PracticeSession createSession(BarSequence bars) {
		double[] units = new double[bars.size()];
		Arrays.fill(units, UNIT);
		TradingCosts costs = new TradingCosts(0.01, 0.005, 0.005, 0, 0, 0.0035);
		PracticeSession session = new PracticeSession(bars, PERIOD, units, costs, START, bars.size() - 1);
		return session;
	}

	/**
	 * @return Bars at random, always the same, each one opening at the close before.
	 */
	private static BarSequence createBars() {
		Random random = new Random(11);
		long first = Slots.slotOf(0, PERIOD);
		Bars bars = new Bars(PERIOD, first, SIZE);
		double close = 100;
		for (int i = 0; i < SIZE; i++) {
			double open = close;
			close = open * Math.exp(random.nextGaussian() * 0.001);
			double high = Math.max(open, close) * (1 + random.nextDouble() * 0.0005);
			double low = Math.min(open, close) * (1 - random.nextDouble() * 0.0005);
			long time = Slots.timeOf(first + i, PERIOD);
			bars.set(time, open, high, low, close);
		}
		BarSequence sequence = new BarSequence(bars);
		return sequence;
	}
}
