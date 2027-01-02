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
package msfx.lib.trade.market;

import msfx.lib.trade.md.CatalogProviderTrade;

/**
 * A series of quotes that can be charted: an instrument of a server in a time
 * frame, with the descriptions to show them.
 *
 * @param serverId              The code of the server.
 * @param serverDescription     The description of the server.
 * @param instrumentId          The code of the instrument.
 * @param instrumentDescription The description of the instrument.
 * @param timeFrameId           The code of the time frame.
 * @param timeFrameUnit         The unit of the time frame, one of the units of
 *                              {@link CatalogProviderTrade}, like M or H.
 * @param timeFrameDescription  The description of the time frame.
 * @author Miquel Sas
 */
public record Series(String serverId, String serverDescription, String instrumentId, String instrumentDescription,
		String timeFrameId, String timeFrameUnit, String timeFrameDescription) {

	/**
	 * @return The code of the series in the names of the folders, like
	 *         TD-EURUSD-H01.
	 */
	public String getCode() {
		StringBuilder code = new StringBuilder();
		code.append(serverId);
		code.append("-");
		code.append(instrumentId);
		code.append("-");
		code.append(timeFrameId);
		return code.toString();
	}
}
