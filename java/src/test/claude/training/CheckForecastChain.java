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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesChooser;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.training.ModelCatalog;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.forecast.Forecast;
import msfx.lib.ui.chart.forecast.ForecastModel;
import msfx.lib.ui.chart.forecast.Forecaster;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * Checks the whole chain of a forecast between Java and Python, on the local
 * msfx database: for every model of every series with quotes in the root of
 * the training data found in the class path, and for every check sample of its
 * contract, the chart reads the closes up to the bar of the sample from
 * QUOTES, runs the model with ONNX Runtime and compares its forecast, with
 * its range if it gives one, with the one Python computed on its dataset. They
 * must be equal up to the rounding of float32, which shows that the chart gives the model
 * exactly what it was trained on. Manual, launched with the module path of
 * JavaFX, which the reading of the series needs.
 *
 * @author Miquel Sas
 */
public class CheckForecastChain {

	/**
	 * The largest relative difference allowed between Java and Python.
	 */
	private static final double TOLERANCE = 1e-5;

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 * @throws Exception If the models, the bars or the contracts can not be read.
	 */
	public static void main(String[] args) throws Exception {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		boolean passed = true;
		int checked = 0;
		try {
			SeriesChooser chooser = new SeriesChooser(db);
			List<Series> all = chooser.readSeries();
			ModelCatalog catalog = new ModelCatalog();
			for (Series series : all) {
				checked += checkSeries(db, catalog, series);
			}
			if (checked == 0) {
				System.out.println("No models of any series: FAILED");
				passed = false;
			}
		} catch (IllegalStateException exc) {
			System.out.println(exc.getMessage());
			passed = false;
		} finally {
			db.close();
		}
		System.out.println(passed ? "Forecast chain: PASSED" : "Forecast chain: FAILED");
	}

	/**
	 * Checks the samples of every model of a series.
	 *
	 * @param db      The engine of the database.
	 * @param catalog The catalog of the models.
	 * @param series  The series.
	 * @return The number of models checked.
	 * @throws Exception             If the models, the bars or the contracts can
	 *                               not be read.
	 * @throws IllegalStateException If a sample differs, after printing every
	 *                               sample of the series.
	 */
	private static int checkSeries(DBEngine db, ModelCatalog catalog, Series series) throws Exception {
		String serverId = series.serverId();
		String instrumentId = series.instrumentId();
		String timeFrameId = series.timeFrameId();
		List<ForecastModel> listed = new ArrayList<>();
		for (ForecastModel model : catalog.list()) {
			JSONObject trained = ModelCatalog.readContract(model.name()).get("series").getObject();
			boolean same = serverId.equals(trained.get("server").getString())
					&& instrumentId.equals(trained.get("instrument").getString())
					&& timeFrameId.equals(trained.get("timeFrame").getString());
			if (same) {
				listed.add(model);
			}
		}
		if (listed.isEmpty()) {
			return 0;
		}
		QuotesBarSource source = new QuotesBarSource(db, serverId, instrumentId, timeFrameId);
		long period = source.getPeriod().toMillis();
		long seriesFirstSlot = Slots.slotOf(source.getFirstTime(), period);
		long seriesLastSlot = Slots.slotOf(source.getLastTime(), period);
		boolean passed = true;
		for (ForecastModel model : listed) {
			Forecaster forecaster = catalog.open(model);
			JSONObject contract = ModelCatalog.readContract(model.name());
			JSONArray checks = contract.get("checks").getArray();
			for (JSONEntry entry : checks) {
				JSONObject check = entry.getObject();
				long time = check.get("time").getNumber().longValue();
				long slot = Slots.slotOf(time, period);
				Forecast forecast = Forecast.compute(source, model, forecaster, slot, seriesFirstSlot, seriesLastSlot);
				double[] values = forecast.getValues();
				double largest = largestDifference(values, check, "forecast");
				if (check.contains("low")) {
					double low = largestDifference(forecast.getLows(), check, "low");
					double high = largestDifference(forecast.getHighs(), check, "high");
					largest = Math.max(largest, Math.max(low, high));
				}
				boolean same = forecast.getSlot() == slot && largest <= TOLERANCE;
				passed &= same;
				String line = String.format(Locale.ROOT, "%s at %d: %d values, largest relative difference %.1e, %s",
						model.name(), time, values.length, largest, same ? "OK" : "FAILED");
				System.out.println(line);
			}
		}
		if (!passed) {
			StringBuilder msg = new StringBuilder();
			msg.append("A sample of a model of ");
			msg.append(instrumentId);
			msg.append(" ");
			msg.append(timeFrameId);
			msg.append(" differs");
			throw new IllegalStateException(msg.toString());
		}
		int count = listed.size();
		return count;
	}

	/**
	 * @param values The values of Java.
	 * @param check  A check sample of a contract.
	 * @param name   The name of the values of Python in it.
	 * @return The largest relative difference, infinite if they are not as many or
	 *         one is NaN.
	 */
	private static double largestDifference(double[] values, JSONObject check, String name) {
		JSONArray expected = check.get(name).getArray();
		if (values.length != expected.size()) {
			return Double.POSITIVE_INFINITY;
		}
		double largest = 0;
		for (int k = 0; k < values.length; k++) {
			double python = expected.get(k).getNumber().doubleValue();
			double difference = Math.abs(values[k] - python) / Math.abs(python);
			if (Double.isNaN(difference)) {
				return Double.POSITIVE_INFINITY;
			}
			largest = Math.max(largest, difference);
		}
		return largest;
	}
}
