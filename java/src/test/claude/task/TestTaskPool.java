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
import java.util.concurrent.atomic.AtomicInteger;

import msfx.lib.task.Execution;
import msfx.lib.task.Snapshot;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import test.claude.Check;

/**
 * Tests of Task, TaskGroup and TaskPool: execution of collections and groups,
 * waiting or not, the cancel and failure broadcast of a group, the counting
 * phase, the progress followed through the snapshot of the execution, and the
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
		Check.equal("Processing message, tasks' ignored", last.getMessage(), TaskGroup.PROCESSING_MESSAGE);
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
		Check.equal("Last message of the task", last.getMessage(), "Count task done");
		Check.equal("Work done", Long.toString(last.getWorkDone()), "10");
		Check.equal("Ended", Boolean.toString(last.hasEnded()), "true");
		boolean nothingPending = Duration.ZERO.equals(last.getPendingDuration());
		Check.equal("Nothing pending once ended", Boolean.toString(nothingPending), "true");
		boolean endExpected = last.getEndTime().equals(last.getExpectedEndTime());
		Check.equal("Expected end, the end once ended", Boolean.toString(endExpected), "true");
	}

	/**
	 * The messages of a group: the defaults, and the counting and processing
	 * messages set on the group, shown in each phase.
	 *
	 * @param pool The pool.
	 * @throws InterruptedException If interrupted.
	 */
	private static void testMessages(TaskPool pool) throws InterruptedException {
		Check.section("Messages of a group");
		AtomicInteger started = new AtomicInteger(0);
		CountTask first = new CountTask(10, 100, false, started);
		CountTask second = new CountTask(10, 100, false, started);
		TaskGroup group = new TaskGroup("MESSAGES", "Messages", List.of(first, second));
		Check.equal("Default counting message", group.getCountingMessage(), "Counting...");
		Check.equal("Default processing message", group.getProcessingMessage(), "Processing...");
		group.setCountingMessage("Counting the records");
		group.setProcessingMessage("Copying the records");
		Execution execution = pool.submit(group);
		Thread.sleep(50);
		Snapshot counting = execution.getSnapshot();
		Check.equal("Counting message set", counting.getMessage(), "Counting the records");
		execution.await();
		Snapshot last = execution.getSnapshot();
		Check.equal("Processing message set", last.getMessage(), "Copying the records");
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
		boolean ended = execution.getSnapshot().hasEnded();
		Check.equal("The progress ended", Boolean.toString(ended), "true");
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
		Check.equal("No estimates while running", Boolean.toString(noEstimates(running)), "true");
		execution.await();
		Snapshot mixedSnapshot = execution.getSnapshot();
		Check.equal("Indeterminate", Boolean.toString(mixedSnapshot.isIndeterminate()), "true");
		Check.equal("No total", Long.toString(mixedSnapshot.getTotalWork()), "0");
		Check.equal("Work ignored", Long.toString(mixedSnapshot.getWorkDone()), "0");
		Check.equal("Tasks succeeded", states(List.of(counted, loose)), Check.lines("SUCCEEDED", "SUCCEEDED"));
		Check.equal("Ended", Boolean.toString(mixedSnapshot.hasEnded()), "true");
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
		boolean emptyEnded = emptyExecution.getSnapshot().hasEnded();
		Check.equal("An empty group ends at once", Boolean.toString(emptyEnded), "true");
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
		TaskGroup group = new TaskGroup("CANCEL", "Group cancelled", tasks);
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
}
