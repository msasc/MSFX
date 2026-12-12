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
package msfx.lib.task;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import msfx.lib.log.ConsoleLog;
import msfx.lib.log.Log;
import msfx.lib.util.Numbers;
import msfx.lib.util.Strings;

/**
 * A pool of threads that executes tasks, internally a {@link ForkJoinPool} in
 * FIFO mode, with its threads named after the pool.
 * <p>
 * <b>Submitting.</b> Tasks are always executed as a {@link TaskGroup}, so a
 * group is the only unit that reaches the pool. A group can be given, or the
 * pool builds it, with the key and the title given, from a collection or an
 * array of tasks that do not belong to a group yet; a single task is a group
 * of one. The tasks submitted together then succeed or stop all together, as
 * the group says. With {@code submit} the call returns at once, with an
 * {@link Execution} to follow the progress, to check whether all the tasks have
 * terminated or to wait for them. With {@code execute} the call waits until
 * all the tasks have terminated.
 * <p>
 * <b>Phases.</b> A group runs in two phases, both inside the pool, so the
 * caller is never blocked. First the counting: the total work of each
 * determinate task is calculated, in parallel, before any task starts. The
 * last count to finish launches the processing, the second phase, from its
 * own thread of the pool: submitting from the pool does not wait, so it can
 * not deadlock. The counting phase is skipped, and the processing launched at
 * once, when the group is indeterminate, because any of its tasks is: its
 * progress takes no total, so counting would be wasted. A determinate task of
 * such a group that needs its count gets it in its own execution, with
 * {@link Task#getTotalWork()}.
 * <p>
 * <b>Progress.</b> One progress covers the whole execution of a group, read
 * with {@link Execution#getSnapshot()}. The pool starts it in the submit,
 * before returning. While counting, it shows the counting message of the group
 * and one step per task counted, out of the tasks to count. When the
 * processing is launched, it shows the processing message and the work of the
 * tasks, out of the sum of their totals. The last task to end ends it.
 * <p>
 * <b>A cancel while counting.</b> A cancel requested on the group while it
 * counts, from outside or by a failed count, cancels the whole execution. A
 * count not started yet is skipped; a count already running finishes, unless
 * the task checks the request. When the last count ends, the processing is
 * not launched: the tasks still READY move to CANCELLED without doing the
 * work, and are counted down at once from the thread of that count, so the
 * execution ends with its progress still in the counting.
 * <p>
 * <b>A failed count.</b> If a count fails, its task moves from READY to
 * FAILED, keeping the exception, and the rest of the group are asked to cancel,
 * as with any failure: the whole execution is cancelled, as above, and the
 * failed task keeps its state. An {@link Error} in a count cancels the whole
 * group, the task of the count included, and passes through.
 * <p>
 * <b>Validation.</b> Every task submitted must be READY. The tasks given
 * without a group are added to the group the pool builds, which rejects a task
 * that already belongs to a group: a group is always submitted whole.
 * <p>
 * <b>Errors.</b> A task keeps its exceptions, so only an {@link Error}, or the
 * exception of a task started elsewhere after it was validated, reaches the
 * threads of the pool: its stack trace is printed, and the task is counted
 * down in its execution all the same.
 * <p>
 * <b>Nested waiting.</b> A task running in the pool can not wait for tasks
 * submitted to the same pool: the waiting thread is taken from the pool, and
 * with all its threads waiting the pool deadlocks. {@link Execution#await()},
 * and so the {@code execute} methods, reject it at once with an
 * {@link IllegalStateException}. A task can submit without waiting.
 *
 * @author Miquel Sas
 */
public final class TaskPool {

	/**
	 * A thread of the pool, with the name given by the pool.
	 */
	private static final class Worker extends ForkJoinWorkerThread {
		/**
		 * Creates the thread.
		 *
		 * @param pool       The fork join pool.
		 * @param threadName The name of the thread.
		 */
		private Worker(ForkJoinPool pool, String threadName) {
			super(pool);
			setName(threadName);
		}
	}

	/**
	 * The job submitted to the fork join pool to count the total work of a
	 * determinate task, in the counting phase. Each count notifies one step to
	 * the progress, and the last count of the group to finish launches the
	 * processing.
	 */
	private final class Counter implements Runnable {
		/**
		 * The task to count.
		 */
		private final Task task;
		/**
		 * The group of the task, to cancel it if an error passes through.
		 */
		private final TaskGroup group;
		/**
		 * The number of counts of the group not finished yet, shared by all its
		 * counters.
		 */
		private final AtomicInteger pending;
		/**
		 * The sum of the totals counted, shared by all the counters of the group.
		 * Each count is added once, when it succeeds: a failed count is not kept by
		 * the task, so it must not be asked again.
		 */
		private final AtomicLong total;
		/**
		 * The execution of the group, launched by the last count.
		 */
		private final Execution execution;

		/**
		 * Creates the job.
		 *
		 * @param task      The task to count.
		 * @param group     The group of the task.
		 * @param pending   The number of counts of the group not finished yet.
		 * @param total     The sum of the totals counted.
		 * @param execution The execution of the group.
		 */
		private Counter(Task task, TaskGroup group, AtomicInteger pending, AtomicLong total, Execution execution) {
			this.task = task;
			this.group = group;
			this.pending = pending;
			this.total = total;
			this.execution = execution;
		}

		/**
		 * Counts the total work of the task, failing it if the count fails, notifies
		 * the step, and launches the processing if it is the last count of the group.
		 */
		@Override
		public void run() {
			// Set when the count ends normally or with an exception: if it is not set
			// in the finally, an Error is passing through.
			boolean handled = false;
			try {
				// A task already asked to cancel is not counted: it will not do the work,
				// and the count may be a costly query.
				boolean cancel = task.shouldCancel();
				if (!cancel) {
					try {
						long taskTotal = task.getTotalWork();
						total.addAndGet(taskTotal);
					} catch (Exception exc) {
						task.failBeforeStart(exc);
					}
				}
				handled = true;
			} finally {
				// An Error spoils the group, as in the execution of a task: all the tasks
				// are asked to cancel, this one included, so that none does the work.
				if (!handled) {
					group.requestCancel();
				}
				// One step per task, counted, failed or skipped, so that the counting
				// reaches its total before the processing is launched.
				Progress progress = group.progress;
				progress.notifyStep();
				// The last count launches the processing, also after an Error, so that
				// the execution always terminates.
				int remaining = pending.decrementAndGet();
				if (remaining == 0) {
					long sum = total.get();
					launch(group, sum, execution);
				}
			}
		}
	}

	/**
	 * The wrapper submitted to the fork join pool for each task: it executes the
	 * task and counts it down in the execution, always, also when an error
	 * passes through. A task whose count failed never gets a runner: its
	 * failure cancels the group, and a cancelled group is not processed.
	 */
	private static final class Runner implements Runnable {
		/**
		 * The task to execute.
		 */
		private final Task task;
		/**
		 * The execution the task belongs to.
		 */
		private final Execution execution;
		/**
		 * The log of the pool, given to the task before it runs.
		 */
		private final Log log;

		/**
		 * Creates the wrapper.
		 *
		 * @param task      The task to execute.
		 * @param execution The execution the task belongs to.
		 * @param log       The log of the pool.
		 */
		private Runner(Task task, Execution execution, Log log) {
			this.task = task;
			this.execution = execution;
			this.log = log;
		}

		/**
		 * Executes the task and counts it down.
		 */
		@Override
		public void run() {
			// The count down is in a finally: an error passing through the task, or
			// the exception of a task that was not READY, must not leave the
			// execution waiting for ever.
			try {
				task.setLog(log);
				task.run();
			} finally {
				execution.countDown();
			}
		}
	}

	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private final String name;
	/**
	 * The fork join pool that executes the tasks.
	 */
	private final ForkJoinPool pool;
	/**
	 * The number of threads created, to number the next one. The fork join pool
	 * retires the threads that stay idle and creates new ones when needed, so
	 * the numbers may go beyond the pool size.
	 */
	private final AtomicInteger threadCount = new AtomicInteger(0);
	/**
	 * The log of the pool and its tasks.
	 */
	private final Log log;

	/**
	 * Creates the pool, writing to the standard error, for uses without a
	 * session. The threads are created by the fork join pool as the tasks need
	 * them.
	 *
	 * @param name     The name of the pool, the root of the names of its threads.
	 * @param poolSize The number of threads, at least one.
	 * @throws IllegalArgumentException If the pool size is less than one.
	 */
	public TaskPool(String name, int poolSize) {
		this(name, poolSize, new ConsoleLog());
	}

	/**
	 * Creates the pool. The threads are created by the fork join pool as the
	 * tasks need them.
	 *
	 * @param name     The name of the pool, the root of the names of its threads.
	 * @param poolSize The number of threads, at least one.
	 * @param log      The log of the pool and its tasks, normally the one of the
	 *                 session.
	 * @throws IllegalArgumentException If the pool size is less than one.
	 * @throws NullPointerException     If the log is null.
	 */
	public TaskPool(String name, int poolSize, Log log) {
		if (poolSize < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("Invalid pool size ");
			msg.append(poolSize);
			throw new IllegalArgumentException(msg.toString());
		}
		this.name = name;
		this.log = Objects.requireNonNull(log, "Log can not be null");
		ForkJoinPool.ForkJoinWorkerThreadFactory factory = fjp -> newWorker(fjp);
		Thread.UncaughtExceptionHandler handler = (thread, exc) -> {
			StringBuilder msg = new StringBuilder();
			msg.append("Uncaught exception in thread ");
			msg.append(thread.getName());
			this.log.error(TaskPool.class.getName(), msg.toString(), exc);
		};
		// FIFO mode: the tasks are never joined, they run in the order submitted.
		this.pool = new ForkJoinPool(poolSize, factory, handler, true);
	}

	/**
	 * Creates a thread of the pool, named after the pool with its number padded
	 * to the digits of the pool size: NAME-THREAD-01, NAME-THREAD-02...
	 *
	 * @param fjp The fork join pool.
	 * @return The thread.
	 */
	private Worker newWorker(ForkJoinPool fjp) {
		int number = threadCount.incrementAndGet();
		int digits = Numbers.getDigits(fjp.getParallelism());
		String index = Strings.leftPad(number, digits, "0");
		StringBuilder threadName = new StringBuilder();
		threadName.append(name);
		threadName.append("-THREAD-");
		threadName.append(index);
		Worker worker = new Worker(fjp, threadName.toString());
		return worker;
	}

	/**
	 * Submits the tasks of a group and returns at once, without waiting for the
	 * counting phase: the counts of the tasks are submitted to the pool, and the
	 * last one launches the processing. An indeterminate group is not counted,
	 * and its processing is launched at once.
	 * <p>
	 * The progress of the group is created and started here, once the tasks are
	 * validated: indeterminate if any task is. The snapshot of the execution
	 * returned has a start from the first call.
	 *
	 * @param group The group.
	 * @return The execution, to follow its progress, to check whether the tasks
	 *         have terminated or to wait for them.
	 * @throws IllegalStateException If a task is not READY.
	 */
	public Execution submit(TaskGroup group) {
		List<Task> tasks = group.getTasks();
		List<Task> determinate = new ArrayList<>();
		for (Task task : tasks) {
			checkReady(task);
			boolean indeterminate = task.isIndeterminate();
			if (!indeterminate) {
				determinate.add(task);
			}
		}
		int determinateCount = determinate.size();
		int count = tasks.size();
		boolean groupIndeterminate = (determinateCount < count);
		String title = group.getTitle();
		Progress progress = new Progress(title, groupIndeterminate);
		group.progress = progress;
		Execution execution = new Execution(group, count, pool);

		// Nothing to count, or an indeterminate group, whose progress takes no total:
		// the processing is launched at once. A determinate task that needs its count
		// gets it in its own execution, with getTotalWork.
		if (determinate.isEmpty() || groupIndeterminate) {
			progress.notifyStart();
			launch(group, 0, execution);
			return execution;
		}

		// The message and the total of the counting are set before the start, so
		// that the first snapshot started already shows them.
		String countingMessage = group.getCountingMessage();
		progress.notifyMessage(countingMessage);
		progress.notifyTotalWork(determinateCount);
		progress.notifyStart();

		// The counter of pending counts is set whole before the first count is
		// submitted, so that no count can reach zero while others are still being
		// submitted.
		AtomicInteger pending = new AtomicInteger(determinateCount);
		AtomicLong total = new AtomicLong(0);
		for (Task task : determinate) {
			Counter counter = new Counter(task, group, pending, total, execution);
			pool.execute(counter);
		}
		return execution;
	}

	/**
	 * Submits a collection of tasks that do not belong to a group and returns at
	 * once. The tasks are executed as a group built with them, in the order of
	 * the collection, with the key and the title given and the default messages:
	 * see {@link TaskGroup}. If a task is rejected, the tasks before it remain in
	 * that group, which is not submitted.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @param tasks The tasks.
	 * @return The execution, to follow its progress, to check whether the tasks
	 *         have terminated or to wait for them.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 * @throws IllegalStateException    If a task already belongs to a group, is
	 *                                  twice in the collection, or is not READY.
	 */
	public Execution submit(String key, String title, Collection<? extends Task> tasks) {
		TaskGroup group = new TaskGroup(key, title, tasks);
		Execution execution = submit(group);
		return execution;
	}

	/**
	 * Submits the given tasks, that do not belong to a group, and returns at once.
	 * The tasks are executed as a group built with them, in the order given: see
	 * {@link #submit(String, String, Collection)}. A single task is a group of
	 * one.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @param tasks The tasks.
	 * @return The execution, to follow its progress, to check whether the tasks
	 *         have terminated or to wait for them.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 * @throws IllegalStateException    If a task already belongs to a group, is
	 *                                  given twice, or is not READY.
	 */
	public Execution submit(String key, String title, Task... tasks) {
		List<Task> list = Arrays.asList(tasks);
		Execution execution = submit(key, title, list);
		return execution;
	}

	/**
	 * Executes the tasks of a group and waits until all of them have terminated.
	 * It can not be called from a task running in this pool, see
	 * {@link Execution#await()}: the call is rejected before anything is
	 * submitted.
	 *
	 * @param group The group.
	 * @throws IllegalStateException If a task is not READY, or if called from a
	 *                               thread of this pool.
	 * @throws InterruptedException  If the waiting thread is interrupted.
	 */
	public void execute(TaskGroup group) throws InterruptedException {
		checkOutsidePool();
		Execution execution = submit(group);
		execution.await();
	}

	/**
	 * Executes a collection of tasks that do not belong to a group and waits
	 * until all of them have terminated. The tasks are executed as a group built
	 * with them: see {@link #submit(String, String, Collection)}. It can not be
	 * called from a task running in this pool, see {@link #execute(TaskGroup)}.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @param tasks The tasks.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 * @throws IllegalStateException    If a task already belongs to a group, is
	 *                                  twice in the collection, or is not READY,
	 *                                  or if called from a thread of this pool.
	 * @throws InterruptedException     If the waiting thread is interrupted.
	 */
	public void execute(String key, String title, Collection<? extends Task> tasks) throws InterruptedException {
		checkOutsidePool();
		Execution execution = submit(key, title, tasks);
		execution.await();
	}

	/**
	 * Executes the given tasks, that do not belong to a group, and waits until
	 * all of them have terminated. The tasks are executed as a group built with
	 * them: see {@link #submit(String, String, Collection)}. A single task is a
	 * group of one. It can not be called from a task running in this pool, see
	 * {@link #execute(TaskGroup)}.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @param tasks The tasks.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 * @throws IllegalStateException    If a task already belongs to a group, is
	 *                                  given twice, or is not READY, or if called
	 *                                  from a thread of this pool.
	 * @throws InterruptedException     If the waiting thread is interrupted.
	 */
	public void execute(String key, String title, Task... tasks) throws InterruptedException {
		checkOutsidePool();
		Execution execution = submit(key, title, tasks);
		execution.await();
	}

	/**
	 * Checks that a task is READY before submitting it, so that the mistake is
	 * thrown to the caller and not printed by a thread of the pool.
	 *
	 * @param task The task.
	 * @throws IllegalStateException If the task is not READY.
	 */
	private static void checkReady(Task task) {
		boolean ready = task.isReady();
		if (!ready) {
			throw new IllegalStateException("Only a ready task can be submitted");
		}
	}

	/**
	 * Checks that the calling thread is not a thread of this pool, before an
	 * {@code execute} submits anything: waiting from it would deadlock the pool,
	 * see {@link Execution#await()}, and the tasks would run with nobody to wait
	 * for them.
	 *
	 * @throws IllegalStateException If called from a thread of this pool.
	 */
	private void checkOutsidePool() {
		ForkJoinPool current = ForkJoinTask.getPool();
		if (current == pool) {
			throw new IllegalStateException("A pool can not execute and wait from one of its own threads");
		}
	}

	/**
	 * Launches the processing phase: switches the progress of the group to the
	 * processing, with the total work and the processing message, then submits
	 * the tasks, already validated and counted, wrapped in runners that count
	 * them down in the execution. Called by {@link #submit(TaskGroup)} when there
	 * is nothing to count, or by the last count of the group, from a thread of
	 * the pool.
	 * <p>
	 * The switch marks where the processing starts, so that the time spent
	 * counting does not enter the rate of the work. The last task counted down
	 * ends the progress; an empty group, with nothing to count down, ends it at
	 * once.
	 * <p>
	 * A group already cancelled, while counting or before the submit, is not
	 * processed: its tasks still READY move to CANCELLED and all are counted down
	 * here, so the progress ends without switching to the processing. A cancel
	 * that arrives after this check reaches the tasks through the runners, as in
	 * the processing.
	 * <p>
	 * Submitting from outside the pool after {@link #shutdown()} is a bug: the
	 * fork join pool throws a rejected execution exception, which passes through,
	 * and the execution is lost with the tasks already submitted running. A launch
	 * from the last count is a submission from inside the pool, which the fork
	 * join pool still accepts after the shutdown.
	 *
	 * @param group     The group.
	 * @param total     The sum of the totals counted, zero if nothing was
	 *                  counted.
	 * @param execution The execution of the group.
	 */
	private void launch(TaskGroup group, long total, Execution execution) {
		Progress progress = group.progress;
		List<Task> tasks = group.getTasks();

		// Cancelled: the whole execution is cancelled, without a processing phase.
		// A task whose count failed keeps its state; the rest never start. The last
		// count down ends the progress.
		boolean cancelled = group.isCancelRequested();
		if (cancelled && !tasks.isEmpty()) {
			for (Task task : tasks) {
				task.cancelBeforeStart();
				execution.countDown();
			}
			return;
		}

		// The message is set after the switch, so that a snapshot taken in between
		// shows the counting message with the values of the processing, which have
		// no estimates until the work starts. An indeterminate group counts nothing,
		// so its total is always zero.
		progress.notifyProcessing(total);
		String processingMessage = group.getProcessingMessage();
		progress.notifyMessage(processingMessage);

		if (tasks.isEmpty()) {
			ExecutionState finalState = group.resolveFinalState();
			progress.notifyEnd(finalState);
			return;
		}
		for (Task task : tasks) {
			Runner runner = new Runner(task, execution, log);
			pool.execute(runner);
		}
	}

	/**
	 * Stops accepting tasks. The tasks already submitted run until they end, also
	 * those of a group still in its counting phase, whose execution is launched
	 * from inside the pool.
	 */
	public void shutdown() {
		pool.shutdown();
	}
}
