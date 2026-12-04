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

package test.claude.task;

import java.util.ArrayList;
import java.util.List;

import msfx.lib.task.Execution;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import test.claude.Check;

/**
 * Tests of Task, TaskGroup and TaskPool: execution of collections and groups,
 * waiting or not, the cancel and failure broadcast of a group, and the
 * validations of the pool and the group.
 *
 * @author Miquel Sas
 */
public class TestTaskPool {

	/**
	 * A task that works in steps, checking the cancel request at each one, and
	 * that optionally fails at a given step.
	 */
	private static final class StepTask extends Task {
		/**
		 * The number of steps of the work.
		 */
		private final int steps;
		/**
		 * The step at which the task fails, or -1 not to fail.
		 */
		private final int failAt;
		/**
		 * The name of the thread that executed the task.
		 */
		private volatile String threadName;

		/**
		 * Creates the task.
		 *
		 * @param steps  The number of steps, of 10 ms each.
		 * @param failAt The step at which the task fails, or -1 not to fail.
		 */
		private StepTask(int steps, int failAt) {
			this.steps = steps;
			this.failAt = failAt;
		}

		/**
		 * Works in steps, stopping on a cancel request or failing at its step.
		 */
		@Override
		public void execute() throws Exception {
			threadName = Thread.currentThread().getName();
			for (int step = 0; step < steps; step++) {
				if (shouldCancel()) {
					setCancelled();
					return;
				}
				if (step == failAt) {
					throw new IllegalStateException("Failed on purpose");
				}
				Thread.sleep(10);
			}
		}
	}

	/**
	 * Runs the tests.
	 */
	public static void run() {
		Check.start("TestTaskPool");
		TaskPool pool = new TaskPool("TEST", 4);
		try {
			testCollection(pool);
			testSubmitWithoutWaiting(pool);
			testGroupFailure(pool);
			testGroupCancel(pool);
			testCancelTerminated(pool);
			testCancelBeforeStart(pool);
			testValidations(pool);
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			Check.report(false, "Interrupted", exc.toString(), "no interruption");
		} finally {
			pool.shutdown();
		}
	}

	/**
	 * Returns the states of the tasks, one per line.
	 *
	 * @param tasks The tasks.
	 * @return The states.
	 */
	private static String states(List<? extends Task> tasks) {
		StringBuilder b = new StringBuilder();
		for (Task task : tasks) {
			if (!b.isEmpty()) {
				b.append("\n");
			}
			String state;
			if (task.hasSucceeded()) {
				state = "SUCCEEDED";
			} else if (task.wasCancelled()) {
				state = "CANCELLED";
			} else if (task.hasFailed()) {
				state = "FAILED";
			} else if (task.isRunning()) {
				state = "RUNNING";
			} else {
				state = "READY";
			}
			b.append(state);
		}
		return b.toString();
	}

	/**
	 * A collection executed waiting: all the tasks succeed, on the threads of
	 * the pool.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCollection(TaskPool pool) throws InterruptedException {
		Check.section("Collection executed waiting");
		List<StepTask> tasks = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			tasks.add(new StepTask(3, -1));
		}
		pool.execute(tasks);
		String result = states(tasks);
		String expected = Check.lines("SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED");
		Check.equal("All succeeded", result, expected);

		boolean named = true;
		for (StepTask task : tasks) {
			named &= task.threadName.startsWith("TEST-THREAD-");
		}
		Check.equal("Threads named after the pool", Boolean.toString(named), "true");

		Execution empty = pool.submit(new ArrayList<Task>());
		boolean terminated = empty.hasTerminated();
		Check.equal("Empty collection terminated at once", Boolean.toString(terminated), "true");
	}

	/**
	 * A collection submitted without waiting: not terminated at once, terminated
	 * after waiting.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testSubmitWithoutWaiting(TaskPool pool) throws InterruptedException {
		Check.section("Collection submitted without waiting");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(20, -1));
		tasks.add(new StepTask(20, -1));
		Execution execution = pool.submit(tasks);
		boolean before = execution.hasTerminated();
		Check.equal("Not terminated after submit", Boolean.toString(before), "false");
		execution.await();
		boolean after = execution.hasTerminated();
		Check.equal("Terminated after await", Boolean.toString(after), "true");
		Check.equal("All succeeded", states(tasks), Check.lines("SUCCEEDED", "SUCCEEDED"));
	}

	/**
	 * A group where one task fails: the rest are cancelled, and the failed task
	 * does not get the cancel flag.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testGroupFailure(TaskPool pool) throws InterruptedException {
		Check.section("Group with a failure");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, 5));
		tasks.add(new StepTask(500, -1));
		TaskGroup group = new TaskGroup(tasks);
		pool.execute(group);
		Check.equal("Failed one, cancelled the rest", states(tasks), Check.lines("CANCELLED", "FAILED", "CANCELLED"));
		boolean flag = tasks.get(1).shouldCancel();
		Check.equal("The failed task has no cancel flag", Boolean.toString(flag), "false");
	}

	/**
	 * A group where one task is cancelled from outside while running: all are
	 * cancelled.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testGroupCancel(TaskPool pool) throws InterruptedException {
		Check.section("Group with a task cancelled from outside");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, -1));
		TaskGroup group = new TaskGroup(tasks);
		Execution execution = pool.submit(group);
		Thread.sleep(50);
		tasks.get(2).requestCancel();
		execution.await();
		Check.equal("All cancelled", states(tasks), Check.lines("CANCELLED", "CANCELLED", "CANCELLED"));
	}

	/**
	 * A cancel request on a terminated task of a group: it is ignored, and the
	 * rest of the group goes on.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCancelTerminated(TaskPool pool) throws InterruptedException {
		Check.section("Cancel on a terminated task of a group");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(1, -1));
		tasks.add(new StepTask(30, -1));
		TaskGroup group = new TaskGroup(tasks);
		Execution execution = pool.submit(group);
		Thread.sleep(100);
		StepTask finished = tasks.get(0);
		finished.requestCancel();
		boolean flag = finished.shouldCancel();
		Check.equal("The terminated task has no cancel flag", Boolean.toString(flag), "false");
		execution.await();
		Check.equal("The rest of the group succeeded", states(tasks), Check.lines("SUCCEEDED", "SUCCEEDED"));
	}

	/**
	 * A group cancelled before it is submitted: all the tasks end CANCELLED
	 * without doing the work.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCancelBeforeStart(TaskPool pool) throws InterruptedException {
		Check.section("Group cancelled before the start");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, -1));
		TaskGroup group = new TaskGroup(tasks);
		group.requestCancel();
		pool.execute(group);
		Check.equal("All cancelled", states(tasks), Check.lines("CANCELLED", "CANCELLED"));
		boolean started = tasks.get(0).getTimeStart() != null;
		Check.equal("The work was not started", Boolean.toString(started), "false");
	}

	/**
	 * The validations of the pool and the group.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testValidations(TaskPool pool) throws InterruptedException {
		Check.section("Validations");

		StepTask grouped = new StepTask(1, -1);
		TaskGroup group = new TaskGroup();
		group.add(grouped);
		List<Task> loose = new ArrayList<>();
		loose.add(grouped);
		Check.Action submitGrouped = () -> pool.submit(loose);
		Check.error("A task of a group submitted loose", IllegalArgumentException.class, submitGrouped);

		Check.Action addTwice = () -> group.add(grouped);
		Check.error("A task added twice", IllegalStateException.class, addTwice);
		TaskGroup other = new TaskGroup();
		Check.Action addOther = () -> other.add(grouped);
		Check.error("A task added to a second group", IllegalStateException.class, addOther);

		List<StepTask> done = new ArrayList<>();
		done.add(new StepTask(1, -1));
		pool.execute(done);
		Check.Action resubmit = () -> pool.submit(done);
		Check.error("A terminated task submitted again", IllegalStateException.class, resubmit);

		Check.Action badSize = () -> new TaskPool("BAD", 0);
		Check.error("Pool size zero", IllegalArgumentException.class, badSize);
	}
}
