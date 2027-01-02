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
package msfx.app.trx.trading.position;

import java.util.ArrayList;
import java.util.List;

import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;

/**
 * Replays the bars of a series for who decides at each close, with one position
 * at most, by the rules of docs/trading-agent.md, section 4. They are those of
 * the simulator in Python, <code>msfx.trading.simulator</code>, which replays
 * many episodes at once for the agent: a change in one has to be made in the
 * other, and the tests of both hold the same cases (ADR 0045).
 * <ul>
 * <li>An entry, only from out, and a close are filled at the open of the next
 * bar, with the slippage against; the entry pays the spread too.</li>
 * <li>The two orders work from the entry: its bar can already end the
 * trade.</li>
 * <li>The stop loss is executed when the price reaches it, at its price with the
 * slippage; if the bar opens beyond it, at that open with the slippage.</li>
 * <li>The stop profit needs the price to go through it, and is filled at its
 * price without slippage; if the bar opens beyond it, at that open, which is
 * better.</li>
 * <li>If a bar reaches both orders, the stop loss is taken as the first.</li>
 * <li>A position held through a night pays the swap.</li>
 * <li>The entry and the exit pay a commission each, apart from the price
 * filled.</li>
 * <li>The orders can be moved during the position, the stop loss only towards the
 * price. They work from the open of the next bar. Only here, until the agent
 * moves them.</li>
 * </ul>
 *
 * @author Miquel Sas
 */
public final class TradeReplay {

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
	 * The nights that each bar passes.
	 */
	private final int[] nights;
	/**
	 * The costs.
	 */
	private final TradingCosts costs;
	/**
	 * The trades ended.
	 */
	private final List<Trade> trades = new ArrayList<>();
	/**
	 * The last bar closed.
	 */
	private int index;
	/**
	 * The position, or null when out.
	 */
	private Position position;

	/**
	 * Creates the replay, out.
	 *
	 * @param bars   The bars.
	 * @param period The period of the bars, in milliseconds.
	 * @param units  The unit of each bar, as a fraction of the price.
	 * @param nights The nights that each bar passes (see {@link TradingNights}).
	 * @param costs  The costs.
	 * @param start  The first bar closed, that of the first decision.
	 * @throws IllegalArgumentException If there is no such bar, or the units or the
	 *                                  nights are not those of the bars.
	 */
	public TradeReplay(BarSequence bars, long period, double[] units, int[] nights, TradingCosts costs, int start) {
		int size = bars.size();
		if (units.length != size || nights.length != size) {
			throw new IllegalArgumentException("A unit and the nights are needed for each bar");
		}
		if (start < 0 || start >= size) {
			throw new IllegalArgumentException("The start is not one of the bars");
		}
		this.bars = bars;
		this.period = period;
		this.units = units;
		this.nights = nights;
		this.costs = costs;
		this.index = start;
	}

	/**
	 * @return The last bar closed.
	 */
	public int getIndex() {
		return index;
	}

	/**
	 * @return Whether there are more bars.
	 */
	public boolean hasNext() {
		return index + 1 < bars.size();
	}

	/**
	 * @return The position, or null when out.
	 */
	public Position getPosition() {
		return position;
	}

	/**
	 * @return The trades ended, in their order.
	 */
	public List<Trade> getTrades() {
		return trades;
	}

	/**
	 * Values the position at the last close, as if it were closed there, with the
	 * slippage and the commission of closing it. The position goes on.
	 *
	 * @return The trade so far, or null when out.
	 */
	public Trade getOpenTrade() {
		if (position == null) {
			return null;
		}
		double close = bars.getClose(index);
		double price = close - position.side().getSign() * costs.slippage();
		Trade trade = createTrade(index, price, EndReason.OPEN);
		return trade;
	}

	/**
	 * Takes the decision of the last close and replays the next bar.
	 *
	 * @param decision The decision.
	 * @return The trade that ended in the bar, or null. After a decision to open,
	 *         null and no position say that it was not opened.
	 * @throws IllegalStateException    If there are no more bars.
	 * @throws IllegalArgumentException If the decision is not one that the situation
	 *                                  offers, or an order is not at its side or can
	 *                                  not be moved there. Nothing changes then.
	 */
	public Trade next(Decision decision) {
		if (!hasNext()) {
			throw new IllegalStateException("There are no more bars");
		}
		int bar = index + 1;
		Trade ended = switch (decision) {
		case Decision.Wait wait:
			yield hold(bar);
		case Decision.Open open:
			yield open(bar, open);
		case Decision.OpenAtDistances open:
			yield openAtDistances(bar, open);
		case Decision.Close close:
			yield close(bar);
		case Decision.Move move:
			yield move(bar, move);
		};
		index = bar;
		return ended;
	}

	/**
	 * Goes on with the position, if there is one.
	 *
	 * @param bar The next bar.
	 * @return The trade if it ends, or null.
	 */
	private Trade hold(int bar) {
		if (position == null) {
			return null;
		}
		paySwap(bar);
		Trade ended = execute(bar);
		return ended;
	}

	/**
	 * Opens a position with its orders at prices, unless the bar opens beyond one
	 * of them.
	 *
	 * @param bar      The next bar.
	 * @param decision The decision.
	 * @return The trade if its first bar ends it, or null.
	 */
	private Trade open(int bar, Decision.Open decision) {
		checkOut();
		Side side = decision.side();
		double stopLoss = decision.stopLoss();
		double stopProfit = decision.stopProfit();
		checkSides(side, stopLoss, stopProfit);
		int sign = side.getSign();
		double open = bars.getOpen(bar);
		double entry = getEntryPrice(bar, side);
		boolean discarded = sign * (open - stopLoss) <= 0;
		boolean fulfilled = sign * (entry - stopProfit) >= 0;
		if (discarded || fulfilled) {
			return null;
		}
		position = new Position(side, bar, entry, stopLoss, stopProfit, List.of(), 0);
		Trade ended = execute(bar);
		return ended;
	}

	/**
	 * Opens a position with its orders at distances from the entry.
	 *
	 * @param bar      The next bar.
	 * @param decision The decision.
	 * @return The trade if its first bar ends it, or null.
	 */
	private Trade openAtDistances(int bar, Decision.OpenAtDistances decision) {
		checkOut();
		double unit = units[index];
		boolean valid = decision.stopLoss() > 0 && decision.stopProfit() > 0;
		if (!valid || Double.isNaN(unit)) {
			throw new IllegalArgumentException("The distances must be positive, and the unit known");
		}
		Side side = decision.side();
		int sign = side.getSign();
		double entry = getEntryPrice(bar, side);
		double stopLoss = entry * (1 - sign * decision.stopLoss() * unit);
		double stopProfit = entry * (1 + sign * decision.stopProfit() * unit);
		position = new Position(side, bar, entry, stopLoss, stopProfit, List.of(), 0);
		Trade ended = execute(bar);
		return ended;
	}

	/**
	 * Closes the position at the open.
	 *
	 * @param bar The next bar.
	 * @return The trade.
	 */
	private Trade close(int bar) {
		checkIn();
		paySwap(bar);
		double price = bars.getOpen(bar) - position.side().getSign() * costs.slippage();
		Trade ended = end(bar, price, EndReason.CLOSED);
		return ended;
	}

	/**
	 * Moves the orders, which work from the open.
	 *
	 * @param bar      The next bar.
	 * @param decision The decision.
	 * @return The trade if it ends, or null.
	 */
	private Trade move(int bar, Decision.Move decision) {
		checkIn();
		Side side = position.side();
		double stopLoss = decision.stopLoss();
		double stopProfit = decision.stopProfit();
		checkSides(side, stopLoss, stopProfit);
		double advance = side.getSign() * (stopLoss - position.getStopLoss());
		if (advance < 0) {
			throw new IllegalArgumentException("The stop loss only moves towards the price");
		}
		boolean moved = advance > 0 || stopProfit != position.getStopProfit();
		if (moved) {
			long time = getTime(bar);
			OrdersChange change = new OrdersChange(bar, time, stopLoss, stopProfit);
			position = position.addChange(change);
		}
		Trade ended = hold(bar);
		return ended;
	}

	/**
	 * @throws IllegalArgumentException If there is a position.
	 */
	private void checkOut() {
		if (position != null) {
			throw new IllegalArgumentException("Only from out can a position be opened");
		}
	}

	/**
	 * @throws IllegalArgumentException If there is no position.
	 */
	private void checkIn() {
		if (position == null) {
			throw new IllegalArgumentException("There is no position");
		}
	}

	/**
	 * Checks that the orders are at their side of the last close.
	 *
	 * @param side       The side of the position.
	 * @param stopLoss   The price of the stop loss.
	 * @param stopProfit The price of the stop profit.
	 * @throws IllegalArgumentException If one is not.
	 */
	private void checkSides(Side side, double stopLoss, double stopProfit) {
		int sign = side.getSign();
		double close = bars.getClose(index);
		boolean loses = sign * (close - stopLoss) > 0;
		boolean wins = sign * (stopProfit - close) > 0;
		if (!loses || !wins) {
			throw new IllegalArgumentException("An order is not at its side of the last close");
		}
	}

	/**
	 * @param bar  The bar of the entry.
	 * @param side The side.
	 * @return The price filled, its open with the spread and the slippage against.
	 */
	private double getEntryPrice(int bar, Side side) {
		double open = bars.getOpen(bar);
		double entry = open + side.getSign() * (costs.spread() + costs.slippage());
		return entry;
	}

	/**
	 * @param bar A bar.
	 * @return Its start, in milliseconds since the epoch.
	 */
	private long getTime(int bar) {
		long slot = bars.getSlot(bar);
		long time = Slots.timeOf(slot, period);
		return time;
	}

	/**
	 * Charges the nights that a bar passes to the position that comes from the bar
	 * before.
	 *
	 * @param bar The bar.
	 */
	private void paySwap(int bar) {
		double rate = costs.getSwap(position.side());
		double swap = nights[bar] * rate;
		position = position.addSwap(swap);
	}

	/**
	 * Ends the position if the bar reaches one of its orders. In order: the first
	 * that holds is what happens.
	 *
	 * @param bar The bar.
	 * @return The trade, or null if the position goes on.
	 */
	private Trade execute(int bar) {
		Side side = position.side();
		int sign = side.getSign();
		double stopLoss = position.getStopLoss();
		double stopProfit = position.getStopProfit();
		double slippage = sign * costs.slippage();
		double open = bars.getOpen(bar);
		double high = bars.getHigh(bar);
		double low = bars.getLow(bar);
		double worst = side == Side.LONG ? low : high;
		double best = side == Side.LONG ? high : low;
		if (sign * (open - stopLoss) <= 0) {
			return end(bar, open - slippage, EndReason.STOP_LOSS);
		}
		if (sign * (open - stopProfit) > 0) {
			return end(bar, open, EndReason.STOP_PROFIT);
		}
		if (sign * (worst - stopLoss) <= 0) {
			return end(bar, stopLoss - slippage, EndReason.STOP_LOSS);
		}
		if (sign * (best - stopProfit) > 0) {
			return end(bar, stopProfit, EndReason.STOP_PROFIT);
		}
		return null;
	}

	/**
	 * Ends the position and records its trade.
	 *
	 * @param bar    The bar of the exit.
	 * @param price  The price filled.
	 * @param reason How it ended.
	 * @return The trade.
	 */
	private Trade end(int bar, double price, EndReason reason) {
		Trade trade = createTrade(bar, price, reason);
		trades.add(trade);
		position = null;
		return trade;
	}

	/**
	 * Creates the trade of the position.
	 *
	 * @param bar    The bar of the exit.
	 * @param price  The price of the exit.
	 * @param reason How it ended.
	 * @return The trade.
	 */
	private Trade createTrade(int bar, double price, EndReason reason) {
		int sign = position.side().getSign();
		int entryIndex = position.entryIndex();
		long entryTime = getTime(entryIndex);
		long exitTime = getTime(bar);
		double entry = position.entryPrice();
		double swap = position.swap();
		double commission = 2 * costs.commission();
		double result = sign * (price - entry) - swap - commission;
		int slips = reason == EndReason.STOP_PROFIT ? 1 : 2;
		double point = costs.point();
		double slippagePoints = slips * costs.slippage() / point;
		double percent = 100 * result / entry;
		Trade trade = new Trade(position.side(), entryIndex, entryTime, entry, position.stopLoss(),
				position.stopProfit(), position.changes(), bar, exitTime, price, reason, costs.spread() / point,
				slippagePoints, swap / point, commission / point, result / point, percent);
		return trade;
	}
}
