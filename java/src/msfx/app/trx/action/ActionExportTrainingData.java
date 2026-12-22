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

import java.util.List;

import msfx.app.trx.TRXApp;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.training.TaskExportTrainingData;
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

/**
 * Exports the data of the training to a dataset folder (see
 * {@link TaskExportTrainingData}). First stage, the scenario fixed in the
 * task; the action will offer the choices of the export when the rules to vary
 * it are set.
 * <p>
 * Each call opens the view of a new export, ready to start: the steps of the
 * export are written to its console, and a failure is shown in it. The pool
 * has one thread, so two exports never run at a time: a second one waits for
 * the first, and then fails because the dataset exists.
 *
 * @author Miquel Sas
 */
public class ActionExportTrainingData extends Action {

	/**
	 * The key of the executions.
	 */
	private static final String EXECUTION_KEY = "trx.export_training";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "EXPORT-TRAINING";

	/**
	 * The pool of the exports, created on the first call. Its thread ends when it
	 * stays idle.
	 */
	private TaskPool pool;

	/**
	 * @param desktop The desktop.
	 */
	public ActionExportTrainingData(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Opens the view of a new export in the active dock, ready to start.
	 */
	@Override
	protected void perform() {
		Session session = Session.getMaster();
		if (pool == null) {
			Log log = session.getLog();
			pool = new TaskPool(POOL_NAME, 1, log);
		}
		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		Task export = new TaskExportTrainingData(db);
		List<Task> tasks = List.of(export);
		String title = session.getString(TRXTexts.Training.EXPORT_TITLE);
		TaskGroup group = new TaskGroup(EXECUTION_KEY, title, tasks);
		Desktop desktop = getDesktop();
		ExecutionView view = new ExecutionView(desktop, pool, group);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
