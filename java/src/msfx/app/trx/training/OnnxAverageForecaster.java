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

import java.io.File;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import msfx.lib.ui.chart.forecast.ForecastInput;
import msfx.lib.ui.chart.forecast.ForecastValues;
import msfx.lib.ui.chart.forecast.Forecaster;

/**
 * A model of the averages scheme, the forecast of an average that looks only
 * back (ADR 0039), run with ONNX Runtime on the CPU: it is given the closes of
 * the context and the time of the bar, and answers the line and the low and the
 * high ends of its range. The session is opened once and kept, as that of
 * {@link OnnxForecaster}.
 *
 * @author Miquel Sas
 */
public class OnnxAverageForecaster implements Forecaster {

	/**
	 * The name of the input of the closes.
	 */
	private static final String CLOSES = "closes";
	/**
	 * The name of the input of the time of the bar.
	 */
	private static final String TIME = "time";

	/**
	 * The environment of ONNX Runtime, one per process, kept by ONNX Runtime.
	 */
	private final OrtEnvironment environment;
	/**
	 * The session of the model.
	 */
	private final OrtSession session;

	/**
	 * Opens the model.
	 *
	 * @param file The ONNX file of the model.
	 * @throws OrtException If the model can not be opened.
	 */
	public OnnxAverageForecaster(File file) throws OrtException {
		this.environment = OrtEnvironment.getEnvironment();
		OrtSession.SessionOptions options = new OrtSession.SessionOptions();
		this.session = environment.createSession(file.getPath(), options);
	}

	/**
	 * Runs the model on the closes known.
	 *
	 * @param known What is known at the bar.
	 * @return The forecast, with its range.
	 * @throws OrtException If the model can not be run.
	 */
	@Override
	public ForecastValues forecast(ForecastInput known) throws OrtException {
		double[][] closes = { known.closes() };
		long[] times = { known.time() };
		try (OnnxTensor closesTensor = OnnxTensor.createTensor(environment, closes);
				OnnxTensor timeTensor = OnnxTensor.createTensor(environment, times);
				OrtSession.Result result = session.run(Map.of(CLOSES, closesTensor, TIME, timeTensor))) {
			OnnxValue output = result.get(0);
			double[][][] lines = (double[][][]) output.getValue();
			double[][] forecast = lines[0];
			ForecastValues answer = new ForecastValues(forecast[0], forecast[1], forecast[2]);
			return answer;
		}
	}
}
