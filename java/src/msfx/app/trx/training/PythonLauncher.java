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
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;

/**
 * The commands of the Python launcher, <code>python -m msfx.launcher</code>,
 * through which TRX trains: Python is the engine, TRX the only interface. Each
 * command is a process of the Python of the module, run from its folder, with
 * the root of the training data as its first argument (see {@link
 * TrainingFolders}).
 * <p>
 * <b>The protocol.</b> The answers and the progress are lines of the standard
 * output that start with <code>@msfx</code> and a space, followed by a JSON
 * object; every other line is an ordinary line of the report, and the error
 * output is merged with it. A request, the dataset, its settings and the
 * average to train, if its scheme needs one, is the first line of the standard
 * input. During a run, a <code>stop</code> line on the standard input, or its
 * end, stops the run gracefully.
 * <ul>
 * <li><b>datasets</b> answers <code>{"datasets": [...]}</code>: each dataset
 * with its name, kind, description, the server and the instrument of its series
 * (or null), scheme (or null), whether its runs need an average, and settings
 * proposed, or the problem that prevents training on it.</li>
 * <li><b>validate</b> answers <code>{"validation": {"problems": [...], "work":
 * n, "positions": {...}}}</code>.</li>
 * <li><b>run</b> writes <code>{"run": folder}</code>, <code>{"total":
 * n}</code>, <code>{"done": n}</code>, <code>{"message": text}</code> and at
 * last <code>{"end": "succeeded"}</code> or <code>{"end":
 * "stopped"}</code>.</li>
 * <li><b>simulate</b> runs the simple trading rules over a dataset of prices: its
 * request is its own, with the costs of the instrument, two averages and the
 * distances of the orders, and its progress and its stop are those of a
 * run.</li>
 * </ul>
 * A command that fails ends with an exit code other than zero, its traceback
 * among the ordinary lines.
 *
 * @author Miquel Sas
 */
public class PythonLauncher {

	/**
	 * The start of a line of the protocol, followed by a JSON object.
	 */
	public static final String PREFIX = "@msfx ";
	/**
	 * The line of the standard input that stops a run.
	 */
	public static final String STOP = "stop";
	/**
	 * The end of a run that ended by itself.
	 */
	public static final String SUCCEEDED = "succeeded";
	/**
	 * The end of a run that stopped because it was asked to.
	 */
	public static final String STOPPED = "stopped";
	/**
	 * The module of the launcher.
	 */
	private static final String MODULE = "msfx.launcher";
	/**
	 * The ordinary lines of a failed command kept for its exception, the last
	 * ones.
	 */
	private static final int FAILURE_LINES = 20;

	/**
	 * The Python of the environment of the module.
	 */
	private final File python;
	/**
	 * The folder of the module, the working folder of the commands.
	 */
	private final File folder;
	/**
	 * The root of the training data, passed to every command.
	 */
	private final File root;

	/**
	 * Creates the launcher with the folders found in the class path.
	 *
	 * @throws FileNotFoundException If the module or the root of the training
	 *                               data is not in the class path, or the
	 *                               environment of the module is not built.
	 */
	public PythonLauncher() throws FileNotFoundException {
		this.python = TrainingFolders.getPython();
		this.folder = TrainingFolders.getPythonFolder();
		this.root = TrainingFolders.getRoot();
	}

	/**
	 * Reads a line of the protocol.
	 *
	 * @param line A line of the standard output of a command.
	 * @return The object of the line, or null if it is an ordinary line.
	 */
	public static JSONObject parseLine(String line) {
		if (!line.startsWith(PREFIX)) {
			return null;
		}
		String text = line.substring(PREFIX.length());
		JSONObject content = JSONObject.parse(text);
		return content;
	}

	/**
	 * Lists the datasets of every kind.
	 *
	 * @return The datasets, as the launcher describes them.
	 * @throws IOException If the command can not be run or fails.
	 */
	public JSONArray readDatasets() throws IOException {
		JSONObject answer = runCommand("datasets", null, "datasets");
		JSONArray datasets = answer.get("datasets").getArray();
		return datasets;
	}

	/**
	 * Validates the settings of a run.
	 *
	 * @param kind     The kind of the dataset.
	 * @param dataset  The name of the dataset.
	 * @param average  The average to train with its weights, or null if the scheme
	 *                 of the dataset needs none.
	 * @param settings The values of the settings by name.
	 * @return The validation: the problems, the total work and the positions.
	 * @throws IOException If the command can not be run or fails.
	 */
	public JSONObject validate(String kind, String dataset, JSONObject average, JSONObject settings)
			throws IOException {
		JSONObject request = createRequest(kind, dataset, average, settings);
		JSONObject answer = runCommand("validate", request, "validation");
		JSONObject validation = answer.get("validation").getObject();
		return validation;
	}

	/**
	 * Starts a run: the process is started and the request written to its
	 * input, which stays open to stop it. Its output, the error merged, is read
	 * by the caller.
	 *
	 * @param kind     The kind of the dataset.
	 * @param dataset  The name of the dataset.
	 * @param average  The average to train with its weights, or null if the scheme
	 *                 of the dataset needs none.
	 * @param settings The values of the settings by name.
	 * @return The process of the run.
	 * @throws IOException If the process can not be started.
	 */
	public Process startRun(String kind, String dataset, JSONObject average, JSONObject settings)
			throws IOException {
		JSONObject request = createRequest(kind, dataset, average, settings);
		Process process = startFollowed("run", request);
		return process;
	}

	/**
	 * Starts a simulation of the simple trading rules. As with a run, its input
	 * stays open to stop it, and its output is read by the caller.
	 *
	 * @param request The dataset, the costs of its instrument, the fast and the
	 *                slow average with their weights, and the settings.
	 * @return The process of the simulation.
	 * @throws IOException If the process can not be started.
	 */
	public Process startSimulation(JSONObject request) throws IOException {
		Process process = startFollowed("simulate", request);
		return process;
	}

	/**
	 * Starts a process that is followed until it ends, and writes its request to
	 * its input, which stays open.
	 *
	 * @param command The command.
	 * @param request The request.
	 * @return The process.
	 * @throws IOException If the process can not be started.
	 */
	private Process startFollowed(String command, JSONObject request) throws IOException {
		Process process = start(command);
		Writer input = process.outputWriter(StandardCharsets.UTF_8);
		writeLine(input, request.toString());
		return process;
	}

	/**
	 * Writes a line to the input of a process, and sends it at once.
	 *
	 * @param input The input of the process.
	 * @param line  The line.
	 * @throws IOException If the input is closed.
	 */
	public static void writeLine(Writer input, String line) throws IOException {
		input.write(line);
		input.write("\n");
		input.flush();
	}

	/**
	 * Creates the request of a validation or a run.
	 *
	 * @param kind     The kind of the dataset.
	 * @param dataset  The name of the dataset.
	 * @param average  The average to train with its weights, or null.
	 * @param settings The values of the settings by name.
	 * @return The request.
	 */
	private static JSONObject createRequest(String kind, String dataset, JSONObject average, JSONObject settings) {
		JSONObject request = new JSONObject();
		request.put("kind", kind);
		request.put("dataset", dataset);
		if (average != null) {
			request.put("average", average);
		} else {
			request.put("average");
		}
		request.put("settings", settings);
		return request;
	}

	/**
	 * Starts a process of the launcher, in the folder of the module, with the
	 * standard streams of Python in UTF-8 and not buffered, and the error output
	 * merged with the standard one.
	 *
	 * @param command The command.
	 * @return The process.
	 * @throws IOException If the process can not be started.
	 */
	private Process start(String command) throws IOException {
		List<String> line = List.of(python.getPath(), "-m", MODULE, "--root", root.getPath(), command);
		ProcessBuilder builder = new ProcessBuilder(line);
		builder.directory(folder);
		builder.redirectErrorStream(true);
		Map<String, String> environment = builder.environment();
		environment.put("PYTHONIOENCODING", "utf-8");
		environment.put("PYTHONUNBUFFERED", "1");
		Process process = builder.start();
		return process;
	}

	/**
	 * Runs a command that answers once, and waits for its end.
	 *
	 * @param command The command.
	 * @param request The request, written to the input, or null.
	 * @param key     The key of the line of the answer.
	 * @return The object of the line of the answer.
	 * @throws IOException If the command can not be run, fails or does not
	 *                     answer.
	 */
	private JSONObject runCommand(String command, JSONObject request, String key) throws IOException {
		Process process = start(command);
		try (Writer input = process.outputWriter(StandardCharsets.UTF_8)) {
			if (request != null) {
				writeLine(input, request.toString());
			}
		}
		JSONObject answer = null;
		List<String> ordinary = new ArrayList<>();
		try (BufferedReader output = process.inputReader(StandardCharsets.UTF_8)) {
			String line;
			while ((line = output.readLine()) != null) {
				JSONObject content = parseLine(line);
				if (content == null) {
					ordinary.add(line);
					continue;
				}
				if (content.contains(key)) {
					answer = content;
				}
			}
		}
		int code;
		try {
			code = process.waitFor();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			process.destroy();
			throw new IOException("Interrupted while waiting for the Python launcher", exc);
		}
		if (code != 0 || answer == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("The Python launcher failed on ");
			msg.append(command);
			msg.append(", exit code ");
			msg.append(code);
			int from = Math.max(0, ordinary.size() - FAILURE_LINES);
			for (int i = from; i < ordinary.size(); i++) {
				msg.append("\n");
				msg.append(ordinary.get(i));
			}
			throw new IOException(msg.toString());
		}
		return answer;
	}
}
