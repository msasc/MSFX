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

/**
 * The position that an image shows, as whoever asks for the image gives it: the
 * view where a person trades, and later the training. All are prices.
 *
 * @param entryIndex The bar of the entry, in the series.
 * @param entry      The price of the entry.
 * @param stopLoss   The price of the stop loss.
 * @param stopProfit The price of the stop profit.
 *
 * @author Miquel Sas
 */
public record ImagePosition(int entryIndex, double entry, double stopLoss, double stopProfit) {
}
