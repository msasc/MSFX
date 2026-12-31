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
package msfx.app.trx.action;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.app.trx.TRXApp;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.trading.PriceDataset;
import msfx.app.trx.trading.SimulationDialog;
import msfx.app.trx.trading.TaskSimulateRules;
import msfx.app.trx.trading.TradingParameters;
import msfx.app.trx.training.PythonLauncher;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.log.Log;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;
import msfx.lib.util.json.JSONArray;

/**
 * Simulates the simple trading rules in Python: lists the datasets with the
 * launcher and reads the trading parameters, in the background, then asks for
 * the dataset, the distances of the orders and the multiplier of the costs (see
 * {@link SimulationDialog}), and opens the view of the simulation, ready to
 * start (see {@link TaskSimulateRules}). Each call opens a new view; the pool
 * runs one simulation at a time. The dialog opens on the simulation prepared
 * last.
 *
 * @author Miquel Sas
 */
public class ActionSimulateRules extends Action {

	/**
	 * The key of the executions.
	 */
	private static final String EXECUTION_KEY = "trx.simulate_rules";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "SIMULATE-RULES";
	/**
	 * The name of the thread that lists the datasets.
	 */
	private static final String LIST_THREAD = "SIMULATE-DATASETS";

	/**
	 * The launcher, created on the first call.
	 */
	private PythonLauncher launcher;
	/**
	 * The pool of the simulations, created on the first call. Its thread ends
	 * when it stays idle.
	 */
	private TaskPool pool;
	/**
	 * The simulation prepared last, or null.
	 */
	private SimulationDialog.Choice lastChoice;

	/**
	 * @param desktop The desktop.
	 */
	public ActionSimulateRules(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Lists the datasets and reads the parameters in the background; the dialog
	 * opens once they are read.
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
			pool = new TaskPool(POOL_NAME, 1, log);
		}
		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		Runnable list = () -> listDatasets(db);
		Thread thread = new Thread(list, LIST_THREAD);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Lists the datasets and reads the parameters, in the thread of the list, and
	 * asks for the simulation in the JavaFX thread; a failure is reported on the
	 * desktop.
	 *
	 * @param db The engine of the application database.
	 */
	private void listDatasets(DBEngine db) {
		Desktop desktop = getDesktop();
		String source = getClass().getName();
		JSONArray listed;
		List<TradingParameters> parameters;
		try {
			parameters = TradingParameters.readAll(db);
			listed = launcher.readDatasets();
		} catch (IOException | SQLException exc) {
			Runnable report = () -> desktop.report(source, exc);
			Platform.runLater(report);
			return;
		}
		List<PriceDataset> datasets = PriceDataset.readAll(listed);
		Runnable ask = () -> askSimulation(datasets, parameters);
		Platform.runLater(ask);
	}

	/**
	 * Asks for the simulation and opens its view in the active dock, ready to
	 * start. Without datasets of prices, says so.
	 *
	 * @param datasets   The datasets of prices.
	 * @param parameters The parameters of every instrument that has them.
	 */
	private void askSimulation(List<PriceDataset> datasets, List<TradingParameters> parameters) {
		Session session = Session.getMaster();
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		if (datasets.isEmpty()) {
			String message = session.getString(TRXTexts.Trading.NO_DATASETS);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		SimulationDialog.Choice choice = SimulationDialog.ask(frame, datasets, parameters, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		Task simulation = new TaskSimulateRules(launcher, choice);
		List<Task> tasks = List.of(simulation);
		String simulateText = session.getString(TRXTexts.Trading.SIMULATE_TITLE);
		StringBuilder title = new StringBuilder();
		title.append(simulateText);
		title.append(" ");
		title.append(choice.dataset().name());
		TaskGroup group = new TaskGroup(EXECUTION_KEY, title.toString(), tasks);
		ExecutionView view = new ExecutionView(desktop, pool, group);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
