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

import java.io.File;
import java.io.FileNotFoundException;

import msfx.lib.util.Files;

/**
 * The folders of the training, found in the class path as every file the code
 * reads, never written in the code: the launch configuration adds them to the
 * class path, and each is found by a file it holds.
 * <ul>
 * <li><b>The root of the training data</b>, outside the repository, with the
 * datasets by kind and the runs by scheme (ADR 0033): the folder that holds
 * the file <code>msfx-training.json</code>. Java passes it to Python with
 * every command.</li>
 * <li><b>The Python module</b>, the folder <code>python</code> of the
 * repository: the folder that holds <code>src/msfx/launcher.py</code>, run
 * with the Python of its environment, <code>.venv</code>, built by
 * <code>uv sync</code>.</li>
 * </ul>
 *
 * @author Miquel Sas
 */
public final class TrainingFolders {
	private TrainingFolders() { }

	/**
	 * The file that marks the root of the training data.
	 */
	private static final String ROOT_MARKER = "msfx-training.json";
	/**
	 * The file that marks the folder of the Python module, relative to it.
	 */
	private static final String PYTHON_MARKER = "src/msfx/launcher.py";
	/**
	 * The Python of the environment of the module, relative to its folder.
	 */
	private static final String PYTHON = ".venv/Scripts/python.exe";
	/**
	 * The folder of the datasets in the root, one folder per kind.
	 */
	private static final String DATASETS = "datasets";
	/**
	 * The folder of the runs in the root, one folder per scheme.
	 */
	private static final String RUNS = "runs";

	/**
	 * @return The root of the training data.
	 * @throws FileNotFoundException If no folder of the class path holds the
	 *                               marker of the root.
	 */
	public static File getRoot() throws FileNotFoundException {
		File marker = Files.findFileFromClassPath(ROOT_MARKER);
		File root = marker.getParentFile();
		return root;
	}

	/**
	 * @param kind A kind of dataset, like curves.
	 * @return The folder of the datasets of the kind.
	 * @throws FileNotFoundException If the root is not in the class path.
	 */
	public static File getDatasets(String kind) throws FileNotFoundException {
		File root = getRoot();
		File datasets = new File(root, DATASETS);
		File folder = new File(datasets, kind);
		return folder;
	}

	/**
	 * @param scheme A scheme, like trading.
	 * @return The folder of its runs.
	 * @throws FileNotFoundException If the root is not in the class path.
	 */
	public static File getRuns(String scheme) throws FileNotFoundException {
		File root = getRoot();
		File runs = new File(root, RUNS);
		File folder = new File(runs, scheme);
		return folder;
	}

	/**
	 * @return The folder of the Python module.
	 * @throws FileNotFoundException If no folder of the class path holds the
	 *                               launcher of the module.
	 */
	public static File getPythonFolder() throws FileNotFoundException {
		File launcher = Files.findFileFromClassPath(PYTHON_MARKER);
		File folder = launcher.getParentFile().getParentFile().getParentFile();
		return folder;
	}

	/**
	 * @return The Python of the environment of the module.
	 * @throws FileNotFoundException If the module is not in the class path, or
	 *                               its environment is not built.
	 */
	public static File getPython() throws FileNotFoundException {
		File folder = getPythonFolder();
		File python = new File(folder, PYTHON);
		if (!python.isFile()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The Python environment is not built, run uv sync in ");
			msg.append(folder);
			throw new FileNotFoundException(msg.toString());
		}
		return python;
	}
}
