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
package msfx.app.trx.action.tmp;

/**
 * An instrument of the test server, a row of the table of the instruments. Its
 * code is also the prefix of the names of its files, like EURUSD in
 * EURUSD_M05_BID_20030504_20261211.csv.
 *
 * @param id            The code of the instrument in the application.
 * @param serverKey     The identifier of the instrument on Dukascopy.
 * @param description   The description.
 * @param type          The instrument type, a constant of the provider.
 * @param priceDecimals The number of decimals of the prices.
 * @param pipDecimals   The number of decimals of a pip.
 * @author Miquel Sas
 */
record TestInstrument(String id, String serverKey, String description, String type, int priceDecimals,
		int pipDecimals) {
}
