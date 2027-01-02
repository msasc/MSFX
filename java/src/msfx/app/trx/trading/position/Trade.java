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

import java.util.List;

/**
 * The record of a trade. The entry is at the open of its bar, the exit somewhere
 * within its own. The prices of the entry and the exit have the spread and the
 * slippage in them; the swap and the commission are charged apart.
 *
 * @param side       The side.
 * @param entryIndex The bar of the entry.
 * @param entryTime  Its start, in milliseconds since the epoch.
 * @param entryPrice The price filled.
 * @param stopLoss   The price of the stop loss at the entry.
 * @param stopProfit The price of the stop profit at the entry.
 * @param changes    The changes of the orders, in their order.
 * @param exitIndex  The bar of the exit.
 * @param exitTime   Its start, in milliseconds since the epoch.
 * @param exitPrice  The price filled.
 * @param reason     How it ended.
 * @param spread     The spread paid, in points.
 * @param slippage   The slippage paid, in points.
 * @param swap       The swap paid, in points.
 * @param commission The commission paid, in points, that of the entry and that of
 *                   the exit.
 * @param points     The result in points, less every cost.
 * @param percent    The result as a percentage of the price of the entry.
 *
 * @author Miquel Sas
 */
public record Trade(Side side, int entryIndex, long entryTime, double entryPrice, double stopLoss, double stopProfit,
		List<OrdersChange> changes, int exitIndex, long exitTime, double exitPrice, EndReason reason, double spread,
		double slippage, double swap, double commission, double points, double percent) {

	/**
	 * @return The bars it lasted, that of the entry and that of the exit included.
	 */
	public int getBars() {
		int bars = exitIndex - entryIndex + 1;
		return bars;
	}
}
