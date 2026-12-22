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

import msfx.app.trx.TRXTexts;
import msfx.lib.app.Session;
import msfx.lib.log.Log;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;

/**
 * Opens the view of a sample execution, to try the view of the long
 * executions: a task that counts its steps, then loops over them with a short
 * sleep, writing each one to the console, until it ends or the user stops it.
 * Each call opens a new view, so several samples can run at a time. First
 * stage, a sample.
 *
 * @author Miquel Sas
 */
public class ActionSampleTask extends Action {

	/**
	 * The sample task: determinate, a number of steps with a sleep each.
	 */
	private static final class SampleTask extends Task {
		/**
		 * The number of steps.
		 */
		private static final int STEPS = 300;
		/**
		 * The sleep of each step, in milliseconds.
		 */
		private static final long SLEEP_MILLIS = 100;

		/**
		 * Creates the task, determinate.
		 */
		private SampleTask() {
			super(false);
		}

		/**
		 * Returns the number of steps, and tells it in the console.
		 */
		@Override
		protected long calculateTotalWork() throws Exception {
			StringBuilder line = new StringBuilder();
			line.append("Counted ");
			line.append(STEPS);
			line.append(" steps");
			notifyConsole(line.toString());
			return STEPS;
		}

		/**
		 * Loops over the steps, sleeping at each one, and writes each step to the
		 * message and the console. Stops gracefully on a cancel request.
		 */
		@Override
		public void execute() throws Exception {
			notifyConsole("Started");
			for (int step = 1; step <= STEPS; step++) {
				if (shouldCancel()) {
					StringBuilder line = new StringBuilder();
					line.append("Stopped before step ");
					line.append(step);
					notifyConsole(line.toString());
					setCancelled();
					return;
				}
				Thread.sleep(SLEEP_MILLIS);
				StringBuilder text = new StringBuilder();
				text.append("Step ");
				text.append(step);
				text.append(" of ");
				text.append(STEPS);
				String stepText = text.toString();
				StringBuilder message = new StringBuilder();
				message.append(stepText);
				message.append(", a long message that describes in detail the work being done,");
				message.append(" as a real process does with the names of its files or tables");
				String messageText = message.toString();
				notifyMessage(messageText);
				notifyConsole(stepText);
				notifyStep();
			}
			notifyConsole("Done");
		}
	}

	/**
	 * The key of the executions.
	 */
	private static final String EXECUTION_KEY = "trx.sample_task";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "SAMPLE-TASK";
	/**
	 * The number of threads of the pool, the samples that run at a time.
	 */
	private static final int POOL_SIZE = 4;

	/**
	 * The pool of the samples, created on the first call. Its threads end when
	 * they stay idle.
	 */
	private TaskPool pool;

	/**
	 * @param desktop The desktop.
	 */
	public ActionSampleTask(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Opens the view of a new sample execution in the active dock, ready to
	 * start.
	 */
	@Override
	protected void perform() {
		Session session = Session.getMaster();
		if (pool == null) {
			Log log = session.getLog();
			pool = new TaskPool(POOL_NAME, POOL_SIZE, log);
		}
		Task task = new SampleTask();
		List<Task> tasks = List.of(task);
		String title = session.getString(TRXTexts.Sample.TASK_TITLE);
		TaskGroup group = new TaskGroup(EXECUTION_KEY, title, tasks);
		Desktop desktop = getDesktop();
		ExecutionView view = new ExecutionView(desktop, pool, group);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
