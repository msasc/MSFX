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
 * The side of a position. Its sign lets each formula of the rules be written
 * once for both.
 *
 * @author Miquel Sas
 */
public enum Side {
	/**
	 * Bought: it wins when the price goes up.
	 */
	LONG(1),
	/**
	 * Sold: it wins when the price goes down.
	 */
	SHORT(-1);

	/**
	 * The sign.
	 */
	private final int sign;

	/**
	 * @param sign The sign.
	 */
	private Side(int sign) {
		this.sign = sign;
	}

	/**
	 * @return The sign, 1 long and -1 short.
	 */
	public int getSign() {
		return sign;
	}
}
