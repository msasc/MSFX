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

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import msfx.lib.log.ConsoleLog;
import msfx.lib.log.Log;

/**
 * A unit of work executed in a thread, with a lifecycle that other threads can
 * follow and a cooperative cancellation.
 * <p>
 * <b>Writing a task.</b> A subclass implements {@link #execute()} with the
 * work. A long task checks {@link #shouldCancel()} at regular points, for
 * instance once per record or per batch, and when it returns true it ends
 * gracefully: it leaves its data consistent, calls {@link #setCancelled()} and
 * returns. The task decides: a cancel request that arrives when the work is
 * already done can be ignored, and the task then ends as
 * {@link TaskState#SUCCEEDED}. The optional hooks {@link #beforeExecute()} and
 * {@link #afterExecute()} run before and after the work, the second one always.
 * <p>
 * <b>Executing a task.</b> A task is a {@link Runnable} and a {@link Callable},
 * so it can be started with a {@link Thread} or submitted to an executor. Both
 * entry points, {@link #run()} and {@link #call()}, are final and do the same.
 * <p>
 * <b>Lifecycle.</b> A task starts {@link TaskState#READY}. When executed, it moves
 * to {@link TaskState#RUNNING} and ends in one of the final states:
 * {@link TaskState#SUCCEEDED}, {@link TaskState#FAILED} if {@link #execute()} threw an
 * exception, or {@link TaskState#CANCELLED} if the task called
 * {@link #setCancelled()}. If the cancel was requested before the start, the
 * task moves directly from READY to CANCELLED and the work is not done; so it
 * does when its group is cancelled while the pool counts. If the pool can not
 * count its total work before the start, it moves directly from READY to
 * FAILED, with the exception of the count kept.
 * <p>
 * <b>Total work.</b> A task is determinate or indeterminate, fixed on
 * creation. A determinate task knows its total work before it starts: it
 * implements {@link #calculateTotalWork()}, which the pool calls once before
 * any task of the group starts, and reads the value kept with
 * {@link #getTotalWork()} when it needs it. In an indeterminate group, one with
 * any indeterminate task, the pool does not count: the count runs on the first
 * call to {@link #getTotalWork()}, in the execution of the task, if the task
 * asks for it.
 * <p>
 * <b>Progress.</b> While it does its work, a determinate task notifies it with
 * {@link #notifyStep()} or {@link #notifyWorkIncrease(long)}, in the units of
 * its total work, revises the total with {@link #reviseTotalWork(long)} if it
 * learns it as it goes, and any task can describe it with
 * {@link #notifyMessage(String)}. The notifications go to the progress of the
 * group, followed by the user interface through
 * {@link Execution#getSnapshot()}. They are ignored while the group is
 * counting, and the messages are shown only when the task is alone in its
 * group. Any task writes lines to the console of the execution with
 * {@link #notifyConsole(String)}, in any phase. A task started by hand has no
 * progress, and its notifications are ignored.
 * <p>
 * <b>Exceptions.</b> An {@link Exception} thrown by the before hook or by the
 * work, checked or not, ends the task as FAILED and is kept in
 * {@link #getException()}; it does not reach the thread or the executor. An
 * exception thrown by the after hook is a bug of the subclass: its stack trace
 * is printed and the outcome does not change. An {@link Error} is not handled:
 * the after hook runs and the end time is set, the error passes through and the
 * task stays RUNNING. Only an error, or the {@link IllegalStateException} of a
 * task executed when it is not READY, reaches the thread or the executor.
 * <p>
 * <b>Groups.</b> A task can belong to a {@link TaskGroup}, whose tasks are
 * meant to succeed all together. A cancel request on any task of the group not
 * yet terminated, from any thread, is broadcast at once to the rest of the
 * tasks of the group. A failure is broadcast too, either an
 * exception or an error passing through. The group broadcasts only once, and
 * leaves untouched the tasks already terminated. A task does not need to know
 * whether it belongs to a group: it is written in the same way.
 * <p>
 * <b>Threads.</b> The task is executed by one thread and followed by others (a
 * monitor, the user interface). All the state is held in atomic fields, so any
 * thread reads the latest values. The final state is the last value written: a
 * thread that sees it sees the task finished, with the after hook done and the
 * end time set.
 * <p>
 * <b>Single use.</b> A task is executed once, only from READY, so it can not be
 * executed twice nor by two threads at a time, and its state never goes back.
 * To run the same work again, create a new task.
 *
 * @author Miquel Sas
 */
public abstract class Task implements Runnable, Callable<Void> {
	/**
	 * The state of the task, READY on creation. It is changed only with a compare
	 * and set when the execution starts or when the count fails before the start,
	 * and set at the end of the execution.
	 */
	private final AtomicReference<TaskState> state = new AtomicReference<>(TaskState.READY);
	/**
	 * A flag set by any thread, usually another one, or by the group, to ask the
	 * task to stop. The task reads it through {@link #shouldCancel()}; setting it
	 * does not change the state. It is never set on a terminated task.
	 */
	private final AtomicBoolean cancelRequested = new AtomicBoolean(false);
	/**
	 * A flag set by the task itself, through {@link #setCancelled()}, when it ends
	 * because of a cancel request. The execution reads it to end as CANCELLED
	 * instead of SUCCEEDED.
	 */
	private final AtomicBoolean cancelled = new AtomicBoolean(false);
	/**
	 * The exception that made the task fail, null if it did not fail.
	 */
	private final AtomicReference<Exception> exception = new AtomicReference<>(null);
	/**
	 * The time when the execution started, set after the task moves to RUNNING.
	 * Null if the task has not started, or if it was cancelled before the start.
	 */
	private final AtomicReference<LocalDateTime> timeStart = new AtomicReference<>();
	/**
	 * The time when the execution ended, set after the after hook and before the
	 * final state. Null if the task has not ended, or if it was cancelled before
	 * the start.
	 */
	private final AtomicReference<LocalDateTime> timeEnd = new AtomicReference<>();

	/**
	 * The group the task belongs to, null if it belongs to none. Set by
	 * {@link TaskGroup#add(Task)} before the task is executed.
	 */
	TaskGroup group;

	/**
	 * Tells whether the total work of the task is unknown. Fixed on creation,
	 * because the pool must know it before the start, to count the total work of
	 * the determinate tasks.
	 */
	private final boolean indeterminate;
	/**
	 * The total work of the task, calculated once by {@link #getTotalWork()}, or
	 * -1 while it has not been calculated. Guarded by the lock of the task.
	 */
	private long totalWork = -1;
	/**
	 * The log, the one of the pool that runs the task, given before it runs, or
	 * the standard error.
	 */
	private volatile Log log = new ConsoleLog();

	/**
	 * Creates a task, determinate or not.
	 *
	 * @param indeterminate True if the total work of the task is unknown. False if
	 *                      the task knows it before the start, and then it must
	 *                      implement {@link #calculateTotalWork()}.
	 */
	protected Task(boolean indeterminate) {
		this.indeterminate = indeterminate;
	}

	/**
	 * Sets the log of the task, the one of the pool that runs it. Called by the
	 * pool before running the task.
	 *
	 * @param log The log.
	 */
	void setLog(Log log) {
		this.log = log;
	}

	/**
	 * @return The log of the task, to write what it does: the one of the pool
	 *         that runs it, or the standard error before it runs.
	 */
	protected Log getLog() {
		return log;
	}

	/**
	 * Tells whether the total work of the task is unknown.
	 *
	 * @return True if the task is indeterminate.
	 */
	public boolean isIndeterminate() {
		return indeterminate;
	}

	/**
	 * Calculates the total work of the task, in the units it will notify as done,
	 * for instance the number of records to process. Called only once, by
	 * {@link #getTotalWork()}, possibly before the task starts and in another
	 * thread than the one that executes it, so it must not depend on what
	 * {@link #beforeExecute()} prepares.
	 * <p>
	 * A determinate task must override it. By default it throws, because a task
	 * that does not override it does not know its total work: a determinate task
	 * that forgets it fails before the start when executed in a pool.
	 * <p>
	 * A cancel requested while the pool counts cancels the whole execution, but a
	 * count already running can not be stopped from outside. A long count, one
	 * that loops rather than a single query, may check {@link #shouldCancel()}
	 * and return early: the task will not be executed, so the value returned is
	 * of no use.
	 *
	 * @return The total work, zero or greater.
	 * @throws Exception If the calculation fails, for instance a count query.
	 */
	protected long calculateTotalWork() throws Exception {
		throw new IllegalStateException("The task does not calculate its total work");
	}

	/**
	 * Returns the total work of the task, calculating it with
	 * {@link #calculateTotalWork()} the first time and keeping it for the next
	 * calls. It can be called before the task starts, to know the total work of
	 * all the tasks before the work begins, and by the task itself, for instance
	 * in {@link #beforeExecute()} to size what it prepares, without counting
	 * twice.
	 * <p>
	 * It is synchronized, so the calculation runs only once even if two threads
	 * ask at the same time, and the value calculated in one thread is seen by the
	 * rest. If the calculation fails, nothing is kept and the exception is thrown.
	 *
	 * @return The total work, zero or greater.
	 * @throws Exception             If the calculation fails.
	 * @throws IllegalStateException If the task is indeterminate, does not
	 *                               calculate its total work, or the total
	 *                               calculated is negative.
	 */
	public final synchronized long getTotalWork() throws Exception {
		if (indeterminate) {
			throw new IllegalStateException("An indeterminate task has no total work");
		}
		if (totalWork >= 0) {
			return totalWork;
		}
		long calculated = calculateTotalWork();
		if (calculated < 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("Negative total work ");
			msg.append(calculated);
			throw new IllegalStateException(msg.toString());
		}
		totalWork = calculated;
		return totalWork;
	}

	/**
	 * Hook called in the executing thread before {@link #execute()}, with the task
	 * already RUNNING. It gives the task a driven opportunity to prepare what the
	 * work needs, for instance to build internal data like maps or lists, keeping
	 * that preparation apart from the main work. The total work, if the task
	 * needs it here, is read with {@link #getTotalWork()}, so it is not counted
	 * twice. Does nothing by default.
	 * <p>
	 * Any exception can be thrown, for instance by {@link #getTotalWork()}: it
	 * ends the task as FAILED, with the exception kept. {@link #execute()} is not
	 * called, but {@link #afterExecute()} still is.
	 *
	 * @throws Exception If the preparation fails.
	 */
	protected void beforeExecute() throws Exception {
	}

	/**
	 * Hook called in the executing thread after {@link #execute()}, always,
	 * whatever the outcome: success, cancel, exception or error. It gives the task
	 * a driven opportunity to finish after the work, for instance to clear the
	 * internal data prepared in {@link #beforeExecute()} or filled by the work, so
	 * that the task does not hold it once terminated. Does nothing by default.
	 * <p>
	 * When it runs the task is still RUNNING: the final state is set after it. A
	 * failure can be checked with {@link #getException()}.
	 * <p>
	 * It declares no checked exception, and it should not throw: the work is done,
	 * so it catches what it can raise. An exception that escapes is a bug: its
	 * stack trace is printed, the outcome does not change and the group is not
	 * cancelled.
	 */
	protected void afterExecute() {
	}

	/**
	 * The work of the task, called in the executing thread. A long work checks
	 * {@link #shouldCancel()} at regular points and, when it returns true, ends
	 * gracefully: it leaves the data consistent, calls {@link #setCancelled()} and
	 * returns.
	 * <p>
	 * Any exception can be thrown: it ends the task as FAILED and is kept in
	 * {@link #getException()}.
	 *
	 * @throws Exception If the work fails.
	 */
	public abstract void execute() throws Exception;

	/**
	 * Executes the task: the lifecycle around the work. The steps are:
	 * <ol>
	 * <li>Move out of READY with a compare and set: to CANCELLED if the cancel was
	 * requested before the start, and then return; to RUNNING otherwise. If the
	 * task is not READY it is not executed.</li>
	 * <li>Set the start time.</li>
	 * <li>Call {@link #beforeExecute()} and {@link #execute()}, and resolve the
	 * outcome: SUCCEEDED, CANCELLED if the task called {@link #setCancelled()}, or
	 * FAILED keeping the exception.</li>
	 * <li>If the task failed, or an error is passing through, ask the group to
	 * cancel.</li>
	 * <li>Always call {@link #afterExecute()}, and always set the end time.</li>
	 * <li>Set the final state, last.</li>
	 * </ol>
	 *
	 * @throws IllegalStateException If the task is not READY: it is running, it has
	 *                               already been executed, or another thread has
	 *                               just started it.
	 */
	protected void executeTask() {

		// Only a READY task is executed: it moves to CANCELLED if the cancel was
		// requested before the start, to RUNNING otherwise. The compare and set
		// prevents executing it twice or concurrently.
		boolean cancelBeforeStart = shouldCancel();
		TaskState next;
		if (cancelBeforeStart) {
			next = TaskState.CANCELLED;
		} else {
			next = TaskState.RUNNING;
		}
		boolean ready = state.compareAndSet(TaskState.READY, next);
		if (!ready) {
			throw new IllegalStateException("Execute can only be called in a ready task");
		}

		// Cancelled before the start: the state is already final, there is no work, no
		// hooks and no times.
		if (cancelBeforeStart) {
			return;
		}

		// Set after the move to RUNNING: a rejected execution must not overwrite the
		// start time of the running one.
		timeStart.set(LocalDateTime.now());

		// The outcome is resolved here and written at the end, so that the final state
		// comes after the after hook and the end time. It stays null if an Error passes
		// through.
		TaskState outcome = null;
		try {
			beforeExecute();
			execute();
			// The work returned normally: the task tells whether it stopped because of a
			// cancel request.
			if (cancelled.get()) {
				outcome = TaskState.CANCELLED;
			} else {
				outcome = TaskState.SUCCEEDED;
			}
		} catch (Exception exc) {
			// From the before hook or the work, checked or not: the task fails and keeps
			// the exception, and tells it to the group before the failure is broadcast.
			exception.set(exc);
			notifyGroupFailure(exc);
			outcome = TaskState.FAILED;
		} finally {
			// Runs for every outcome, also when an Error passes through. A failure or an
			// Error spoils the group: the rest of the tasks are asked to cancel, without
			// catching the Error.
			boolean spoiled = (outcome == null || outcome == TaskState.FAILED);
			if (spoiled) {
				broadcastCancel();
			}
			// The after hook must not throw: an exception is a bug, printed without
			// changing the outcome nor cancelling the group. Catching it also keeps an
			// Error passing through from being replaced.
			try {
				afterExecute();
			} catch (Exception exc) {
				log.error(getClass().getName(), "The after hook of the task failed", exc);
			} finally {
				timeEnd.set(LocalDateTime.now());
			}
		}

		// The final state is written last: who sees it sees the task finished.
		state.set(outcome);
	}

	/**
	 * Entry point for an executor that takes a {@link Callable}. Executes the task
	 * and returns null: the outcome is read from the task, not from the result.
	 *
	 * @return Always null.
	 */
	@Override
	public final Void call() {
		executeTask();
		return null;
	}

	/**
	 * Entry point for a {@link Thread} or an executor that takes a
	 * {@link Runnable}. Executes the task.
	 */
	@Override
	public final void run() {
		executeTask();
	}

	/**
	 * Asks the task to stop, usually from another thread. The request is
	 * cooperative: it only sets a flag that the task checks with
	 * {@link #shouldCancel()}, and the state does not change until the task ends.
	 * If the task has not started yet, it will be CANCELLED when executed, without
	 * doing the work.
	 * <p>
	 * If the task belongs to a group, the request is broadcast to the rest of the
	 * tasks of the group.
	 * <p>
	 * A terminated task can not be cancelled: the request is ignored, the flag is
	 * not set and the group is not cancelled.
	 */
	public void requestCancel() {
		boolean terminated = hasTerminated();
		if (terminated) {
			return;
		}
		setCancelRequested();
		broadcastCancel();
	}

	/**
	 * Fails the task before it starts, because its total work could not be
	 * counted. Called only by the pool, in the counting phase, when no thread
	 * executes the task yet. The exception is kept first and the state moved last
	 * from READY to FAILED with a compare and set, so that who sees the state sees
	 * the exception. The failure is broadcast to the group: the rest of the tasks
	 * are asked to cancel, and this one does not get the flag.
	 * <p>
	 * The task never started: it has no times and its hooks are not called. If it
	 * is no longer READY, nothing changes.
	 *
	 * @param exc The exception of the count.
	 */
	void failBeforeStart(Exception exc) {
		boolean ready = isReady();
		if (!ready) {
			return;
		}
		exception.set(exc);
		boolean failed = state.compareAndSet(TaskState.READY, TaskState.FAILED);
		if (failed) {
			notifyGroupFailure(exc);
			broadcastCancel();
		}
	}

	/**
	 * Tells the group, if the task belongs to one, the exception that made the
	 * task fail, so that the execution can show the cause of its failure.
	 *
	 * @param exc The exception of the task.
	 */
	private void notifyGroupFailure(Exception exc) {
		if (group != null) {
			group.notifyFailure(exc);
		}
	}

	/**
	 * Cancels the task before it starts, because its group was cancelled while
	 * counting. Called only by the pool, at the end of the counting, when no
	 * thread executes the task: the state moves from READY to CANCELLED with a
	 * compare and set, without broadcasting, because the group is already
	 * cancelled.
	 * <p>
	 * The task never started: it has no times and its hooks are not called. If it
	 * is no longer READY, as when its count failed, nothing changes.
	 */
	void cancelBeforeStart() {
		state.compareAndSet(TaskState.READY, TaskState.CANCELLED);
	}

	/**
	 * Sets the cancel request flag only, without broadcasting it. Called by the
	 * group on each of its tasks, so that the broadcast does not call back the
	 * group.
	 * <p>
	 * A terminated task is left untouched: the request comes too late, and the
	 * flag would show a finished task as being cancelled.
	 */
	void setCancelRequested() {
		boolean terminated = hasTerminated();
		if (terminated) {
			return;
		}
		cancelRequested.set(true);
	}

	/**
	 * Tells whether a cancel has been requested, on the task itself or through its
	 * group. The task checks it at regular points of the work; other threads can
	 * use it to show that the task is being cancelled.
	 *
	 * @return True if a cancel was requested before the task terminated.
	 */
	public boolean shouldCancel() {
		return cancelRequested.get();
	}

	/**
	 * Called by the task, inside {@link #execute()}, when it stops because of a
	 * cancel request, just before returning. The task then ends as CANCELLED
	 * instead of SUCCEEDED. It does not change the state by itself.
	 */
	protected void setCancelled() {
		cancelled.set(true);
	}

	/**
	 * Returns the progress the task notifies: the progress of its group.
	 *
	 * @return The progress, or null if the task belongs to no group or the group
	 *         has not been submitted, as with a task started by hand.
	 */
	private Progress getGroupProgress() {
		if (group == null) {
			return null;
		}
		Progress progress = group.progress;
		return progress;
	}

	/**
	 * Notifies one unit of work done, in the units of {@link #getTotalWork()}. A
	 * determinate task calls it at each unit of its work, for instance once per
	 * record.
	 *
	 * @throws IllegalStateException If the task is indeterminate.
	 */
	protected void notifyStep() {
		notifyWorkIncrease(1);
	}

	/**
	 * Notifies an increase of the work done, in the units of
	 * {@link #getTotalWork()}, for instance once per batch of records.
	 * <p>
	 * The work is added to the progress of the group while it is processing. It
	 * is ignored while the group is counting, as from
	 * {@link #calculateTotalWork()}, when the group is indeterminate, because
	 * another task of the group is, and when the task has no progress to notify,
	 * as when it is started by hand.
	 *
	 * @param workIncrease The increase, greater than zero.
	 * @throws IllegalStateException    If the task is indeterminate.
	 * @throws IllegalArgumentException If the increase is not greater than zero.
	 */
	protected void notifyWorkIncrease(long workIncrease) {
		// Validated here, whatever the group, so that a mistake of the task shows
		// also when its work is ignored.
		if (indeterminate) {
			throw new IllegalStateException("An indeterminate task has no work to notify");
		}
		if (workIncrease <= 0) {
			throw new IllegalArgumentException("The work increase must be greater than zero");
		}
		Progress progress = getGroupProgress();
		if (progress == null) {
			return;
		}
		boolean processing = progress.isProcessing();
		if (!processing) {
			return;
		}
		boolean groupIndeterminate = progress.isIndeterminate();
		if (groupIndeterminate) {
			return;
		}
		progress.notifyWorkIncrease(workIncrease);
	}

	/**
	 * Revises the total work of the task while it does its work, for a task
	 * that learns its total as it goes: a training that stops when its
	 * validation does not improve gives as its total the latest it can end, and
	 * revises it at each validation. The total kept by the task changes, and
	 * the total of the progress of the group changes by the difference, so the
	 * estimates follow the new total; a total below the work done leaves
	 * nothing pending until the end.
	 * <p>
	 * The progress is not changed while the group is counting, when it is
	 * indeterminate, because another task of the group is, and when the task has
	 * no progress, as when it is started by hand. Called before the total is
	 * calculated, it sets it.
	 *
	 * @param total The new total work, zero or greater.
	 * @throws IllegalStateException    If the task is indeterminate.
	 * @throws IllegalArgumentException If the total is negative.
	 */
	protected void reviseTotalWork(long total) {
		// Validated here, whatever the group, so that a mistake of the task shows
		// also when the progress is not changed.
		if (indeterminate) {
			throw new IllegalStateException("An indeterminate task has no total work to revise");
		}
		if (total < 0) {
			throw new IllegalArgumentException("The total work can not be negative");
		}
		long difference;
		synchronized (this) {
			if (totalWork < 0) {
				totalWork = total;
				return;
			}
			difference = total - totalWork;
			totalWork = total;
		}
		Progress progress = getGroupProgress();
		if (progress == null || difference == 0) {
			return;
		}
		boolean processing = progress.isProcessing();
		if (!processing) {
			return;
		}
		boolean groupIndeterminate = progress.isIndeterminate();
		if (groupIndeterminate) {
			return;
		}
		progress.reviseTotalWork(difference);
	}

	/**
	 * Notifies the message that describes the current work, shown with the
	 * progress of the group in place of its processing message. Determinate or
	 * not, any task can notify it, but it is shown only when the task is alone in
	 * its group: with several tasks running at a time, their messages would make
	 * an unreadable mix, and the processing message of the group stands. It is
	 * also ignored while the group is counting, as from
	 * {@link #calculateTotalWork()}, and when the task has no progress to notify,
	 * as when it is started by hand.
	 *
	 * @param message The message.
	 */
	protected void notifyMessage(String message) {
		Progress progress = getGroupProgress();
		if (progress == null) {
			return;
		}
		boolean processing = progress.isProcessing();
		if (!processing) {
			return;
		}
		List<Task> tasks = group.getTasks();
		int size = tasks.size();
		if (size > 1) {
			return;
		}
		progress.notifyMessage(message);
	}

	/**
	 * Writes a line to the console of the execution, what the task wants the
	 * user to read as it works, like the steps done or the figures of a training.
	 * Unlike the message, any task of the group writes it, in any phase, also
	 * from {@link #calculateTotalWork()}, and every line is kept: the console
	 * keeps the last 10,000, read with {@link Execution#getConsole(long)}. It
	 * never blocks, so it can be called from the work. It is ignored when the
	 * task has no progress, as when it is started by hand.
	 *
	 * @param line The line, a null one written as empty.
	 */
	protected void notifyConsole(String line) {
		Progress progress = getGroupProgress();
		if (progress == null) {
			return;
		}
		progress.notifyConsole(line);
	}

	/**
	 * Asks the group, if the task belongs to one, to cancel the rest of its tasks.
	 * Called on a cancel request, when this task already has its flag set, and on
	 * a failure, when this task must not get it.
	 */
	private void broadcastCancel() {
		if (group != null) {
			group.requestCancel(this);
		}
	}

	/**
	 * Returns the time when the execution started.
	 *
	 * @return The start time, or null if the task has not started or was cancelled
	 *         before the start.
	 */
	public LocalDateTime getTimeStart() {
		return timeStart.get();
	}

	/**
	 * Returns the time when the execution ended.
	 *
	 * @return The end time, or null if the task has not ended or was cancelled
	 *         before the start.
	 */
	public LocalDateTime getTimeEnd() {
		return timeEnd.get();
	}

	/**
	 * Returns the exception that made the task fail.
	 *
	 * @return The exception, or null if the task did not fail.
	 */
	public Exception getException() {
		return exception.get();
	}

	/**
	 * Tells whether the task is READY: created and not executed yet.
	 *
	 * @return True if the task is ready.
	 */
	public boolean isReady() {
		return state.get() == TaskState.READY;
	}

	/**
	 * Tells whether the task is RUNNING. It stays running until the after hook has
	 * run and the end time is set.
	 *
	 * @return True if the task is running.
	 */
	public boolean isRunning() {
		return state.get() == TaskState.RUNNING;
	}

	/**
	 * Tells whether the task ended successfully.
	 *
	 * @return True if the task is SUCCEEDED.
	 */
	public boolean hasSucceeded() {
		return state.get() == TaskState.SUCCEEDED;
	}

	/**
	 * Tells whether the task was cancelled, before the start or during the work.
	 *
	 * @return True if the task is CANCELLED.
	 */
	public boolean wasCancelled() {
		return state.get() == TaskState.CANCELLED;
	}

	/**
	 * Tells whether the task failed. The exception is returned by
	 * {@link #getException()}.
	 *
	 * @return True if the task is FAILED.
	 */
	public boolean hasFailed() {
		return state.get() == TaskState.FAILED;
	}

	/**
	 * Tells whether the task has terminated, in any of the final states. A
	 * terminated task has finished everything, the after hook included, and its
	 * state does not change any more.
	 *
	 * @return True if the task is SUCCEEDED, CANCELLED or FAILED.
	 */
	public boolean hasTerminated() {
		// One read only: the state may change between reads, and the comparisons
		// must all see the same value.
		TaskState current = state.get();
		return (current == TaskState.SUCCEEDED ||
				current == TaskState.CANCELLED ||
				current == TaskState.FAILED);
	}
}
