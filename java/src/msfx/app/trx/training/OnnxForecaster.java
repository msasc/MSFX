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
import msfx.lib.ui.chart.forecast.Forecaster;

/**
 * A model trained in Python, run with ONNX Runtime on the CPU (ADR 0037): the
 * file of the model, its weights beside it, opened once in a session that is
 * kept, since a session can run from any thread. The same version of ONNX
 * Runtime as the Python module checks the file when it is exported.
 *
 * @author Miquel Sas
 */
public class OnnxForecaster implements Forecaster {

	/**
	 * The environment of ONNX Runtime, one per process, kept by ONNX Runtime.
	 */
	private final OrtEnvironment environment;
	/**
	 * The session of the model.
	 */
	private final OrtSession session;
	/**
	 * The name of the input, the curves known.
	 */
	private final String input;

	/**
	 * Opens the model.
	 *
	 * @param file  The ONNX file of the model.
	 * @param input The name of its input.
	 * @throws OrtException If the model can not be opened.
	 */
	public OnnxForecaster(File file, String input) throws OrtException {
		this.environment = OrtEnvironment.getEnvironment();
		OrtSession.SessionOptions options = new OrtSession.SessionOptions();
		this.session = environment.createSession(file.getPath(), options);
		this.input = input;
	}

	/**
	 * Runs the model on a batch of curves.
	 *
	 * @param curves The curves as known at their bars, one row each.
	 * @return The forecasts, one row each, as prices.
	 * @throws OrtException If the model can not be run.
	 */
	@Override
	public float[][] forecast(float[][] curves) throws OrtException {
		try (OnnxTensor tensor = OnnxTensor.createTensor(environment, curves);
				OrtSession.Result result = session.run(Map.of(input, tensor))) {
			OnnxValue output = result.get(0);
			float[][] forecasts = (float[][]) output.getValue();
			return forecasts;
		}
	}
}
