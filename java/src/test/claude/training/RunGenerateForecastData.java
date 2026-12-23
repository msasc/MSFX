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

package test.claude.training;

import java.sql.SQLException;
import java.util.List;

import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesChooser;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.training.TaskGenerateForecastData;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.task.ConsoleLines;
import msfx.lib.task.Execution;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.chart.indicators.IndicatorKind;

/**
 * Runs the generation of the forecast training data without the desktop, on
 * the local msfx database: some datasets of the test server, the trend spine
 * and the moving average of 377 bars of EURUSD H01, and the trend spine of 377
 * bars of EURJPY H01 and of SP500 M30, each task executed in a pool of one, as
 * the menu of TRX does, and the lines of its console printed at its end.
 * Manual, it writes the dataset folders in the root of the training data found
 * in the class path; a dataset already there fails and is left as it is.
 *
 * @author Miquel Sas
 */
public class RunGenerateForecastData {

	/**
	 * The server of the series.
	 */
	private static final String SERVER = "TD";
	/**
	 * The period of the curves.
	 */
	private static final int PERIOD = 377;
	/**
	 * The datasets generated, each an instrument, a time frame and a kind of
	 * curve.
	 */
	private static final String[][] DATASETS = {
		{ "EURUSD", "H01", "TREND_SPINE" },
		{ "EURUSD", "H01", "SMA" },
		{ "EURJPY", "H01", "TREND_SPINE" },
		{ "SP500", "M30", "TREND_SPINE" } };

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 * @throws InterruptedException If interrupted while waiting for a
	 *                              generation.
	 * @throws SQLException         If the series can not be read.
	 */
	public static void main(String[] args) throws InterruptedException, SQLException {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		TaskPool pool = new TaskPool("GENERATE-FORECAST", 1);
		try {
			SeriesChooser chooser = new SeriesChooser(db);
			List<Series> all = chooser.readSeries();
			for (String[] dataset : DATASETS) {
				Series series = find(all, dataset[0], dataset[1]);
				IndicatorKind kind = IndicatorKind.valueOf(dataset[2]);
				TaskGenerateForecastData generation = new TaskGenerateForecastData(db, series, kind, PERIOD);
				Execution execution = pool.submit("GENERATE", "Generation of forecast training data", generation);
				execution.await();
				ConsoleLines lines = execution.getConsole(0);
				for (String line : lines.lines()) {
					System.out.println(line);
				}
				Exception failure = generation.getException();
				if (failure != null) {
					failure.printStackTrace();
				}
				StringBuilder msg = new StringBuilder();
				msg.append("Generation of ");
				msg.append(TaskGenerateForecastData.getDatasetName(series, kind, PERIOD));
				msg.append(" ");
				msg.append(failure == null ? "succeeded" : "failed");
				System.out.println(msg);
			}
		} finally {
			pool.shutdown();
			db.close();
		}
	}

	/**
	 * @param all          The series with quotes.
	 * @param instrumentId The code of an instrument of the test server.
	 * @param timeFrameId  The code of a time frame.
	 * @return The series.
	 * @throws IllegalStateException If there is no such series.
	 */
	private static Series find(List<Series> all, String instrumentId, String timeFrameId) {
		for (Series one : all) {
			boolean found = one.serverId().equals(SERVER) && one.instrumentId().equals(instrumentId)
					&& one.timeFrameId().equals(timeFrameId);
			if (found) {
				return one;
			}
		}
		StringBuilder msg = new StringBuilder();
		msg.append("No quotes of ");
		msg.append(instrumentId);
		msg.append(" ");
		msg.append(timeFrameId);
		throw new IllegalStateException(msg.toString());
	}
}
