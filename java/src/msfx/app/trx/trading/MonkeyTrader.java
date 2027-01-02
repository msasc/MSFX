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

import java.util.Random;

import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;

/**
 * A trader without any judgement, the monkey, to see what luck and the costs give
 * by themselves. Out, it opens a long or a short at random, with its orders at
 * the units it was given, like those suggested to a person, and holds it until
 * one of the two ends it. Then it waits, at random too, from no bar to those of
 * the trade by a factor, so on average half the factor by what it lasted, and
 * starts again. With the same seed it does the same.
 *
 * @author Miquel Sas
 */
public final class MonkeyTrader {

	/**
	 * The factor of the longest wait proposed: on average, it waits as long as the
	 * trade lasted.
	 */
	public static final double WAIT_FACTOR = 2;

	/**
	 * The session where it trades.
	 */
	private final PracticeSession session;
	/**
	 * The distance of the stop loss, in units.
	 */
	private final double stopLoss;
	/**
	 * The distance of the stop profit, in units.
	 */
	private final double stopProfit;
	/**
	 * The longest wait after a trade, in times the bars of the trade.
	 */
	private final double waitFactor;
	/**
	 * The random numbers.
	 */
	private final Random random;
	/**
	 * The bars it still waits.
	 */
	private int waiting;

	/**
	 * @param session    The session, out.
	 * @param stopLoss   The distance of the stop loss, in units.
	 * @param stopProfit The distance of the stop profit, in units.
	 * @param waitFactor The longest wait after a trade, in times the bars of the
	 *                   trade, zero to never wait.
	 * @param seed       The seed of the random numbers.
	 */
	public MonkeyTrader(PracticeSession session, double stopLoss, double stopProfit, double waitFactor, long seed) {
		if (!(stopLoss > 0 && stopProfit > 0)) {
			throw new IllegalArgumentException("The distances of the orders must be positive");
		}
		if (!(waitFactor >= 0)) {
			throw new IllegalArgumentException("The factor of the wait can not be negative");
		}
		this.session = session;
		this.stopLoss = stopLoss;
		this.stopProfit = stopProfit;
		this.waitFactor = waitFactor;
		random = new Random(seed);
	}

	/**
	 * Decides and plays the next bar. A position that could not be opened, because
	 * the bar opened beyond one of its orders, is decided again at its close.
	 *
	 * @return The trade that ended in the bar, or null.
	 */
	public Trade next() {
		Decision decision = decide();
		Trade ended = session.next(decision);
		if (ended != null) {
			int most = (int) Math.round(waitFactor * ended.getBars());
			waiting = random.nextInt(most + 1);
		}
		return ended;
	}

	/**
	 * @return What it does at the last close.
	 */
	private Decision decide() {
		if (session.getPosition() != null) {
			Decision hold = new Decision.Wait();
			return hold;
		}
		if (waiting > 0) {
			waiting--;
			Decision wait = new Decision.Wait();
			return wait;
		}
		Side side = random.nextBoolean() ? Side.LONG : Side.SHORT;
		Decision open = session.suggest(side, stopLoss, stopProfit);
		return open;
	}
}
