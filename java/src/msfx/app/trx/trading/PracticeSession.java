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
import java.util.Random;

import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.Position;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.app.trx.trading.position.TradeReplay;
import msfx.app.trx.trading.position.TradingCosts;
import msfx.app.trx.trading.position.TradingNights;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * A session of a person who trades in the place of the agent, or of the monkey
 * (see {@link MonkeyTrader}), without JavaFX: the replay of the bars from a start,
 * the decisions taken, where the orders are suggested and how far they can go, and
 * the results. Everything a decision needs is known at the last close.
 *
 * @author Miquel Sas
 */
public final class PracticeSession {

	/**
	 * The bars a session has ahead at least, some hundred days of hourly bars.
	 */
	static final int AHEAD = 2500;
	/**
	 * The distance of the stop loss suggested from the last close, in units.
	 */
	static final int STOP_LOSS = 2;
	/**
	 * The distance of the stop profit suggested from the last close, in units.
	 */
	static final int STOP_PROFIT = 4;

	/**
	 * A decision taken, other than to wait.
	 *
	 * @param index    The bar at whose close it was taken.
	 * @param time     The start of that bar, in milliseconds since the epoch.
	 * @param decision The decision.
	 * @param executed False only if a position was not opened, since the next bar
	 *                 opened beyond one of its orders.
	 */
	public record Taken(int index, long time, Decision decision, boolean executed) {
	}

	/**
	 * The bars.
	 */
	private final BarSequence bars;
	/**
	 * The period of the bars, in milliseconds.
	 */
	private final long period;
	/**
	 * The unit of each bar.
	 */
	private final double[] units;
	/**
	 * The costs.
	 */
	private final TradingCosts costs;
	/**
	 * The replay.
	 */
	private final TradeReplay replay;
	/**
	 * The bar where it starts.
	 */
	private final int start;
	/**
	 * The last bar that can be played.
	 */
	private final int last;
	/**
	 * The decisions taken.
	 */
	private final List<Taken> decisions = new ArrayList<>();

	/**
	 * Creates the session, out.
	 *
	 * @param bars   The bars of the series.
	 * @param period The period of the bars, in milliseconds.
	 * @param units  The unit of each bar.
	 * @param costs  The costs of the instrument.
	 * @param start  The first bar closed, that of the first decision.
	 * @param last   The last bar that can be played.
	 */
	public PracticeSession(BarSequence bars, long period, double[] units, TradingCosts costs, int start, int last) {
		if (last >= bars.size() || start >= last) {
			throw new IllegalArgumentException("A session needs bars to play");
		}
		this.bars = bars;
		this.period = period;
		this.units = units;
		this.costs = costs;
		this.start = start;
		this.last = last;
		int[] nights = TradingNights.compute(bars, period);
		replay = new TradeReplay(bars, period, units, nights, costs, start);
	}

	/**
	 * Chooses the start of a session at random.
	 *
	 * @param first  The first bar that can be the start.
	 * @param last   The last bar that can be played.
	 * @param random The random numbers.
	 * @return The start, with enough bars ahead, or -1 if there are too few bars.
	 */
	public static int chooseStart(int first, int last, Random random) {
		int starts = last - AHEAD - first + 1;
		if (starts < 1) {
			return -1;
		}
		int start = first + random.nextInt(starts);
		return start;
	}

	/**
	 * @return The last bar closed.
	 */
	public int getIndex() {
		return replay.getIndex();
	}

	/**
	 * @return The bars played since the start.
	 */
	public int getPlayed() {
		int played = replay.getIndex() - start;
		return played;
	}

	/**
	 * @return The share of the bars played, from zero at the start to one at the last
	 *         bar that can be played.
	 */
	public double getProgress() {
		double played = getPlayed();
		int all = last - start;
		double progress = played / all;
		return progress;
	}

	/**
	 * @return Whether there are more bars.
	 */
	public boolean hasNext() {
		return replay.getIndex() < last;
	}

	/**
	 * @return The position, or null when out.
	 */
	public Position getPosition() {
		return replay.getPosition();
	}

	/**
	 * @return The position valued at the last close, or null when out.
	 */
	public Trade getOpenTrade() {
		return replay.getOpenTrade();
	}

	/**
	 * @return The trades ended.
	 */
	public List<Trade> getTrades() {
		return replay.getTrades();
	}

	/**
	 * @return The decisions taken.
	 */
	public List<Taken> getDecisions() {
		return decisions;
	}

	/**
	 * @return The start of the first bar closed, in milliseconds since the epoch.
	 */
	public long getFromTime() {
		return getTime(start);
	}

	/**
	 * @return The start of the last bar closed, in milliseconds since the epoch.
	 */
	public long getToTime() {
		return getTime(replay.getIndex());
	}

	/**
	 * @return The last close.
	 */
	public double getLastClose() {
		double close = bars.getClose(replay.getIndex());
		return close;
	}

	/**
	 * @return The trades that won, after costs.
	 */
	public int getWon() {
		int won = 0;
		for (Trade trade : replay.getTrades()) {
			if (trade.points() > 0) {
				won++;
			}
		}
		return won;
	}

	/**
	 * @return The results of the trades ended added up, in percentage, after costs.
	 */
	public double getEnded() {
		double ended = 0;
		for (Trade trade : replay.getTrades()) {
			ended += trade.percent();
		}
		return ended;
	}

	/**
	 * @return The result of the session in percentage, after costs: that of the
	 *         trades ended and that of the position, added up.
	 */
	public double getTotal() {
		double total = getEnded();
		Trade open = replay.getOpenTrade();
		if (open != null) {
			total += open.percent();
		}
		return total;
	}

	/**
	 * Takes a decision and plays the next bar.
	 *
	 * @param decision The decision.
	 * @return The trade that ended in the bar, or null.
	 */
	public Trade next(Decision decision) {
		if (!hasNext()) {
			throw new IllegalStateException("The session has no more bars");
		}
		int index = replay.getIndex();
		Trade ended = replay.next(decision);
		boolean executed = ended != null || replay.getPosition() != null;
		if (!(decision instanceof Decision.Wait)) {
			decisions.add(new Taken(index, getTime(index), decision, executed));
		}
		return ended;
	}

	/**
	 * Suggests a position, with its orders at the usual units from the last close.
	 *
	 * @param side The side.
	 * @return The decision to open it.
	 */
	public Decision.Open suggest(Side side) {
		Decision.Open open = suggest(side, STOP_LOSS, STOP_PROFIT);
		return open;
	}

	/**
	 * Suggests a position, with its orders at some units from the last close. The
	 * unit is the average range of 24 bars over the last 480, a day in H01.
	 *
	 * @param side            The side.
	 * @param stopLossUnits   The distance of the stop loss, in units.
	 * @param stopProfitUnits The distance of the stop profit, in units.
	 * @return The decision to open it.
	 */
	public Decision.Open suggest(Side side, double stopLossUnits, double stopProfitUnits) {
		double unit = units[replay.getIndex()];
		double close = getLastClose();
		int sign = side.getSign();
		double stopLoss = close * (1 - sign * stopLossUnits * unit);
		double stopProfit = close * (1 + sign * stopProfitUnits * unit);
		Decision.Open open = new Decision.Open(side, stopLoss, stopProfit);
		return open;
	}

	/**
	 * Takes a price to the nearest one where the stop loss can be: a point from the
	 * last close at least and, in a position, never farther than it is.
	 *
	 * @param side  The side.
	 * @param price The price wanted.
	 * @return The price.
	 */
	public double limitStopLoss(Side side, double price) {
		int sign = side.getSign();
		double nearest = sign * getLastClose() - costs.point();
		double limited = Math.min(sign * price, nearest);
		Position position = replay.getPosition();
		if (position != null) {
			limited = Math.max(limited, sign * position.getStopLoss());
		}
		return sign * limited;
	}

	/**
	 * Takes a price to the nearest one where the stop profit can be: a point from
	 * the last close at least.
	 *
	 * @param side  The side.
	 * @param price The price wanted.
	 * @return The price.
	 */
	public double limitStopProfit(Side side, double price) {
		int sign = side.getSign();
		double nearest = sign * getLastClose() + costs.point();
		double limited = Math.max(sign * price, nearest);
		return sign * limited;
	}

	/**
	 * @param price The price of an order.
	 * @return How far the price has to move from the last close to reach it, in
	 *         percentage of the last close, never negative.
	 */
	public double getDistance(double price) {
		double close = getLastClose();
		double distance = 100 * Math.abs(price - close) / close;
		return distance;
	}

	/**
	 * Estimates the result if an order ended the position at its price, with the
	 * costs known now and without the nights to come. When out, as if the position
	 * were opened at the last close.
	 *
	 * @param side  The side.
	 * @param price The price of the order.
	 * @param slips Whether it pays the slippage, as the stop loss does.
	 * @return The result, in percentage.
	 */
	public double estimate(Side side, double price, boolean slips) {
		int sign = side.getSign();
		Position position = replay.getPosition();
		double entry;
		double swap;
		if (position != null) {
			entry = position.entryPrice();
			swap = position.swap();
		} else {
			entry = getLastClose() + sign * (costs.spread() + costs.slippage());
			swap = 0;
		}
		double slippage = slips ? costs.slippage() : 0;
		double result = sign * (price - entry) - slippage - swap - 2 * costs.commission();
		double percent = 100 * result / entry;
		return percent;
	}

	/**
	 * @param index A bar.
	 * @return Its start, in milliseconds since the epoch.
	 */
	private long getTime(int index) {
		long time = Slots.timeOf(bars.getSlot(index), period);
		return time;
	}
}
