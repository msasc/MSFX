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

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import msfx.lib.log.Level;
import msfx.lib.log.Log;
import msfx.lib.task.ConsoleLines;
import msfx.lib.task.Execution;
import msfx.lib.task.Snapshot;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import test.claude.Check;

/**
 * Tests of Task, TaskGroup and TaskPool: execution of collections and groups,
 * waiting or not, the cancel and failure broadcast of a group, the counting
 * phase, the progress followed through the snapshot of the execution, the
 * console, the total revised by the tasks, and the validations of the pool and
 * the group.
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
			super(true);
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
	 * A determinate task that counts its total work, recording how many times it
	 * counted, how many tasks of its group had started when it counted, the total
	 * it read in the before hook and whether it did the work. The count can be
	 * slow or fail, and it notifies a step and a message, which must be ignored
	 * while counting. The work can be slow.
	 */
	private static final class CountTask extends Task {
		/**
		 * The total the calculation returns.
		 */
		private final long total;
		/**
		 * The time the count takes, in milliseconds.
		 */
		private final long countMillis;
		/**
		 * The time each unit of work takes, in milliseconds.
		 */
		private final long unitMillis;
		/**
		 * True to make the count fail.
		 */
		private final boolean countFails;
		/**
		 * The number of tasks of the group started, shared by the tasks of the
		 * group.
		 */
		private final AtomicInteger started;
		/**
		 * The number of times the total was calculated.
		 */
		private final AtomicInteger counted = new AtomicInteger(0);
		/**
		 * The number of tasks of the group started when the total was calculated,
		 * -1 if not calculated.
		 */
		private volatile int startedWhenCounted = -1;
		/**
		 * The total read in the before hook, -1 if not read.
		 */
		private volatile long totalInBefore = -1;
		/**
		 * True if the work was done.
		 */
		private volatile boolean worked = false;

		/**
		 * Creates a task with a quick count that does not fail.
		 *
		 * @param total The total the calculation returns.
		 */
		private CountTask(long total) {
			this(total, 0, 0, false, new AtomicInteger(0));
		}

		/**
		 * Creates a task with a slow count and a slow work.
		 *
		 * @param total       The total the calculation returns.
		 * @param countMillis The time the count takes, in milliseconds.
		 * @param unitMillis  The time each unit of work takes, in milliseconds.
		 */
		private CountTask(long total, long countMillis, long unitMillis) {
			this(total, countMillis, unitMillis, false, new AtomicInteger(0));
		}

		/**
		 * Creates a task with a quick work.
		 *
		 * @param total       The total the calculation returns.
		 * @param countMillis The time the count takes, in milliseconds.
		 * @param countFails  True to make the count fail.
		 * @param started     The number of tasks of the group started, shared.
		 */
		private CountTask(long total, long countMillis, boolean countFails, AtomicInteger started) {
			this(total, countMillis, 0, countFails, started);
		}

		/**
		 * Creates the task.
		 *
		 * @param total       The total the calculation returns.
		 * @param countMillis The time the count takes, in milliseconds.
		 * @param unitMillis  The time each unit of work takes, in milliseconds.
		 * @param countFails  True to make the count fail.
		 * @param started     The number of tasks of the group started, shared.
		 */
		private CountTask(long total, long countMillis, long unitMillis, boolean countFails, AtomicInteger started) {
			super(false);
			this.total = total;
			this.countMillis = countMillis;
			this.unitMillis = unitMillis;
			this.countFails = countFails;
			this.started = started;
		}

		/**
		 * Counts, recording the call, after waiting the time of the count. It
		 * notifies a step and a message, which the group must ignore.
		 */
		@Override
		protected long calculateTotalWork() throws Exception {
			counted.incrementAndGet();
			startedWhenCounted = started.get();
			notifyStep();
			notifyMessage("Counted by the task");
			Thread.sleep(countMillis);
			if (countFails) {
				throw new SQLException("Count failed on purpose");
			}
			return total;
		}

		/**
		 * Records the start and reads the total, as a task that sizes what it
		 * prepares.
		 */
		@Override
		protected void beforeExecute() throws Exception {
			started.incrementAndGet();
			totalInBefore = getTotalWork();
		}

		/**
		 * Records that the work was done, notifying a message at the start, one
		 * step per unit of the total and a final message.
		 */
		@Override
		public void execute() throws Exception {
			worked = true;
			notifyMessage("Working");
			long units = getTotalWork();
			for (long unit = 0; unit < units; unit++) {
				if (unitMillis > 0) {
					Thread.sleep(unitMillis);
				}
				notifyStep();
			}
			notifyMessage("Count task done");
		}
	}

	/**
	 * An indeterminate task that notifies a step, which it must not do.
	 */
	private static final class WrongStepTask extends Task {
		/**
		 * Creates the task, indeterminate.
		 */
		private WrongStepTask() {
			super(true);
		}

		/**
		 * Notifies a step, which fails.
		 */
		@Override
		public void execute() throws Exception {
			notifyStep();
		}
	}

	/**
	 * An indeterminate task that runs a subtask in a pool and waits for it,
	 * either submitting and awaiting or executing.
	 */
	private static final class NestedTask extends Task {
		/**
		 * The pool where the subtask runs.
		 */
		private final TaskPool subPool;
		/**
		 * True to execute the subtask, false to submit it and await.
		 */
		private final boolean execute;
		/**
		 * The subtask.
		 */
		private final StepTask subtask = new StepTask(1, -1);
		/**
		 * The execution of the subtask, when submitted.
		 */
		private volatile Execution subExecution;

		/**
		 * Creates the task.
		 *
		 * @param subPool The pool where the subtask runs.
		 * @param execute True to execute the subtask, false to submit and await.
		 */
		private NestedTask(TaskPool subPool, boolean execute) {
			super(true);
			this.subPool = subPool;
			this.execute = execute;
		}

		/**
		 * Runs the subtask and waits for it.
		 */
		@Override
		public void execute() throws Exception {
			if (execute) {
				subPool.execute("SUB", "Subtask", subtask);
			} else {
				subExecution = subPool.submit("SUB", "Subtask", subtask);
				subExecution.await();
			}
		}
	}

	/**
	 * An indeterminate task that writes to its log, and whose after hook fails.
	 */
	private static final class LoggingTask extends Task {
		/**
		 * Creates the task, indeterminate.
		 */
		private LoggingTask() {
			super(true);
		}

		/**
		 * Writes an information entry.
		 */
		@Override
		public void execute() throws Exception {
			getLog().info("LoggingTask", "Working");
		}

		/**
		 * Fails, as a bug in the hook would.
		 */
		@Override
		protected void afterExecute() {
			throw new IllegalStateException("After hook bug");
		}
	}

	/**
	 * A determinate task that writes numbered lines to the console, one per unit
	 * of work, and one more line when it is counted.
	 */
	private static final class ConsoleTask extends Task {
		/**
		 * The name of the task, the start of its lines.
		 */
		private final String name;
		/**
		 * The number of lines to write in the work.
		 */
		private final int lines;

		/**
		 * Creates the task.
		 *
		 * @param name  The name, the start of its lines.
		 * @param lines The number of lines to write in the work.
		 */
		private ConsoleTask(String name, int lines) {
			super(false);
			this.name = name;
			this.lines = lines;
		}

		/**
		 * Writes the counting line and returns the number of lines.
		 */
		@Override
		protected long calculateTotalWork() throws Exception {
			StringBuilder line = new StringBuilder();
			line.append(name);
			line.append("-count");
			notifyConsole(line.toString());
			return lines;
		}

		/**
		 * Writes the lines, name-0, name-1..., and a null line at the end.
		 */
		@Override
		public void execute() throws Exception {
			for (int i = 0; i < lines; i++) {
				StringBuilder line = new StringBuilder();
				line.append(name);
				line.append("-");
				line.append(i);
				notifyConsole(line.toString());
				notifyStep();
			}
			notifyConsole(null);
		}
	}

	/**
	 * A determinate task that revises its total in its work: it does some steps,
	 * revises the total, and optionally waits for a latch before ending, so that
	 * the progress can be read while it runs.
	 */
	private static final class ReviseTask extends Task {
		/**
		 * The total counted.
		 */
		private final long total;
		/**
		 * The steps done before the revision.
		 */
		private final int steps;
		/**
		 * The total revised.
		 */
		private final long revised;
		/**
		 * The latch to wait for after the revision, or null not to wait.
		 */
		private final CountDownLatch hold;

		/**
		 * Creates the task.
		 *
		 * @param total   The total counted.
		 * @param steps   The steps done before the revision.
		 * @param revised The total revised.
		 * @param hold    The latch to wait for after the revision, or null.
		 */
		private ReviseTask(long total, int steps, long revised, CountDownLatch hold) {
			super(false);
			this.total = total;
			this.steps = steps;
			this.revised = revised;
			this.hold = hold;
		}

		/**
		 * Returns the total counted.
		 */
		@Override
		protected long calculateTotalWork() throws Exception {
			return total;
		}

		/**
		 * Does the steps, revises the total and waits for the latch, if any.
		 */
		@Override
		public void execute() throws Exception {
			for (int i = 0; i < steps; i++) {
				notifyStep();
			}
			reviseTotalWork(revised);
			if (hold != null) {
				hold.await();
			}
		}

		/**
		 * Revises the total from outside the work, to test the validations.
		 *
		 * @param newTotal The new total.
		 */
		private void revise(long newTotal) {
			reviseTotalWork(newTotal);
		}

		/**
		 * @return The total kept by the task, or -1 if it can not be given.
		 */
		private long getTotalWorkKept() {
			try {
				long kept = getTotalWork();
				return kept;
			} catch (Exception exc) {
				return -1;
			}
		}
	}

	/**
	 * An indeterminate task that tries to revise a total it does not have.
	 */
	private static final class IndeterminateReviseTask extends Task {
		/**
		 * Creates the task, indeterminate.
		 */
		private IndeterminateReviseTask() {
			super(true);
		}

		/**
		 * Does nothing.
		 */
		@Override
		public void execute() throws Exception {
		}

		/**
		 * Revises the total.
		 *
		 * @param newTotal The new total.
		 */
		private void revise(long newTotal) {
			reviseTotalWork(newTotal);
		}
	}

	/**
	 * A log that keeps its entries as text.
	 */
	private static final class CapturingLog implements Log {
		/**
		 * The entries, one per line: level, source, message and exception.
		 */
		private final List<String> entries = new CopyOnWriteArrayList<>();

		/**
		 * Keeps the entry.
		 */
		@Override
		public void log(Level level, String source, String message, Throwable exception) {
			StringBuilder entry = new StringBuilder();
			entry.append(level);
			entry.append(" ");
			entry.append(source);
			entry.append(" ");
			entry.append(message);
			if (exception != null) {
				entry.append(" ");
				entry.append(exception.getMessage());
			}
			entries.add(entry.toString());
		}
	}

	/**
	 * The log of the pool: given to its tasks, and written when a hook fails.
	 *
	 * @throws InterruptedException If interrupted.
	 */
	private static void testLog() throws InterruptedException {
		Check.section("Log of the pool");
		CapturingLog log = new CapturingLog();
		TaskPool logged = new TaskPool("LOGGED", 1, log);
		try {
			LoggingTask task = new LoggingTask();
			logged.execute("LOG", "Logging task", task);
			String entries = String.join("\n", log.entries);
			StringBuilder expected = new StringBuilder();
			expected.append("INFO LoggingTask Working\n");
			expected.append("ERROR ");
			expected.append(LoggingTask.class.getName());
			expected.append(" The after hook of the task failed After hook bug");
			Check.equal("The task writes to the log of the pool, and the failed hook", entries, expected.toString());
			Check.equal("The failed hook does not change the outcome", states(List.of(task)), "SUCCEEDED");
		} finally {
			logged.shutdown();
		}
	}

	/**
	 * Runs the tests.
	 */
	public static void run() {
		Check.start("TestTaskPool");
		TaskPool pool = new TaskPool("TEST", 4);
		try {
			testTotalWork(pool);
			testCountingPhase(pool);
			testSingleTask(pool);
			testMessages(pool);
			testFailedCount(pool);
			testShutdownWhileCounting();
			testProgress(pool);
			testCollection(pool);
			testSubmitWithoutWaiting(pool);
			testGroupFailure(pool);
			testGroupCancel(pool);
			testCancelExecution(pool);
			testCancelWhileCounting(pool);
			testCancelTerminated(pool);
			testCancelBeforeStart(pool);
			testNestedWaiting(pool);
			testValidations(pool);
			testLog();
			testConsole(pool);
			testConsoleLimit(pool);
			testConsoleWriters(pool);
			testRevisedTotal(pool);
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
	 * Tells whether a snapshot has no estimates.
	 *
	 * @param snapshot The snapshot.
	 * @return True if the estimated and pending durations and the expected end
	 *         are null.
	 */
	private static boolean noEstimates(Snapshot snapshot) {
		boolean noEstimated = (snapshot.getEstimatedDuration() == null);
		boolean noPending = (snapshot.getPendingDuration() == null);
		boolean noEnd = (snapshot.getExpectedEndTime() == null);
		return noEstimated && noPending && noEnd;
	}

	/**
	 * The total work: calculated once, before the start and read again in the
	 * before hook, and the errors of a task that does not count or counts a
	 * negative total.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testTotalWork(TaskPool pool) throws InterruptedException {
		Check.section("Total work");
		CountTask task = new CountTask(120);
		String before = "";
		try {
			long total = task.getTotalWork();
			before = Long.toString(total);
		} catch (Exception exc) {
			before = exc.toString();
		}
		Check.equal("Total before the start", before, "120");
		pool.execute("TOTAL", "Total work", task);
		Check.equal("Total read in the before hook", Long.toString(task.totalInBefore), "120");
		Check.equal("Calculated once", Integer.toString(task.counted.get()), "1");

		StepTask notCounting = new StepTask(1, -1);
		Check.Action noCount = () -> notCounting.getTotalWork();
		Check.error("A task that does not count", IllegalStateException.class, noCount);
		CountTask negative = new CountTask(-1);
		Check.Action negativeCount = () -> negative.getTotalWork();
		Check.error("A negative total", IllegalStateException.class, negativeCount);
	}

	/**
	 * The counting phase of a determinate group: submit returns before the counts
	 * end, with the progress started; while counting, the snapshot shows the
	 * counting message and the tasks counted, without estimates, ignoring the
	 * steps the tasks notify from their count; every task is counted before any
	 * task starts, and each count runs once. Once ended, the snapshot keeps the
	 * start, shows the processing message, ignoring the messages of the tasks,
	 * and the sum of the totals.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCountingPhase(TaskPool pool) throws InterruptedException {
		Check.section("Counting phase");
		AtomicInteger started = new AtomicInteger(0);
		List<CountTask> counts = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			counts.add(new CountTask(10 + i, 100, false, started));
		}
		TaskGroup group = new TaskGroup("COUNTING", "Counting phase", counts);

		long before = System.nanoTime();
		Execution execution = pool.submit(group);
		long submitMillis = (System.nanoTime() - before) / 1_000_000;
		boolean quick = (submitMillis < 50);
		Check.equal("Submit returns before the counts end", Boolean.toString(quick), "true");
		boolean terminated = execution.hasTerminated();
		Check.equal("Not terminated while counting", Boolean.toString(terminated), "false");

		// Four counts of 100 ms running on the four threads: none has ended yet.
		Thread.sleep(50);
		Snapshot counting = execution.getSnapshot();
		boolean startedFirst = (counting.getStartTime() != null);
		Check.equal("Started when counting", Boolean.toString(startedFirst), "true");
		Check.equal("Title", counting.getTitle(), "Counting phase");
		Check.equal("Counting message", counting.getMessage(), TaskGroup.COUNTING_MESSAGE);
		Check.equal("Counting state", counting.getState().name(), "COUNTING");
		Check.equal("Counting, tasks to count", Long.toString(counting.getTotalWork()), "6");
		Check.equal("Counting, steps of the counts ignored", Long.toString(counting.getWorkDone()), "0");
		Check.equal("Counting, no estimates", Boolean.toString(noEstimates(counting)), "true");
		execution.await();

		Check.equal("All succeeded", states(counts), Check.lines("SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED",
				"SUCCEEDED", "SUCCEEDED"));
		boolean countedFirst = true;
		boolean once = true;
		boolean read = true;
		for (int i = 0; i < counts.size(); i++) {
			CountTask task = counts.get(i);
			countedFirst &= (task.startedWhenCounted == 0);
			once &= (task.counted.get() == 1);
			read &= (task.totalInBefore == 10 + i);
		}
		Check.equal("Counted before any task started", Boolean.toString(countedFirst), "true");
		Check.equal("Each count ran once", Boolean.toString(once), "true");
		Check.equal("Each task read its own count", Boolean.toString(read), "true");

		Snapshot last = execution.getSnapshot();
		boolean sameStart = last.getStartTime().equals(counting.getStartTime());
		Check.equal("Same start across the phases", Boolean.toString(sameStart), "true");
		Check.equal("Final state", last.getState().name(), "SUCCEEDED");
		Check.equal("Final message", last.getMessage(), "Execution succeeded");
		boolean noFailure = (last.getFailure() == null);
		Check.equal("No failure when succeeded", Boolean.toString(noFailure), "true");
		Check.equal("Total, the sum of the counts", Long.toString(last.getTotalWork()), "75");
		Check.equal("Work done, the steps notified", Long.toString(last.getWorkDone()), "75");
		Check.equal("Ended", Boolean.toString(last.hasEnded()), "true");
		boolean actual = last.getEstimatedDuration().equals(last.getElapsedDuration());
		Check.equal("Once ended, the estimate is the actual", Boolean.toString(actual), "true");
		boolean countingIncluded = (last.getElapsedDuration().toMillis() >= 200);
		Check.equal("Elapsed includes the counting", Boolean.toString(countingIncluded), "true");
	}

	/**
	 * A group of a single task, with a slow count and a slow work: its messages
	 * are shown while processing, but not while counting; the estimate while
	 * processing is projected from the rate of the processing alone, plus the
	 * time spent counting.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testSingleTask(TaskPool pool) throws InterruptedException {
		Check.section("Single task, counting and processing");
		// Counting 300 ms, then 10 units of 30 ms.
		CountTask task = new CountTask(10, 300, 30);
		Execution execution = pool.submit("SINGLE", "Single task", task);
		Snapshot first = execution.getSnapshot();
		boolean startedFirst = (first.getStartTime() != null);
		Check.equal("Started when submit returns", Boolean.toString(startedFirst), "true");

		Thread.sleep(150);
		Snapshot counting = execution.getSnapshot();
		Check.equal("Counting, the task's message ignored", counting.getMessage(), TaskGroup.COUNTING_MESSAGE);
		Check.equal("Counting, tasks to count", Long.toString(counting.getTotalWork()), "1");
		Check.equal("Counting, the task's step ignored", Long.toString(counting.getWorkDone()), "0");
		Check.equal("Counting, no estimates", Boolean.toString(noEstimates(counting)), "true");

		// About 150 ms into the processing, half the work done: the estimate is
		// about 450 + 150 = 600 ms. With the counting in the rate it would be about
		// 450 * 2 = 900 ms.
		Thread.sleep(300);
		Snapshot processing = execution.getSnapshot();
		Check.equal("Processing, the task's message", processing.getMessage(), "Working");
		Check.equal("Running state", processing.getState().name(), "RUNNING");
		Check.equal("Processing, the total of the task", Long.toString(processing.getTotalWork()), "10");
		boolean sameStart = processing.getStartTime().equals(first.getStartTime());
		Check.equal("Same start across the phases", Boolean.toString(sameStart), "true");
		Duration estimated = processing.getEstimatedDuration();
		long estimatedMillis = -1;
		if (estimated != null) {
			estimatedMillis = estimated.toMillis();
		}
		long elapsedMillis = processing.getElapsedDuration().toMillis();
		boolean fromProcessing = (estimatedMillis >= elapsedMillis && estimatedMillis < 800);
		StringBuilder result = new StringBuilder();
		result.append(fromProcessing);
		result.append(" (estimated ");
		result.append(estimatedMillis);
		result.append(" ms, elapsed ");
		result.append(elapsedMillis);
		result.append(" ms)");
		StringBuilder expected = new StringBuilder();
		expected.append(true);
		expected.append(" (estimated ");
		expected.append(estimatedMillis);
		expected.append(" ms, elapsed ");
		expected.append(elapsedMillis);
		expected.append(" ms)");
		Check.equal("Estimate on the rate of the processing", result.toString(), expected.toString());
		boolean expectedEnd = (processing.getExpectedEndTime() != null);
		Check.equal("Expected end while processing", Boolean.toString(expectedEnd), "true");

		execution.await();
		Snapshot last = execution.getSnapshot();
		Check.equal("Final state", last.getState().name(), "SUCCEEDED");
		Check.equal("Final message, in place of the task's", last.getMessage(), "Execution succeeded");
		Check.equal("Work done", Long.toString(last.getWorkDone()), "10");
		Check.equal("Ended", Boolean.toString(last.hasEnded()), "true");
		boolean nothingPending = Duration.ZERO.equals(last.getPendingDuration());
		Check.equal("Nothing pending once ended", Boolean.toString(nothingPending), "true");
		boolean endExpected = last.getEndTime().equals(last.getExpectedEndTime());
		Check.equal("Expected end, the end once ended", Boolean.toString(endExpected), "true");
	}

	/**
	 * The messages of a group: the defaults, and the counting and processing
	 * messages set on the group, shown in each phase, with the messages of the
	 * tasks ignored; once ended, the final message.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testMessages(TaskPool pool) throws InterruptedException {
		Check.section("Messages of a group");
		// Counting 100 ms, then 10 units of 20 ms.
		CountTask first = new CountTask(10, 100, 20);
		CountTask second = new CountTask(10, 100, 20);
		TaskGroup group = new TaskGroup("MESSAGES", "Messages", List.of(first, second));
		Check.equal("Default counting message", group.getCountingMessage(), "Counting...");
		Check.equal("Default processing message", group.getProcessingMessage(), "Processing...");
		Check.equal("Default cancelling message", group.getCancellingMessage(), "Cancelling...");
		group.setCountingMessage("Counting the records");
		group.setProcessingMessage("Copying the records");
		Execution execution = pool.submit(group);
		Thread.sleep(50);
		Snapshot counting = execution.getSnapshot();
		Check.equal("Counting message set", counting.getMessage(), "Counting the records");
		Thread.sleep(150);
		Snapshot processing = execution.getSnapshot();
		Check.equal("Processing message set, tasks' ignored", processing.getMessage(), "Copying the records");
		execution.await();
		Snapshot last = execution.getSnapshot();
		Check.equal("Final message", last.getMessage(), "Execution succeeded");
	}

	/**
	 * A failed count: its task ends FAILED with the exception of the count,
	 * without times nor work and without the cancel flag; the rest of the group
	 * end CANCELLED without doing the work, and the progress ends.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testFailedCount(TaskPool pool) throws InterruptedException {
		Check.section("Failed count");
		AtomicInteger started = new AtomicInteger(0);
		CountTask first = new CountTask(10, 100, false, started);
		CountTask failing = new CountTask(10, 10, true, started);
		CountTask last = new CountTask(10, 100, false, started);
		TaskGroup group = new TaskGroup("FAILED", "Failed count", List.of(first, failing, last));
		Execution execution = pool.submit(group);
		execution.await();

		Check.equal("Failed one, cancelled the rest", states(List.of(first, failing, last)),
				Check.lines("CANCELLED", "FAILED", "CANCELLED"));
		Exception exc = failing.getException();
		boolean sqlException = (exc instanceof SQLException);
		Check.equal("The exception of the count is kept", Boolean.toString(sqlException), "true");
		boolean noTimes = (failing.getTimeStart() == null && failing.getTimeEnd() == null);
		Check.equal("The failed task never started", Boolean.toString(noTimes), "true");
		boolean flag = failing.shouldCancel();
		Check.equal("The failed task has no cancel flag", Boolean.toString(flag), "false");
		boolean worked = (first.worked || failing.worked || last.worked);
		Check.equal("No work was done", Boolean.toString(worked), "false");
		Check.equal("No task started", Integer.toString(started.get()), "0");
		Snapshot snapshot = execution.getSnapshot();
		Check.equal("The progress ended", Boolean.toString(snapshot.hasEnded()), "true");
		Check.equal("Cancel requested by the failure", Boolean.toString(snapshot.isCancelRequested()), "true");
		Check.equal("No processing, the tasks to count", Long.toString(snapshot.getTotalWork()), "3");
		Check.equal("Final state", snapshot.getState().name(), "FAILED");
		Check.equal("Final message", snapshot.getMessage(), "Execution failed");
		boolean cause = (snapshot.getFailure() == failing.getException());
		Check.equal("Failure, the exception of the count", Boolean.toString(cause), "true");
	}

	/**
	 * The progress of an indeterminate group, whose determinate tasks are not
	 * counted by the pool and whose work is ignored; an indeterminate task that
	 * notifies work fails; an empty group ends at once.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testProgress(TaskPool pool) throws InterruptedException {
		Check.section("Progress of an indeterminate group");
		CountTask counted = new CountTask(10, 10, false, new AtomicInteger(0));
		StepTask loose = new StepTask(30, -1);
		TaskGroup mixed = new TaskGroup("MIXED", "Mixed group", List.of(counted, loose));
		Execution execution = pool.submit(mixed);
		Thread.sleep(100);
		Snapshot running = execution.getSnapshot();
		Check.equal("Processing message at once", running.getMessage(), TaskGroup.PROCESSING_MESSAGE);
		Check.equal("Running at once, no counting", running.getState().name(), "RUNNING");
		Check.equal("No estimates while running", Boolean.toString(noEstimates(running)), "true");
		execution.await();
		Snapshot mixedSnapshot = execution.getSnapshot();
		Check.equal("Indeterminate", Boolean.toString(mixedSnapshot.isIndeterminate()), "true");
		Check.equal("No total", Long.toString(mixedSnapshot.getTotalWork()), "0");
		Check.equal("Work ignored", Long.toString(mixedSnapshot.getWorkDone()), "0");
		Check.equal("Tasks succeeded", states(List.of(counted, loose)), Check.lines("SUCCEEDED", "SUCCEEDED"));
		Check.equal("Ended", Boolean.toString(mixedSnapshot.hasEnded()), "true");
		Check.equal("Final state", mixedSnapshot.getState().name(), "SUCCEEDED");
		// Not counted by the pool: the count ran once, in the execution of the task,
		// when its before hook asked for it.
		Check.equal("Counted once", Integer.toString(counted.counted.get()), "1");
		Check.equal("Counted in the execution", Integer.toString(counted.startedWhenCounted), "1");
		Check.equal("The count read", Long.toString(counted.totalInBefore), "10");
		Check.Action looseCount = () -> loose.getTotalWork();
		Check.error("An indeterminate task has no total", IllegalStateException.class, looseCount);

		WrongStepTask wrong = new WrongStepTask();
		pool.execute("WRONG", "Wrong step", wrong);
		boolean wrongFailed = (wrong.getException() instanceof IllegalStateException);
		Check.equal("An indeterminate task notifying work fails", Boolean.toString(wrongFailed), "true");

		TaskGroup empty = new TaskGroup("EMPTY", "Empty group");
		Execution emptyExecution = pool.submit(empty);
		Snapshot emptySnapshot = emptyExecution.getSnapshot();
		Check.equal("An empty group ends at once", Boolean.toString(emptySnapshot.hasEnded()), "true");
		Check.equal("An empty group succeeds", emptySnapshot.getState().name(), "SUCCEEDED");
	}

	/**
	 * A pool shut down while a group is counting: the counts launch the
	 * processing all the same, from inside the pool, and the group ends.
	 *
	 * @throws InterruptedException If interrupted.
	 */
	private static void testShutdownWhileCounting() throws InterruptedException {
		Check.section("Shutdown while counting");
		TaskPool closing = new TaskPool("CLOSING", 2);
		AtomicInteger started = new AtomicInteger(0);
		CountTask first = new CountTask(10, 100, false, started);
		CountTask second = new CountTask(10, 100, false, started);
		Execution execution = closing.submit("SHUTDOWN", "Shutdown while counting", first, second);
		closing.shutdown();
		execution.await();
		Check.equal("Executed after the shutdown", states(List.of(first, second)), Check.lines("SUCCEEDED", "SUCCEEDED"));
		boolean ended = execution.getSnapshot().hasEnded();
		Check.equal("The progress ended", Boolean.toString(ended), "true");
	}

	/**
	 * A collection executed waiting: all the tasks succeed, on the threads of
	 * the pool. Then an array and a single task, executed as a group built by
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
		pool.execute("COLLECTION", "Collection", tasks);
		String result = states(tasks);
		String expected = Check.lines("SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED", "SUCCEEDED");
		Check.equal("All succeeded", result, expected);

		boolean named = true;
		for (StepTask task : tasks) {
			named &= task.threadName.startsWith("TEST-THREAD-");
		}
		Check.equal("Threads named after the pool", Boolean.toString(named), "true");

		Execution empty = pool.submit("EMPTY", "Empty collection", new ArrayList<Task>());
		boolean terminated = empty.hasTerminated();
		Check.equal("Empty collection terminated at once", Boolean.toString(terminated), "true");

		StepTask first = new StepTask(3, -1);
		StepTask second = new StepTask(3, -1);
		pool.execute("ARRAY", "Array", first, second);
		Check.equal("Array executed, all succeeded", states(List.of(first, second)), Check.lines("SUCCEEDED", "SUCCEEDED"));

		// Executed as one group: the failure of one cancels the other.
		StepTask failing = new StepTask(500, 5);
		StepTask lasting = new StepTask(500, -1);
		pool.execute("ARRAY", "Array with a failure", failing, lasting);
		Check.equal("Array executed as one group", states(List.of(failing, lasting)), Check.lines("FAILED", "CANCELLED"));

		StepTask single = new StepTask(3, -1);
		pool.execute("SINGLE", "Single", single);
		Check.equal("Single task executed", states(List.of(single)), Check.lines("SUCCEEDED"));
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
		Execution execution = pool.submit("NO_WAIT", "Without waiting", tasks);
		boolean before = execution.hasTerminated();
		Check.equal("Not terminated after submit", Boolean.toString(before), "false");
		execution.await();
		boolean after = execution.hasTerminated();
		Check.equal("Terminated after await", Boolean.toString(after), "true");
		Check.equal("All succeeded", states(tasks), Check.lines("SUCCEEDED", "SUCCEEDED"));
		boolean ended = execution.getSnapshot().hasEnded();
		Check.equal("Snapshot ended after await", Boolean.toString(ended), "true");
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
		TaskGroup group = new TaskGroup("FAILURE", "Group with a failure", tasks);
		Execution execution = pool.submit(group);
		execution.await();
		Check.equal("Failed one, cancelled the rest", states(tasks), Check.lines("CANCELLED", "FAILED", "CANCELLED"));
		Snapshot snapshot = execution.getSnapshot();
		Check.equal("Final state, the failure first", snapshot.getState().name(), "FAILED");
		boolean cause = (snapshot.getFailure() == tasks.get(1).getException());
		Check.equal("Failure, the exception of the work", Boolean.toString(cause), "true");
		Check.equal("Failure message", snapshot.getFailure().getMessage(), "Failed on purpose");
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
		TaskGroup group = new TaskGroup("CANCEL", "Group cancelled", tasks);
		Execution execution = pool.submit(group);
		Thread.sleep(50);
		tasks.get(2).requestCancel();
		execution.await();
		Check.equal("All cancelled", states(tasks), Check.lines("CANCELLED", "CANCELLED", "CANCELLED"));
	}

	/**
	 * An execution cancelled while processing, as from the cancel button of the
	 * user interface: the snapshot tells the request and shows the cancelling
	 * message set on the group until the end; all the tasks end CANCELLED; a
	 * second request does nothing. A request on a terminated execution is
	 * ignored.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCancelExecution(TaskPool pool) throws InterruptedException {
		Check.section("Execution cancelled while processing");
		List<StepTask> tasks = new ArrayList<>();
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, -1));
		tasks.add(new StepTask(500, -1));
		TaskGroup group = new TaskGroup("CANCEL_EXECUTION", "Execution cancelled", tasks);
		group.setCancellingMessage("Stopping the copy");
		Execution execution = pool.submit(group);
		Thread.sleep(50);
		Snapshot before = execution.getSnapshot();
		Check.equal("No cancel before the request", Boolean.toString(before.isCancelRequested()), "false");
		Check.equal("Processing message before the request", before.getMessage(), TaskGroup.PROCESSING_MESSAGE);

		execution.requestCancel();
		Snapshot cancelling = execution.getSnapshot();
		Check.equal("Cancel requested", Boolean.toString(cancelling.isCancelRequested()), "true");
		Check.equal("Cancelling message", cancelling.getMessage(), "Stopping the copy");
		Check.equal("Not ended yet", Boolean.toString(cancelling.hasEnded()), "false");
		execution.requestCancel();
		execution.await();

		Check.equal("All cancelled", states(tasks), Check.lines("CANCELLED", "CANCELLED", "CANCELLED"));
		Snapshot last = execution.getSnapshot();
		Check.equal("Ended", Boolean.toString(last.hasEnded()), "true");
		Check.equal("Cancel requested once ended", Boolean.toString(last.isCancelRequested()), "true");
		Check.equal("Final state", last.getState().name(), "CANCELLED");
		Check.equal("Final message", last.getMessage(), "Execution was cancelled");
		boolean noFailure = (last.getFailure() == null);
		Check.equal("No failure when cancelled", Boolean.toString(noFailure), "true");

		// A task done before the request and the rest cancelled: not a success.
		List<StepTask> partial = new ArrayList<>();
		partial.add(new StepTask(1, -1));
		partial.add(new StepTask(500, -1));
		Execution partialExecution = pool.submit("PARTIAL", "Partly done", partial);
		Thread.sleep(100);
		partialExecution.requestCancel();
		partialExecution.await();
		Check.equal("Partly done, one cancelled", states(partial), Check.lines("SUCCEEDED", "CANCELLED"));
		Check.equal("Partly done, cancelled", partialExecution.getSnapshot().getState().name(), "CANCELLED");

		List<StepTask> done = new ArrayList<>();
		done.add(new StepTask(1, -1));
		Execution terminated = pool.submit("TERMINATED", "Terminated execution", done);
		terminated.await();
		terminated.requestCancel();
		Snapshot late = terminated.getSnapshot();
		Check.equal("A late request is ignored", Boolean.toString(late.isCancelRequested()), "false");
		Check.equal("The task still succeeded", states(done), Check.lines("SUCCEEDED"));
		Check.equal("Still succeeded", late.getState().name(), "SUCCEEDED");
	}

	/**
	 * An execution cancelled while counting: the counts not started are skipped,
	 * the processing is not launched and no task does the work; the snapshot
	 * shows the cancelling message until the end, and stays in the counting.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testCancelWhileCounting(TaskPool pool) throws InterruptedException {
		Check.section("Execution cancelled while counting");
		AtomicInteger started = new AtomicInteger(0);
		List<CountTask> counts = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			counts.add(new CountTask(10, 100, false, started));
		}
		TaskGroup group = new TaskGroup("CANCEL_COUNTING", "Cancelled while counting", counts);
		Execution execution = pool.submit(group);

		// Four counts of 100 ms running on the four threads, two waiting.
		Thread.sleep(50);
		execution.requestCancel();
		Snapshot cancelling = execution.getSnapshot();
		Check.equal("Cancel requested", Boolean.toString(cancelling.isCancelRequested()), "true");
		Check.equal("Cancelling message", cancelling.getMessage(), TaskGroup.CANCELLING_MESSAGE);
		execution.await();

		Check.equal("All cancelled", states(counts), Check.lines("CANCELLED", "CANCELLED", "CANCELLED", "CANCELLED",
				"CANCELLED", "CANCELLED"));
		int countsRun = 0;
		boolean worked = false;
		boolean noTimes = true;
		for (CountTask task : counts) {
			countsRun += task.counted.get();
			worked |= task.worked;
			noTimes &= (task.getTimeStart() == null);
		}
		Check.equal("The counts not started were skipped", Integer.toString(countsRun), "4");
		Check.equal("No work was done", Boolean.toString(worked), "false");
		Check.equal("No task started", Boolean.toString(noTimes), "true");
		Snapshot last = execution.getSnapshot();
		Check.equal("Ended", Boolean.toString(last.hasEnded()), "true");
		Check.equal("Still counting, the tasks to count", Long.toString(last.getTotalWork()), "6");
		Check.equal("Final state", last.getState().name(), "CANCELLED");
		Check.equal("Final message", last.getMessage(), "Execution was cancelled");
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
		TaskGroup group = new TaskGroup("TERMINATED", "Cancel a terminated task", tasks);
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
		TaskGroup group = new TaskGroup("BEFORE", "Cancelled before the start", tasks);
		group.requestCancel();
		pool.execute(group);
		Check.equal("All cancelled", states(tasks), Check.lines("CANCELLED", "CANCELLED"));
		boolean started = tasks.get(0).getTimeStart() != null;
		Check.equal("The work was not started", Boolean.toString(started), "false");
	}

	/**
	 * Nested waiting: a task of the pool that awaits an execution in the same
	 * pool fails at once, the subtask running all the same; one that executes in
	 * the same pool fails before submitting anything; one that waits for another
	 * pool succeeds.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testNestedWaiting(TaskPool pool) throws InterruptedException {
		Check.section("Nested waiting");
		NestedTask awaiting = new NestedTask(pool, false);
		pool.execute("NESTED", "Nested await", awaiting);
		boolean awaitRejected = (awaiting.getException() instanceof IllegalStateException);
		Check.equal("Await from the same pool rejected", Boolean.toString(awaitRejected), "true");
		// Awaited from this thread, outside the pool: allowed.
		awaiting.subExecution.await();
		Check.equal("The subtask ran all the same", states(List.of(awaiting.subtask)), Check.lines("SUCCEEDED"));

		NestedTask executing = new NestedTask(pool, true);
		pool.execute("NESTED", "Nested execute", executing);
		boolean executeRejected = (executing.getException() instanceof IllegalStateException);
		Check.equal("Execute from the same pool rejected", Boolean.toString(executeRejected), "true");
		Check.equal("Nothing submitted", states(List.of(executing.subtask)), Check.lines("READY"));

		TaskPool outer = new TaskPool("OUTER", 1);
		try {
			NestedTask crossing = new NestedTask(pool, false);
			outer.execute("CROSSING", "Waiting for another pool", crossing);
			Check.equal("Waiting for another pool", states(List.of(crossing, crossing.subtask)),
					Check.lines("SUCCEEDED", "SUCCEEDED"));
		} finally {
			outer.shutdown();
		}
	}

	/**
	 * The validations of the pool and the group.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testValidations(TaskPool pool) throws InterruptedException {
		Check.section("Validations");

		Check.Action nullKey = () -> new TaskGroup(null, "Title");
		Check.error("A group without key", IllegalArgumentException.class, nullKey);
		Check.Action emptyKey = () -> new TaskGroup("", "Title");
		Check.error("A group with an empty key", IllegalArgumentException.class, emptyKey);
		Check.Action nullTitle = () -> new TaskGroup("KEY", null);
		Check.error("A group without title", IllegalArgumentException.class, nullTitle);
		Check.Action emptyTitle = () -> new TaskGroup("KEY", "");
		Check.error("A group with an empty title", IllegalArgumentException.class, emptyTitle);
		StepTask untitled = new StepTask(1, -1);
		Check.Action submitUntitled = () -> pool.submit("KEY", "", untitled);
		Check.error("Tasks submitted without title", IllegalArgumentException.class, submitUntitled);

		StepTask grouped = new StepTask(1, -1);
		TaskGroup group = new TaskGroup("VALIDATIONS", "Validations");
		group.add(grouped);
		List<Task> loose = new ArrayList<>();
		loose.add(grouped);
		Check.Action submitGrouped = () -> pool.submit("LOOSE", "Loose", loose);
		Check.error("A task of a group submitted loose", IllegalStateException.class, submitGrouped);
		Check.Action submitGroupedArray = () -> pool.submit("ALONE", "Alone", grouped);
		Check.error("A task of a group submitted alone", IllegalStateException.class, submitGroupedArray);

		Check.Action addTwice = () -> group.add(grouped);
		Check.error("A task added twice", IllegalStateException.class, addTwice);
		TaskGroup other = new TaskGroup("OTHER", "Other");
		Check.Action addOther = () -> other.add(grouped);
		Check.error("A task added to a second group", IllegalStateException.class, addOther);

		// Resubmitted with its group: a collection would be rejected before, because
		// the task already belongs to the group built for the first execution.
		TaskGroup done = new TaskGroup("DONE", "Done");
		done.add(new StepTask(1, -1));
		pool.execute(done);
		Check.Action resubmit = () -> pool.submit(done);
		Check.error("A terminated task submitted again", IllegalStateException.class, resubmit);

		Check.Action badSize = () -> new TaskPool("BAD", 0);
		Check.error("Pool size zero", IllegalArgumentException.class, badSize);
	}

	/**
	 * The console of a single task: the lines in order and numbered from zero,
	 * the counting line first, a null line written as empty, a read from the
	 * middle and a read at the end, the numbers rejected, and a task started by
	 * hand, whose lines are ignored.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testConsole(TaskPool pool) throws InterruptedException {
		Check.section("Console");
		ConsoleTask task = new ConsoleTask("a", 3);
		Execution execution = pool.submit("CONSOLE", "Console", task);
		execution.await();

		ConsoleLines all = execution.getConsole(0);
		String text = String.join("|", all.lines());
		Check.equal("The lines in order, the counting first, the null empty", text, "a-count|a-0|a-1|a-2|");
		Check.equal("The first line", Long.toString(all.firstLine()), "0");
		Check.equal("The next line", Long.toString(all.nextLine()), "5");

		ConsoleLines middle = execution.getConsole(2);
		String middleText = String.join("|", middle.lines());
		Check.equal("A read from the middle", middleText, "a-1|a-2|");
		Check.equal("Its first line", Long.toString(middle.firstLine()), "2");

		ConsoleLines end = execution.getConsole(5);
		Check.equal("A read at the end, no lines", Integer.toString(end.lines().size()), "0");
		Check.equal("Its next line, the same", Long.toString(end.nextLine()), "5");

		Check.Action negative = () -> execution.getConsole(-1);
		Check.error("A negative line", IllegalArgumentException.class, negative);
		Check.Action beyond = () -> execution.getConsole(6);
		Check.error("A line beyond the lines written", IllegalArgumentException.class, beyond);

		ConsoleTask byHand = new ConsoleTask("h", 2);
		byHand.run();
		Check.equal("A task started by hand ignores its lines", states(List.of(byHand)), "SUCCEEDED");
	}

	/**
	 * The limit of the console: beyond 10,000 lines the oldest are dropped, and a
	 * read from zero returns the last 10,000, with the number of the first one
	 * telling the lines dropped.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testConsoleLimit(TaskPool pool) throws InterruptedException {
		Check.section("Console limit");
		// 12,499 lines of work, the counting line and the null line: 12,501 lines.
		ConsoleTask task = new ConsoleTask("b", 12499);
		Execution execution = pool.submit("CONSOLE_LIMIT", "Console limit", task);
		execution.await();

		ConsoleLines kept = execution.getConsole(0);
		List<String> lines = kept.lines();
		Check.equal("The lines kept", Integer.toString(lines.size()), "10000");
		Check.equal("The first line kept, 2,501 dropped", Long.toString(kept.firstLine()), "2501");
		Check.equal("Its text", lines.get(0), "b-2500");
		Check.equal("The last line kept", lines.get(lines.size() - 2), "b-12498");
		Check.equal("The next line", Long.toString(kept.nextLine()), "12501");

		ConsoleLines recent = execution.getConsole(12000);
		Check.equal("A read of lines still kept", Long.toString(recent.firstLine()), "12000");
		Check.equal("Its lines", Integer.toString(recent.lines().size()), "501");
	}

	/**
	 * Several tasks writing at a time while a reader follows the console: the
	 * reader gets every line once, consecutive, the counting lines before the
	 * work, and the lines of each task in the order it wrote them.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testConsoleWriters(TaskPool pool) throws InterruptedException {
		Check.section("Console with several writers");
		int writers = 4;
		int count = 2000;
		List<ConsoleTask> tasks = new ArrayList<>();
		for (int w = 0; w < writers; w++) {
			StringBuilder name = new StringBuilder();
			name.append("w");
			name.append(w);
			tasks.add(new ConsoleTask(name.toString(), count));
		}
		Execution execution = pool.submit("CONSOLE_WRITERS", "Console writers", tasks);

		// The reader follows the console while the tasks write, and reads the rest
		// once they have terminated.
		List<String> read = new ArrayList<>();
		long next = 0;
		boolean consecutive = true;
		boolean terminated = false;
		while (!terminated) {
			terminated = execution.hasTerminated();
			ConsoleLines lines = execution.getConsole(next);
			if (lines.firstLine() != next) {
				consecutive = false;
			}
			read.addAll(lines.lines());
			next = lines.nextLine();
		}
		Check.equal("Every line read once", Integer.toString(read.size()), Integer.toString(writers * (count + 2)));
		Check.report(consecutive, "No line skipped", Boolean.toString(consecutive), "true");

		// The counting lines come first, before any work starts.
		boolean countingFirst = true;
		for (int i = 0; i < writers; i++) {
			String line = read.get(i);
			if (!line.endsWith("-count")) {
				countingFirst = false;
			}
		}
		Check.report(countingFirst, "The counting lines first", Boolean.toString(countingFirst), "true");

		// The lines of each task in its order: the number after the name grows by
		// one at each line of the task.
		int[] expected = new int[writers];
		boolean ordered = true;
		for (int i = writers; i < read.size(); i++) {
			String line = read.get(i);
			if (line.isEmpty()) {
				continue;
			}
			int dash = line.indexOf('-');
			int writer = Integer.parseInt(line.substring(1, dash));
			int number = Integer.parseInt(line.substring(dash + 1));
			if (number != expected[writer]) {
				ordered = false;
			}
			expected[writer] = number + 1;
		}
		Check.report(ordered, "The lines of each task in order", Boolean.toString(ordered), "true");
	}

	/**
	 * The total revised by the tasks in their work: up and down, by two tasks of
	 * a group, the total of the group changing by each difference; a total below
	 * the work done, which leaves nothing pending while the task runs; and the
	 * validations: negative, indeterminate, and a task by hand, whose revision
	 * sets its total.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testRevisedTotal(TaskPool pool) throws InterruptedException {
		Check.section("Revised total");
		ReviseTask down = new ReviseTask(100, 40, 40, null);
		ReviseTask up = new ReviseTask(60, 30, 80, null);
		List<ReviseTask> both = List.of(down, up);
		Execution execution = pool.submit("REVISE", "Revised total", both);
		execution.await();
		Snapshot ended = execution.getSnapshot();
		Check.equal("The total of the group, 100 - 60 + 20", Long.toString(ended.getTotalWork()), "120");
		Check.equal("The tasks keep their totals", Long.toString(down.getTotalWorkKept()), "40");

		CountDownLatch hold = new CountDownLatch(1);
		ReviseTask below = new ReviseTask(10, 10, 5, hold);
		Execution running = pool.submit("REVISE_BELOW", "Revised below the work done", below);
		Snapshot snapshot = running.getSnapshot();
		long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (snapshot.getTotalWork() != 5 && System.nanoTime() < deadline) {
			Thread.sleep(5);
			snapshot = running.getSnapshot();
		}
		Check.equal("The total below the work done", Long.toString(snapshot.getTotalWork()), "5");
		Check.equal("The work done", Long.toString(snapshot.getWorkDone()), "10");
		Duration pendingRunning = snapshot.getPendingDuration();
		Check.equal("Nothing pending while it runs", String.valueOf(pendingRunning), "PT0S");
		hold.countDown();
		running.await();
		Check.equal("It ends as it was", states(List.of(below)), "SUCCEEDED");

		ReviseTask byHand = new ReviseTask(10, 0, 0, null);
		Check.Action negative = () -> byHand.revise(-1);
		Check.error("A negative total", IllegalArgumentException.class, negative);
		byHand.revise(30);
		Check.equal("By hand, before the count, the revision sets the total", Long.toString(byHand.getTotalWorkKept()),
				"30");
		IndeterminateReviseTask indeterminate = new IndeterminateReviseTask();
		Check.Action noTotal = () -> indeterminate.revise(10);
		Check.error("An indeterminate task", IllegalStateException.class, noTotal);
	}
}
