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
package msfx.lib.trade.ui.action;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.log.Log;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.indicator.averages.TrainingAverage;
import msfx.lib.trade.training.PythonLauncher;
import msfx.lib.trade.training.TaskTrainModel;
import msfx.lib.trade.ui.training.TrainingDialog;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;

/**
 * Trains a model in Python: lists the datasets with the launcher, in the
 * background, then asks for the dataset, the average to train if the dataset is
 * of prices, and the settings of the run (see {@link TrainingDialog}),
 * validated by the launcher, and opens the view of the run, ready to start (see
 * {@link TaskTrainModel}). Each call opens a new view, so several runs can be
 * prepared; the pool has two places, two runs at a time sharing the GPU, and a
 * third waits for a free place. The dialog opens on the run prepared last.
 *
 * @author Miquel Sas
 */
public class ActionTrainModel extends Action {

	/**
	 * The key of the executions.
	 */
	private static final String EXECUTION_KEY = "lib.trade.train_model";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "TRAINING";
	/**
	 * The number of threads of the pool, the runs at a time.
	 */
	private static final int POOL_SIZE = 2;
	/**
	 * The name of the thread that lists the datasets.
	 */
	private static final String LIST_THREAD = "TRAINING-DATASETS";

	/**
	 * The launcher, created on the first call.
	 */
	private PythonLauncher launcher;
	/**
	 * The pool of the runs, created on the first call. Its threads end when they
	 * stay idle.
	 */
	private TaskPool pool;
	/**
	 * The run prepared last, or null.
	 */
	private TrainingDialog.Choice lastChoice;

	/**
	 * @param desktop The desktop.
	 */
	public ActionTrainModel(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Lists the datasets in the background; the dialog opens once they are
	 * listed.
	 *
	 * @throws FileNotFoundException If the Python module or the root of the
	 *                               training data is not in the class path, or
	 *                               the environment is not built.
	 */
	@Override
	protected void perform() throws FileNotFoundException {
		Session session = Session.getMaster();
		if (launcher == null) {
			launcher = new PythonLauncher();
			Log log = session.getLog();
			pool = new TaskPool(POOL_NAME, POOL_SIZE, log);
		}
		Runnable list = () -> listDatasets();
		Thread thread = new Thread(list, LIST_THREAD);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Lists the datasets, in the thread of the list, and asks for the run in the
	 * JavaFX thread; a failure is reported on the desktop.
	 */
	private void listDatasets() {
		Desktop desktop = getDesktop();
		String source = getClass().getName();
		JSONArray listed;
		try {
			listed = launcher.readDatasets();
		} catch (IOException exc) {
			Runnable report = () -> desktop.report(source, exc);
			Platform.runLater(report);
			return;
		}
		List<TrainingDialog.Dataset> datasets = TrainingDialog.readDatasets(listed);
		Runnable ask = () -> askRun(datasets);
		Platform.runLater(ask);
	}

	/**
	 * Asks for the run and opens its view in the active dock, ready to start.
	 * Without datasets, says so.
	 *
	 * @param datasets The datasets listed.
	 */
	private void askRun(List<TrainingDialog.Dataset> datasets) {
		Session session = Session.getMaster();
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		if (datasets.isEmpty()) {
			String message = session.getString(TradeTexts.Training.NO_DATASETS);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		TrainingDialog.Choice choice = TrainingDialog.ask(frame, launcher, datasets, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		TrainingDialog.Dataset dataset = choice.dataset();
		TrainingAverage average = choice.average();
		JSONObject averageJSON = (average != null ? average.toJSON() : null);
		Task run = new TaskTrainModel(launcher, dataset.kind(), dataset.name(), averageJSON, choice.settings(),
				choice.work());
		List<Task> tasks = List.of(run);
		String runText = session.getString(TradeTexts.Training.RUN_TITLE);
		StringBuilder title = new StringBuilder();
		title.append(runText);
		title.append(" ");
		title.append(dataset.name());
		if (average != null) {
			title.append(" ");
			title.append(average.getCode());
		}
		TaskGroup group = new TaskGroup(EXECUTION_KEY, title.toString(), tasks);
		String waiting = session.getString(TradeTexts.Training.RUN_WAITING);
		group.setCountingMessage(waiting);
		ExecutionView view = new ExecutionView(desktop, pool, group);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
