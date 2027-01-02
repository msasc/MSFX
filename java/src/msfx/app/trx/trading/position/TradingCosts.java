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

/**
 * The costs of trading an instrument, as prices, already multiplied.
 *
 * @param point      The price of a point.
 * @param spread     Paid whole at the entry, in the price filled.
 * @param slippage   Paid at the entry, at a close by whoever decides and at a
 *                   stop loss, in the price filled; never at a stop profit.
 * @param swapLong   Paid by a long for each night.
 * @param swapShort  Paid by a short for each night.
 * @param commission Paid at the entry and at any exit, apart from the price
 *                   filled.
 *
 * @author Miquel Sas
 */
public record TradingCosts(double point, double spread, double slippage, double swapLong, double swapShort,
		double commission) {

	/**
	 * @param side The side of a position.
	 * @return What it pays for each night.
	 */
	double getSwap(Side side) {
		double swap = switch (side) {
		case LONG:
			yield swapLong;
		case SHORT:
			yield swapShort;
		};
		return swap;
	}
}
