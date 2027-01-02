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
package msfx.lib.trade.training;

import java.io.IOException;

import msfx.lib.util.json.JSONObject;

/**
 * A training run in Python, followed until it ends (see {@link TaskPythonRun}).
 * Its work is counted in training batches: the total at the start, the latest
 * end of the run before its first validation, is the work the validation of the
 * settings gave, revised at each validation. Asked to stop, the run stops at its
 * next batch, keeps its best version, measures and exports it.
 *
 * @author Miquel Sas
 */
public class TaskTrainModel extends TaskPythonRun {

	/**
	 * The launcher.
	 */
	private final PythonLauncher launcher;
	/**
	 * The kind of the dataset.
	 */
	private final String kind;
	/**
	 * The name of the dataset.
	 */
	private final String dataset;
	/**
	 * The average to train with its weights, or null.
	 */
	private final JSONObject average;
	/**
	 * The values of the settings by name, validated.
	 */
	private final JSONObject settings;

	/**
	 * Creates the task of a run whose settings have been validated.
	 *
	 * @param launcher The launcher.
	 * @param kind     The kind of the dataset.
	 * @param dataset  The name of the dataset.
	 * @param average  The average to train with its weights, or null if the scheme
	 *                 of the dataset needs none.
	 * @param settings The values of the settings by name.
	 * @param work     The total work given by the validation.
	 */
	public TaskTrainModel(PythonLauncher launcher, String kind, String dataset, JSONObject average, JSONObject settings,
			long work) {
		super(work);
		this.launcher = launcher;
		this.kind = kind;
		this.dataset = dataset;
		this.average = average;
		this.settings = settings;
	}

	/**
	 * Starts the training.
	 *
	 * @return The process.
	 * @throws IOException If the process can not be started.
	 */
	@Override
	protected Process startProcess() throws IOException {
		Process process = launcher.startRun(kind, dataset, average, settings);
		return process;
	}
}
