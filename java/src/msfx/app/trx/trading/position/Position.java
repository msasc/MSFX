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

/**
 * A position open. It does not change: what happens to it gives a new one.
 *
 * @param side       The side.
 * @param entryIndex The bar of the entry, at its open.
 * @param entryPrice The price filled, with the spread and the slippage in it.
 * @param stopLoss   The price of the stop loss at the entry.
 * @param stopProfit The price of the stop profit at the entry.
 * @param changes    The changes of the orders, in their order.
 * @param swap       The swap paid until now, as a price.
 *
 * @author Miquel Sas
 */
public record Position(Side side, int entryIndex, double entryPrice, double stopLoss, double stopProfit,
		List<OrdersChange> changes, double swap) {

	/**
	 * @return The price of the stop loss now.
	 */
	public double getStopLoss() {
		double price = changes.isEmpty() ? stopLoss : changes.getLast().stopLoss();
		return price;
	}

	/**
	 * @return The price of the stop profit now.
	 */
	public double getStopProfit() {
		double price = changes.isEmpty() ? stopProfit : changes.getLast().stopProfit();
		return price;
	}

	/**
	 * @param paid The swap of some nights, as a price.
	 * @return The position once paid.
	 */
	Position addSwap(double paid) {
		double total = swap + paid;
		Position position = new Position(side, entryIndex, entryPrice, stopLoss, stopProfit, changes, total);
		return position;
	}

	/**
	 * @param change A change of its orders.
	 * @return The position with it.
	 */
	Position addChange(OrdersChange change) {
		List<OrdersChange> all = new ArrayList<>(changes);
		all.add(change);
		Position position = new Position(side, entryIndex, entryPrice, stopLoss, stopProfit, all, swap);
		return position;
	}
}
