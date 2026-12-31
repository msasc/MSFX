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
package msfx.app.trx.trading;

import java.io.IOException;

import msfx.app.trx.training.PythonLauncher;
import msfx.app.trx.training.TaskPythonRun;
import msfx.lib.util.json.JSONObject;

/**
 * The simulation in Python of the simple trading rules over the training and
 * the validation periods of a dataset of prices, followed until it ends (see
 * {@link TaskPythonRun}): staying out, always long, always short, the crossing
 * of two averages, and entries at random. They are the rivals of the trading
 * agent. The console shows the summary of each rule, and the folder of the run
 * keeps their trades. The work is counted in bars.
 *
 * @author Miquel Sas
 */
public class TaskSimulateRules extends TaskPythonRun {

	/**
	 * The total work until the run tells its bars.
	 */
	private static final long INITIAL_WORK = 1;

	/**
	 * The launcher.
	 */
	private final PythonLauncher launcher;
	/**
	 * What the simulation is asked.
	 */
	private final SimulationDialog.Choice choice;

	/**
	 * @param launcher The launcher.
	 * @param choice   The simulation prepared in the dialog.
	 */
	public TaskSimulateRules(PythonLauncher launcher, SimulationDialog.Choice choice) {
		super(INITIAL_WORK);
		this.launcher = launcher;
		this.choice = choice;
	}

	/**
	 * Starts the simulation.
	 *
	 * @return The process.
	 * @throws IOException If the process can not be started.
	 */
	@Override
	protected Process startProcess() throws IOException {
		JSONObject settings = new JSONObject();
		settings.put("stopLoss", choice.stopLoss());
		settings.put("stopProfit", choice.stopProfit());
		settings.put("multiplier", choice.multiplier());
		JSONObject request = new JSONObject();
		request.put("dataset", choice.dataset().name());
		request.put("costs", choice.parameters().toJSON());
		request.put("fast", TradingAverages.FAST.toJSON());
		request.put("slow", TradingAverages.SLOW.toJSON());
		request.put("settings", settings);
		Process process = launcher.startSimulation(request);
		return process;
	}
}
