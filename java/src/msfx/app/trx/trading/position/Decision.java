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
 * What is decided at the close of a bar, by a person or a rule, and executed from
 * the open of the next one. Out, to wait or to open; in a position, to wait,
 * which is to hold it, to close it or to move its orders.
 *
 * @author Miquel Sas
 */
public sealed interface Decision {

	/**
	 * To do nothing.
	 */
	record Wait() implements Decision {
	}

	/**
	 * To open a position with its orders at the prices seen on the image. It is not
	 * opened if the next open is beyond one of them: the scenario was discarded, or
	 * fulfilled, before the entry.
	 *
	 * @param side       The side.
	 * @param stopLoss   The price of the stop loss.
	 * @param stopProfit The price of the stop profit.
	 */
	record Open(Side side, double stopLoss, double stopProfit) implements Decision {
	}

	/**
	 * To open a position with its orders measured from the price of the entry, as
	 * the simulator of Python does.
	 *
	 * @param side       The side.
	 * @param stopLoss   The distance of the stop loss, in units.
	 * @param stopProfit The distance of the stop profit, in units.
	 */
	record OpenAtDistances(Side side, double stopLoss, double stopProfit) implements Decision {
	}

	/**
	 * To close the position.
	 */
	record Close() implements Decision {
	}

	/**
	 * To move the orders of the position: the stop loss only towards the price, the
	 * stop profit freely. An order that does not move keeps its price.
	 *
	 * @param stopLoss   The price of the stop loss.
	 * @param stopProfit The price of the stop profit.
	 */
	record Move(double stopLoss, double stopProfit) implements Decision {
	}
}
