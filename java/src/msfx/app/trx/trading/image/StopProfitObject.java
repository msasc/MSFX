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
package msfx.app.trx.trading.image;

import msfx.lib.app.Text;

/**
 * The stop profit of the position, a level.
 *
 * @author Miquel Sas
 */
public class StopProfitObject extends PositionObject {

	/**
	 * @param name The name shown.
	 */
	public StopProfitObject(Text name) {
		super(name);
	}

	/**
	 * @param position The position.
	 * @return The price of its stop profit.
	 */
	@Override
	protected double getPrice(ImagePosition position) {
		return position.stopProfit();
	}
}
