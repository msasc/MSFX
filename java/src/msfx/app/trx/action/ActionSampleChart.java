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
package msfx.app.trx.action;

import java.sql.SQLException;

import msfx.app.trx.TRXApp;
import msfx.app.trx.chart.QuotesBarSource;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.chart.BarSource;
import msfx.lib.ui.chart.ChartView;

/**
 * Opens the chart of a fixed series, the 5 minute bars of EURUSD of the test
 * server, to try the chart view. First stage, a sample, until a series can be
 * chosen.
 *
 * @author Miquel Sas
 */
public class ActionSampleChart extends Action {

	/**
	 * The server of the series.
	 */
	private static final String SERVER = "TD";
	/**
	 * The instrument of the series.
	 */
	private static final String INSTRUMENT = "EURUSD";
	/**
	 * The time frame of the series.
	 */
	private static final String TIME_FRAME = "M05";

	/**
	 * @param desktop The desktop.
	 */
	public ActionSampleChart(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Opens the chart in the active dock.
	 *
	 * @throws SQLException If the time frame of the series can not be read.
	 */
	@Override
	protected void perform() throws SQLException {
		Session session = Session.getMaster();
		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		BarSource source = new QuotesBarSource(db, SERVER, INSTRUMENT, TIME_FRAME);
		StringBuilder title = new StringBuilder();
		title.append(SERVER);
		title.append(" ");
		title.append(INSTRUMENT);
		title.append(" ");
		title.append(TIME_FRAME);
		Desktop desktop = getDesktop();
		ChartView view = new ChartView(desktop, title.toString(), source);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
