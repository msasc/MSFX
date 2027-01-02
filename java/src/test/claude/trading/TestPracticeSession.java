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
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;

import msfx.app.trx.chart.Series;
import msfx.app.trx.trading.ImageParameters;
import msfx.app.trx.trading.PlayerDialog;
import msfx.app.trx.trading.PracticeFiles;
import msfx.app.trx.trading.PracticeSession;
import msfx.app.trx.trading.TradingParameters;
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
 * Tests a session of a person who trades, without JavaFX and without the database:
 * the start, the orders suggested and their limits, the results and the files. The
 * bars are flat at 100, with a unit of 1 %, but those written.
 *
 * @author Miquel Sas
 */
public class TestPracticeSession {

	/**
	 * The period of the bars, an hour.
	 */
	private static final long PERIOD = 3600000;
	/**
	 * The bar where the sessions start.
	 */
	private static final int START = 2;
	/**
	 * The last bar that can be played, with more after it.
	 */
	private static final int LAST = 9;
	/**
	 * Costs easy to follow by hand, as prices.
	 */
	private static final TradingCosts COSTS = new TradingCosts(0.1, 0.2, 0.1, 0, 0, 0.05);
	/**
	 * To wait.
	 */
	private static final Decision WAIT = new Decision.Wait();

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
		Check.start("Practice session");
		testStart();
		testSuggested();
		testLimits();
		testResults();
		testEnd();
		testFiles();
	}

	/**
	 * The start is at random among the bars with enough bars ahead.
	 */
	private static void testStart() {
		Check.section("Start");
		Random random = new Random(1);
		int least = Integer.MAX_VALUE;
		int most = 0;
		for (int i = 0; i < 1000; i++) {
			int start = PracticeSession.chooseStart(10, 2520, random);
			least = Math.min(least, start);
			most = Math.max(most, start);
		}
		Check.equal("The first one", String.valueOf(least), "10");
		Check.equal("The last one, with 2500 bars ahead", String.valueOf(most), "20");
		int none = PracticeSession.chooseStart(10, 2509, random);
		Check.equal("Too few bars", String.valueOf(none), "-1");
	}

	/**
	 * The orders suggested, at 2 and 4 units from the last close.
	 */
	private static void testSuggested() {
		Check.section("Orders suggested");
		PracticeSession session = createSession(100);
		Decision.Open bought = session.suggest(Side.LONG);
		number("Long, stop loss", bought.stopLoss(), 98);
		number("Long, stop profit", bought.stopProfit(), 104);
		Decision.Open sold = session.suggest(Side.SHORT);
		number("Short, stop loss", sold.stopLoss(), 102);
		number("Short, stop profit", sold.stopProfit(), 96);
	}

	/**
	 * How far the orders go: a point from the last close at least and, in a position,
	 * the stop loss never away from the price.
	 */
	private static void testLimits() {
		Check.section("Limits of the orders");
		PracticeSession session = createSession(100);
		number("Long, loss above the close", session.limitStopLoss(Side.LONG, 101), 99.9);
		number("Long, loss far", session.limitStopLoss(Side.LONG, 90), 90);
		number("Long, profit below the close", session.limitStopProfit(Side.LONG, 99), 100.1);
		number("Long, profit far", session.limitStopProfit(Side.LONG, 120), 120);
		number("Short, loss below the close", session.limitStopLoss(Side.SHORT, 99), 100.1);
		number("Short, profit above the close", session.limitStopProfit(Side.SHORT, 101), 99.9);

		session.next(session.suggest(Side.LONG));
		number("In a long, loss away", session.limitStopLoss(Side.LONG, 97), 98);
		number("In a long, loss towards the price", session.limitStopLoss(Side.LONG, 99), 99);
		number("In a long, profit nearer", session.limitStopProfit(Side.LONG, 102), 102);
		// What the limits give is always accepted.
		double loss = session.limitStopLoss(Side.LONG, 150);
		double profit = session.limitStopProfit(Side.LONG, 50);
		session.next(new Decision.Move(loss, profit));
		number("The loss moved", session.getPosition().getStopLoss(), 99.9);

		session = createSession(100);
		session.next(session.suggest(Side.SHORT));
		number("In a short, loss away", session.limitStopLoss(Side.SHORT, 103), 102);
		number("In a short, loss towards the price", session.limitStopLoss(Side.SHORT, 101), 101);
	}

	/**
	 * The result told beside an order is that of the trade when it is executed.
	 */
	private static void testResults() {
		Check.section("Results");
		PracticeSession session = createSession(97);
		double wanted = session.estimate(Side.LONG, 98, true);
		number("Estimate before the entry", wanted, 100 * (98 - 100.3 - 0.1 - 0.1) / 100.3);
		session.next(session.suggest(Side.LONG));
		double loss = session.estimate(Side.LONG, 98, true);
		double profit = session.estimate(Side.LONG, 104, false);
		number("Estimate of the loss, as before the entry", loss, wanted);
		number("Estimate of the profit", profit, 100 * (104 - 100.3 - 0.1) / 100.3);
		number("Total with the position open", session.getTotal(), session.getOpenTrade().percent());
		number("The trades ended, none yet", session.getEnded(), 0);
		number("Distance to the stop loss", session.getDistance(98), 2);
		number("Distance to the stop profit", session.getDistance(104), 4);
		Trade ended = session.next(WAIT);
		Check.equal("Ended by", ended.reason().name(), EndReason.STOP_LOSS.name());
		number("The result estimated", ended.percent(), loss);
		number("Total", session.getTotal(), loss);
		number("The trades ended", session.getEnded(), loss);
		session.next(session.suggest(Side.SHORT));
		session.next(session.suggest(Side.SHORT));
		double open = session.getOpenTrade().percent();
		number("The trades ended, without the one open", session.getEnded(), loss);
		number("Both together", session.getTotal(), loss + open);
		Check.equal("Trades", String.valueOf(session.getTrades().size()), "1");
		Check.equal("Won", String.valueOf(session.getWon()), "0");

		session = createSession(105);
		session.next(session.suggest(Side.LONG));
		ended = session.next(WAIT);
		Check.equal("Ended by", ended.reason().name(), EndReason.STOP_PROFIT.name());
		Check.equal("Won", String.valueOf(session.getWon()), "1");
	}

	/**
	 * The session ends at its last bar, with more after it. Waiting is not a decision
	 * to keep.
	 */
	private static void testEnd() {
		Check.section("End");
		PracticeSession session = createSession(100);
		while (session.hasNext()) {
			session.next(WAIT);
		}
		Check.equal("Last bar", String.valueOf(session.getIndex()), String.valueOf(LAST));
		Check.equal("Bars played", String.valueOf(session.getPlayed()), String.valueOf(LAST - START));
		Check.equal("All the bars played", String.valueOf(session.getProgress()), "1.0");
		Check.equal("Decisions", String.valueOf(session.getDecisions().size()), "0");
		PracticeSession over = session;
		Check.Action after = () -> over.next(WAIT);
		Check.error("After the last bar", IllegalStateException.class, after);
	}

	/**
	 * The files, with a trade ended, one not opened and one open.
	 */
	private static void testFiles() {
		Check.section("Files");
		PracticeSession session = createSession(97);
		session.next(session.suggest(Side.LONG));
		session.next(WAIT);
		// The next bar opens beyond the stop profit.
		session.next(session.suggest(Side.LONG));
		session.next(session.suggest(Side.SHORT));
		session.next(new Decision.Move(101, 96));
		try {
			File runs = Files.createTempDirectory("msfx-practice").toFile();
			Series series = new Series("TD", "", "EURUSD", "", "H01", "", "");
			PlayerDialog.Choice choice = new PlayerDialog.Choice(series, ImageParameters.PROPOSED);
			TradingParameters parameters = new TradingParameters("TD", "EURUSD", 2, 1, 0, 0, 0.5, 0.1);
			PracticeFiles files = new PracticeFiles(runs, "person", null, choice, parameters, new BigDecimal(2),
					new BigDecimal(4));
			files.write(session, false);
			files.write(session, true);
			File folder = files.getFolder();
			boolean named = folder.getName().endsWith("-person-TD-EURUSD-H01");
			Check.report(named, "Folder", folder.getName(), "...-person-TD-EURUSD-H01");
			String[] names = folder.list();
			Arrays.sort(names);
			Check.equal("Its files", String.join(" ", names), "decisions.json settings.json trades-training-person.json");
			String settings = read(folder, "settings.json");
			contains(settings, "\"ended\":true");
			contains(settings, "\"commission\":0.5");
			contains(settings, "\"bars\":610");
			contains(settings, "\"period\":89,\"smoothing\":55");
			contains(settings, "\"period\":377,\"smoothing\":1");
			String decisions = read(folder, "decisions.json");
			Check.equal("Decisions", String.valueOf(count(decisions, "\"decision\":")), "4");
			Check.equal("Not executed", String.valueOf(count(decisions, "\"executed\":false")), "1");
			String trades = read(folder, "trades-training-person.json");
			contains(trades, "\"rule\":\"person\"");
			contains(trades, "\"reason\":\"stop_loss\"");
			contains(trades, "\"reason\":\"open\"");
			Check.equal("Changes of the orders", String.valueOf(count(trades, "\"stopLoss\":101")), "1");
			for (String name : names) {
				Files.delete(new File(folder, name).toPath());
			}
			Files.delete(folder.toPath());
			Files.delete(runs.toPath());
		} catch (IOException exc) {
			Check.report(false, "Writing the files", exc.toString(), "no error");
		}
	}

	/**
	 * @param folder The folder.
	 * @param name   The name of a file.
	 * @return Its text, without spaces.
	 * @throws IOException If it can not be read.
	 */
	private static String read(File folder, String name) throws IOException {
		File file = new File(folder, name);
		String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
		return text.replaceAll("\\s", "");
	}

	/**
	 * @param text A text.
	 * @param part What it has to contain.
	 */
	private static void contains(String text, String part) {
		boolean found = text.contains(part);
		Check.report(found, part, found ? part : text, part);
	}

	/**
	 * @param text A text.
	 * @param part A part.
	 * @return How many times it is in the text.
	 */
	private static int count(String text, String part) {
		int count = 0;
		int index = text.indexOf(part);
		while (index >= 0) {
			count++;
			index = text.indexOf(part, index + 1);
		}
		return count;
	}

	/**
	 * @param title    What is checked.
	 * @param value    The number.
	 * @param expected The one expected.
	 */
	private static void number(String title, double value, double expected) {
		boolean ok = Math.abs(value - expected) < 1e-9;
		Check.report(ok, title, String.valueOf(value), String.valueOf(expected));
	}

	/**
	 * Creates a session over bars flat at 100, where the second one after the start
	 * reaches a price and comes back, and the third one opens at 105.
	 *
	 * @param reached The price.
	 * @return The session.
	 */
	private static PracticeSession createSession(double reached) {
		int size = LAST + 4;
		long first = Slots.slotOf(0, PERIOD);
		Bars bars = new Bars(PERIOD, first, size);
		for (int i = 0; i < size; i++) {
			double other = i == START + 2 ? reached : 100;
			double open = i == START + 3 ? 105 : 100;
			long time = Slots.timeOf(first + i, PERIOD);
			bars.set(time, open, Math.max(open, other), Math.min(100, other), 100);
		}
		BarSequence sequence = new BarSequence(bars);
		double[] units = new double[size];
		Arrays.fill(units, 0.01);
		PracticeSession session = new PracticeSession(sequence, PERIOD, units, COSTS, START, LAST);
		return session;
	}
}
