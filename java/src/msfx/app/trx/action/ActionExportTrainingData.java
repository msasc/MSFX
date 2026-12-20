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

import javafx.application.Platform;
import msfx.app.trx.TRXApp;
import msfx.app.trx.training.TaskExportTrainingData;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.log.Log;
import msfx.lib.task.Execution;
import msfx.lib.task.ExecutionState;
import msfx.lib.task.Snapshot;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;

/**
 * Exports the data of the training to a dataset folder (see
 * {@link TaskExportTrainingData}). First stage, the scenario fixed in the
 * task; the action will offer the choices of the export when the rules to vary
 * it are set.
 * <p>
 * The export runs in a pool, without a progress window: the task prints its
 * steps to the standard output. A thread waits for the end, prints the outcome
 * and, if the task failed, reports its exception on the desktop.
 *
 * @author Miquel Sas
 */
public class ActionExportTrainingData extends Action {

	/**
	 * The key of the execution.
	 */
	private static final String EXECUTION_KEY = "trx.export_training";
	/**
	 * The title of the execution.
	 */
	private static final String EXECUTION_TITLE = "Export of the training data";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "EXPORT-TRAINING";
	/**
	 * The name of the thread that waits for the end.
	 */
	private static final String WAITER_NAME = "EXPORT-TRAINING-WAITER";

	/**
	 * The execution of the last export, null if none was launched, to refuse a
	 * second one while it runs.
	 */
	private Execution execution;

	/**
	 * @param desktop The desktop.
	 */
	public ActionExportTrainingData(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Launches the export, without waiting for it.
	 *
	 * @throws IllegalStateException If an export is already running.
	 */
	@Override
	protected void perform() {
		if (execution != null && !execution.hasTerminated()) {
			throw new IllegalStateException("The export of the training data is already running");
		}
		Session session = Session.getMaster();
		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		Task export = new TaskExportTrainingData(db);
		List<Task> tasks = List.of(export);
		Log log = session.getLog();
		TaskPool pool = new TaskPool(POOL_NAME, 1, log);
		TaskGroup group = new TaskGroup(EXECUTION_KEY, EXECUTION_TITLE, tasks);
		long timeStart = System.nanoTime();
		Execution started = pool.submit(group);
		pool.shutdown();
		execution = started;

		StringBuilder msg = new StringBuilder();
		msg.append(EXECUTION_TITLE);
		msg.append(" started");
		System.out.println(msg);
		log.info(getClass().getName(), msg.toString());

		Runnable waiter = () -> awaitEnd(started, export, timeStart);
		Thread thread = new Thread(waiter, WAITER_NAME);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Waits for the end of the export, in the thread of the waiter, prints the
	 * outcome and, if the task failed, reports its exception on the desktop,
	 * from the JavaFX thread.
	 *
	 * @param started   The execution.
	 * @param export    The task of the export.
	 * @param timeStart The start, from {@link System#nanoTime()}.
	 */
	private void awaitEnd(Execution started, Task export, long timeStart) {
		try {
			started.await();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			return;
		}
		long seconds = (System.nanoTime() - timeStart) / 1000000000L;
		Snapshot snapshot = started.getSnapshot();
		ExecutionState state = snapshot.getState();
		StringBuilder msg = new StringBuilder();
		msg.append(EXECUTION_TITLE);
		msg.append(" ended ");
		msg.append(state);
		msg.append(" in ");
		msg.append(seconds);
		msg.append(" s");
		System.out.println(msg);
		Session session = Session.getMaster();
		Log log = session.getLog();
		log.info(getClass().getName(), msg.toString());

		Exception failure = export.getException();
		if (failure != null) {
			String source = getClass().getName();
			Runnable report = () -> getDesktop().report(source, failure);
			Platform.runLater(report);
		}
	}
}
