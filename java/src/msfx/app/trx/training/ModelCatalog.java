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
package msfx.app.trx.training;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import msfx.lib.ui.chart.forecast.ForecastModel;
import msfx.lib.ui.chart.forecast.ForecastModels;
import msfx.lib.ui.chart.forecast.ForecastPeriod;
import msfx.lib.ui.chart.forecast.Forecaster;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * The models trained by the schemes that forecast a curve, as the charts of TRX
 * use them: the runs of each scheme in the root of the training data (see
 * {@link Scheme}), each with its contract, <code>model.json</code>, and its ONNX
 * file. A chart gets the models of its series,
 * {@link #forSeries(String, String, String)}: the runs whose contract names the
 * same server, instrument and time frame, the newest first. Only contracts of
 * the format of their scheme, which carry the series, the periods, the skill
 * and the checks, and name the curve by the kind of its indicator, are listed,
 * and only curves of a kind the chart knows.
 * <p>
 * A model is opened once, in an ONNX Runtime session kept by the catalog for
 * every chart, so opening it again from another chart reuses it.
 *
 * @author Miquel Sas
 */
public class ModelCatalog {

	/**
	 * The training schemes whose models forecast a curve of the chart, a closed
	 * list.
	 */
	private enum Scheme {
		/**
		 * The forecast of a curve from its own points (ADR 0032).
		 */
		FORECAST("forecast", 3),
		/**
		 * The forecast of an average from the closes (ADR 0039).
		 */
		AVERAGES("averages", 1);

		/**
		 * The folder of the runs of the scheme.
		 */
		private final String folder;
		/**
		 * The format of the contracts listed.
		 */
		private final int format;

		/**
		 * @param folder The folder of the runs of the scheme.
		 * @param format The format of the contracts listed.
		 */
		Scheme(String folder, int format) {
			this.folder = folder;
			this.format = format;
		}
	}

	/**
	 * The folder of the runs in the root of the training data.
	 */
	private static final String RUNS = "runs";
	/**
	 * The contract of a model in the folder of its run.
	 */
	private static final String CONTRACT = "model.json";
	/**
	 * The ONNX file of a model in the folder of its run.
	 */
	private static final String MODEL = "model.onnx";

	/**
	 * The models opened, by the name of their run.
	 */
	private final Map<String, Forecaster> opened = new HashMap<>();

	/**
	 * Creates the catalog, with no model opened.
	 */
	public ModelCatalog() {
	}

	/**
	 * @param scheme The scheme.
	 * @return The folder of its runs.
	 * @throws FileNotFoundException If the root of the training data is not in
	 *                               the class path.
	 */
	private static File getRunsFolder(Scheme scheme) throws FileNotFoundException {
		File root = TrainingFolders.getRoot();
		File runs = new File(root, RUNS);
		File folder = new File(runs, scheme.folder);
		return folder;
	}

	/**
	 * Finds the scheme of a model, the one with its run: the names of the runs
	 * do not repeat, they have the moment and the dataset.
	 *
	 * @param name The name of the run of the model.
	 * @return The scheme.
	 * @throws FileNotFoundException If no scheme has the run.
	 */
	private static Scheme findScheme(String name) throws FileNotFoundException {
		for (Scheme scheme : Scheme.values()) {
			File runs = getRunsFolder(scheme);
			File folder = new File(runs, name);
			if (folder.isDirectory()) {
				return scheme;
			}
		}
		StringBuilder msg = new StringBuilder();
		msg.append("There is no run of a model named ");
		msg.append(name);
		throw new FileNotFoundException(msg.toString());
	}

	/**
	 * Reads the contract of a model.
	 *
	 * @param name The name of the run of the model.
	 * @return The contract.
	 * @throws IOException If the contract can not be read.
	 */
	public static JSONObject readContract(String name) throws IOException {
		Scheme scheme = findScheme(name);
		File runs = getRunsFolder(scheme);
		File folder = new File(runs, name);
		File file = new File(folder, CONTRACT);
		try (Reader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
			JSONObject contract = JSONObject.parse(reader);
			return contract;
		}
	}

	/**
	 * Returns the models of a series, for its charts.
	 *
	 * @param serverId     The code of the server.
	 * @param instrumentId The code of the instrument.
	 * @param timeFrameId  The code of the time frame.
	 * @return The models of the series.
	 */
	public ForecastModels forSeries(String serverId, String instrumentId, String timeFrameId) {
		ForecastModels models = new ForecastModels() {
			@Override
			public List<ForecastModel> list() throws IOException {
				List<ForecastModel> listed = listSeries(serverId, instrumentId, timeFrameId);
				return listed;
			}

			@Override
			public Forecaster open(ForecastModel model) throws Exception {
				Forecaster forecaster = openModel(model);
				return forecaster;
			}
		};
		return models;
	}

	/**
	 * Lists the models of a series, of every scheme, the newest first: the runs
	 * are named after the moment they started.
	 *
	 * @param serverId     The code of the server.
	 * @param instrumentId The code of the instrument.
	 * @param timeFrameId  The code of the time frame.
	 * @return The models.
	 * @throws IOException If the root of the training data is not in the class
	 *                     path, or a contract can not be read.
	 */
	private static List<ForecastModel> listSeries(String serverId, String instrumentId, String timeFrameId)
			throws IOException {
		List<ForecastModel> models = new ArrayList<>();
		for (Scheme scheme : Scheme.values()) {
			List<ForecastModel> ofScheme = listScheme(scheme, serverId, instrumentId, timeFrameId);
			models.addAll(ofScheme);
		}
		models.sort(Comparator.comparing(ForecastModel::name).reversed());
		return models;
	}

	/**
	 * Lists the models of a series trained by a scheme.
	 *
	 * @param scheme       The scheme.
	 * @param serverId     The code of the server.
	 * @param instrumentId The code of the instrument.
	 * @param timeFrameId  The code of the time frame.
	 * @return The models.
	 * @throws IOException If the root of the training data is not in the class
	 *                     path, or a contract can not be read.
	 */
	private static List<ForecastModel> listScheme(Scheme scheme, String serverId, String instrumentId,
			String timeFrameId) throws IOException {
		List<ForecastModel> models = new ArrayList<>();
		File runs = getRunsFolder(scheme);
		File[] folders = runs.listFiles(File::isDirectory);
		if (folders == null) {
			return models;
		}
		for (File folder : folders) {
			File contractFile = new File(folder, CONTRACT);
			if (!contractFile.isFile()) {
				continue;
			}
			JSONObject contract = readContract(folder.getName());
			if (!contract.contains("format")) {
				continue;
			}
			int format = contract.get("format").getNumber().intValue();
			if (format != scheme.format) {
				continue;
			}
			JSONObject series = contract.get("series").getObject();
			boolean ofSeries = serverId.equals(series.get("server").getString())
					&& instrumentId.equals(series.get("instrument").getString())
					&& timeFrameId.equals(series.get("timeFrame").getString());
			if (!ofSeries) {
				continue;
			}
			Indicator curve = createCurve(contract.get("curve").getObject());
			if (curve == null) {
				continue;
			}
			ForecastModel model = createModel(folder.getName(), curve, contract);
			models.add(model);
		}
		return models;
	}

	/**
	 * Creates the indicator of the curve of a model, as the chart computes it.
	 *
	 * @param curve The curve in the contract: the kind of its indicator, its
	 *              period and, of an average, its smoothing.
	 * @return The indicator, or null if the chart does not know the kind.
	 */
	private static Indicator createCurve(JSONObject curve) {
		String name = curve.get("kind").getString();
		IndicatorKind kind = null;
		for (IndicatorKind known : IndicatorKind.values()) {
			if (known.name().equals(name)) {
				kind = known;
			}
		}
		if (kind == null) {
			return null;
		}
		int period = curve.get("period").getNumber().intValue();
		int smoothing = 1;
		if (curve.contains("smoothing")) {
			smoothing = curve.get("smoothing").getNumber().intValue();
		}
		Indicator indicator = TrainingCurves.create(kind, period, smoothing);
		return indicator;
	}

	/**
	 * Creates a model from its contract.
	 *
	 * @param name     The name of the run.
	 * @param curve    The indicator of the curve.
	 * @param contract The contract.
	 * @return The model.
	 * @throws IOException If a period of the contract is not known.
	 */
	private static ForecastModel createModel(String name, Indicator curve, JSONObject contract) throws IOException {
		int context = contract.get("context").getNumber().intValue();
		int tail = contract.get("tail").getNumber().intValue();
		int horizon = contract.get("horizon").getNumber().intValue();
		List<ForecastModel.Period> periods = new ArrayList<>();
		JSONArray periodArray = contract.get("periods").getArray();
		for (JSONEntry entry : periodArray) {
			JSONObject period = entry.getObject();
			String periodName = period.get("name").getString();
			ForecastPeriod role = toPeriod(periodName);
			long firstTime = period.get("firstTime").getNumber().longValue();
			long lastTime = period.get("lastTime").getNumber().longValue();
			periods.add(new ForecastModel.Period(role, firstTime, lastTime));
		}
		JSONObject test = contract.get("skill").getObject().get("test").getObject();
		double future = readMeasure(test, "future");
		double provisional = readMeasure(test, "provisional");
		double priceHeld = readMeasure(test, "priceHeld");
		double coverage = readMeasure(test, "coverage");
		double rangeGain = readMeasure(test, "rangeGain");
		ForecastModel.Measures measures = new ForecastModel.Measures(future, provisional, priceHeld, coverage,
				rangeGain);
		ForecastModel model = new ForecastModel(name, curve, context, tail, horizon, periods, measures);
		return model;
	}

	/**
	 * @param measures The measures of a period in a contract.
	 * @param name     The name of a measure.
	 * @return Its value, or NaN if the model does not have it: a curve without
	 *         provisional bars has no skill over them, and only the models of the
	 *         averages give a range.
	 */
	private static double readMeasure(JSONObject measures, String name) {
		if (!measures.contains(name)) {
			return Double.NaN;
		}
		double value = measures.get(name).getNumber().doubleValue();
		return value;
	}

	/**
	 * @param name The name of a period in a contract.
	 * @return The period.
	 * @throws IOException If the name is not a period.
	 */
	private static ForecastPeriod toPeriod(String name) throws IOException {
		ForecastPeriod period = switch (name) {
			case "training":
				yield ForecastPeriod.TRAINING;
			case "validation":
				yield ForecastPeriod.VALIDATION;
			case "test":
				yield ForecastPeriod.TEST;
			default:
				StringBuilder msg = new StringBuilder();
				msg.append("Unknown period in a model contract: ");
				msg.append(name);
				throw new IOException(msg.toString());
		};
		return period;
	}

	/**
	 * Opens a model, or returns it if it is already open.
	 *
	 * @param model The model.
	 * @return Its forecaster.
	 * @throws Exception If the model can not be opened.
	 */
	private synchronized Forecaster openModel(ForecastModel model) throws Exception {
		String name = model.name();
		Forecaster forecaster = opened.get(name);
		if (forecaster != null) {
			return forecaster;
		}
		Scheme scheme = findScheme(name);
		File runs = getRunsFolder(scheme);
		File folder = new File(runs, name);
		File file = new File(folder, MODEL);
		forecaster = switch (scheme) {
			case FORECAST:
				JSONObject contract = readContract(name);
				String input = contract.get("input").getObject().get("name").getString();
				yield new OnnxForecaster(file, input);
			case AVERAGES:
				yield new OnnxAverageForecaster(file);
		};
		opened.put(name, forecaster);
		return forecaster;
	}
}
