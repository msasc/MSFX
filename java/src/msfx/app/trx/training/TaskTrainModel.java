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
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

import msfx.lib.task.Task;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * A training run: a process of the Python launcher (see
 * {@link PythonLauncher}), followed until it ends. The ordinary lines of the
 * process, its report and its errors, go to the console of the execution; the
 * lines of the protocol to the progress: the batches done, the total revised,
 * the latest the run can end (see {@link Task#reviseTotalWork(long)}), and the
 * message.
 * <p>
 * The task is determinate: its total, the latest end before the first
 * validation, is the work the validation of the settings gave. A stop
 * requested is written to the input of the process at the next line it
 * writes, which comes at every batch: the run stops at its next batch, keeps
 * its best version, measures and exports it, and the task ends cancelled. The
 * input is closed at the end, so the process never outlives the task; if the
 * output can not be followed to its end, the process is ended. An exit
 * code other than zero fails the task with the last ordinary line, the end of
 * the traceback, the whole of it being in the console.
 *
 * @author Miquel Sas
 */
public class TaskTrainModel extends Task {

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
	 * The total work given by the validation.
	 */
	private final long work;
	/**
	 * The folder of the run, null until the run tells it.
	 */
	private volatile String runFolder;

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
		super(false);
		this.launcher = launcher;
		this.kind = kind;
		this.dataset = dataset;
		this.average = average;
		this.settings = settings;
		this.work = work;
	}

	/**
	 * @return The folder of the run, or null if the run has not told it yet.
	 */
	public String getRunFolder() {
		return runFolder;
	}

	/**
	 * Returns the work given by the validation: the latest end of the run
	 * before its first validation, in training batches.
	 */
	@Override
	protected long calculateTotalWork() throws Exception {
		return work;
	}

	/**
	 * Runs the process and follows it until it ends.
	 *
	 * @throws IOException          If the process can not be started or read, or
	 *                              it ends with an exit code other than zero.
	 * @throws InterruptedException If interrupted while waiting for the end of
	 *                              the process.
	 */
	@Override
	public void execute() throws IOException, InterruptedException {
		Process process = launcher.startRun(kind, dataset, average, settings);
		Writer input = process.outputWriter(StandardCharsets.UTF_8);
		String end = null;
		String lastLine = null;
		boolean followed = false;
		try (BufferedReader output = process.inputReader(StandardCharsets.UTF_8)) {
			long done = 0;
			boolean stopSent = false;
			String line;
			while ((line = output.readLine()) != null) {
				if (!stopSent && shouldCancel()) {
					sendStop(input);
					stopSent = true;
				}
				JSONObject content = PythonLauncher.parseLine(line);
				if (content == null) {
					notifyConsole(line);
					lastLine = line;
					continue;
				}
				done = follow(content, done);
				if (content.contains("end")) {
					end = content.get("end").getString();
				}
			}
			followed = true;
		} finally {
			// The end of the input stops the run, if it still runs. If its output can
			// not be followed to the end, nobody reads it and the process would block
			// writing: it is ended.
			input.close();
			if (!followed) {
				process.destroy();
			}
		}
		int code = process.waitFor();
		if (code != 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("The training ended with the exit code ");
			msg.append(code);
			if (lastLine != null) {
				msg.append(": ");
				msg.append(lastLine);
			}
			throw new IOException(msg.toString());
		}
		if (PythonLauncher.STOPPED.equals(end)) {
			setCancelled();
		}
	}

	/**
	 * Follows a line of the protocol: the folder of the run, the total revised,
	 * the work done and the message.
	 *
	 * @param content The object of the line.
	 * @param done    The work done notified so far.
	 * @return The work done notified, after this line.
	 */
	private long follow(JSONObject content, long done) {
		if (content.contains("run")) {
			runFolder = content.get("run").getString();
		}
		if (content.contains("total")) {
			JSONEntry total = content.get("total");
			long revised = total.getNumber().longValue();
			reviseTotalWork(revised);
		}
		if (content.contains("message")) {
			String text = content.get("message").getString();
			notifyMessage(text);
		}
		if (!content.contains("done")) {
			return done;
		}
		JSONEntry doneEntry = content.get("done");
		long now = doneEntry.getNumber().longValue();
		long increase = now - done;
		if (increase > 0) {
			notifyWorkIncrease(increase);
		}
		return now;
	}

	/**
	 * Asks the run to stop. If the process has already closed its input, it is
	 * ending anyway: the failure is written to the log.
	 *
	 * @param input The input of the process.
	 */
	private void sendStop(Writer input) {
		try {
			PythonLauncher.writeLine(input, PythonLauncher.STOP);
		} catch (IOException exc) {
			getLog().error(getClass().getName(), "The stop could not be sent to the training", exc);
		}
	}
}
