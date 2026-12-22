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

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The execution of the tasks submitted together to a {@link TaskPool}, always
 * as a group, returned by the {@code submit} methods of the pool. It gives the
 * progress of the execution, tells whether all the tasks have terminated, and
 * lets a thread wait for them.
 * <p>
 * <b>Following it.</b> The user interface follows the execution with a single
 * call, {@link #getSnapshot()}, from a timer started when the execution is
 * submitted, and stops the timer when the snapshot has ended. The progress is
 * started before the submit returns, so the first snapshot already has a
 * start. After each snapshot it reads the new lines of the console with
 * {@link #getConsole(long)}. A caller that is not a user interface uses
 * {@link #hasTerminated()} or {@link #await()}.
 * <p>
 * <b>Cancelling it.</b> The user interface cancels the execution with
 * {@link #requestCancel()}, usually from a cancel button. The request is
 * cooperative and returns at once: the tasks stop at their next check, and the
 * user interface keeps following the execution until it ends, with the
 * cancelling message of the group in the snapshot meanwhile.
 * <p>
 * <b>Terminating.</b> Each task counts down a latch when its execution ends,
 * also when an error passes through and the task stays RUNNING, so the
 * execution always terminates. The last task counted down ends the progress
 * with the final state of the execution, see {@link ExecutionState}, before
 * releasing the latch, so that a thread that sees the execution terminated
 * sees the snapshot ended with its final state. The outcome of each task is
 * read from the task itself.
 *
 * @author Miquel Sas
 */
public final class Execution {
	/**
	 * The latch, with one count per task, counted down by the pool when the
	 * execution of a task ends.
	 */
	private final CountDownLatch latch;
	/**
	 * The number of tasks not counted down yet. Unlike the latch, its decrement
	 * tells which task is the last one, so that only one ends the progress.
	 */
	private final AtomicInteger remaining;
	/**
	 * The group executed, to cancel it and to read whether it was cancelled.
	 */
	private final TaskGroup group;
	/**
	 * The progress of the group, ended by the last task counted down.
	 */
	private final Progress progress;
	/**
	 * The fork join pool that runs the tasks, so that its threads can not wait
	 * for the execution.
	 */
	private final ForkJoinPool pool;

	/**
	 * Creates the execution of a group, whose progress is already created. Called
	 * only by the pool.
	 *
	 * @param group The group submitted.
	 * @param count The number of tasks of the group.
	 * @param pool  The fork join pool that runs the tasks.
	 */
	Execution(TaskGroup group, int count, ForkJoinPool pool) {
		this.latch = new CountDownLatch(count);
		this.remaining = new AtomicInteger(count);
		this.group = group;
		this.progress = group.progress;
		this.pool = pool;
	}

	/**
	 * Counts down one task whose execution has ended. Called only by the pool.
	 * The last one ends the progress, with the final state resolved from the
	 * tasks, before releasing the latch. Every task has written its state before
	 * it is counted down, so the last one sees all of them final, except a task
	 * left RUNNING by an error, which counts as failed.
	 */
	void countDown() {
		int left = remaining.decrementAndGet();
		if (left == 0) {
			ExecutionState finalState = group.resolveFinalState();
			progress.notifyEnd(finalState);
		}
		latch.countDown();
	}

	/**
	 * Asks the execution to stop: the cancel request is broadcast to all the tasks
	 * of the group, and returns at once. It only sets flags, so it can be called
	 * from the thread of the user interface without blocking it.
	 * <p>
	 * While counting, the counts not started are skipped and the processing is
	 * not launched: the tasks end CANCELLED without doing the work. While
	 * processing, each task stops at its next check of the request.
	 * <p>
	 * Only the first request on the group is broadcast. A request on a terminated
	 * execution is ignored, so that its snapshot does not show a cancel that came
	 * too late.
	 */
	public void requestCancel() {
		boolean terminated = hasTerminated();
		if (terminated) {
			return;
		}
		group.requestCancel();
	}

	/**
	 * Takes a snapshot of the progress of the execution, with all the information
	 * the user interface shows: the title, the message, the work, the times and
	 * whether a cancel was requested. It does not block and it can be called from
	 * any thread, so a user interface can poll it at its own pace. See
	 * {@link Snapshot}.
	 * <p>
	 * The cancel request is read from the group, after the progress, when the
	 * snapshot is taken: from the request until the end, the cancelling message
	 * replaces the message notified, so neither the pool nor the tasks can
	 * overwrite it. Once ended FAILED, the failure of the group is added.
	 *
	 * @return A new snapshot, never null.
	 */
	public Snapshot getSnapshot() {
		Snapshot snapshot = progress.getSnapshot();
		// The cause of the failure, once ended FAILED: the exception of the first
		// task that failed, recorded by the group before the end.
		ExecutionState state = snapshot.getState();
		if (state == ExecutionState.FAILED) {
			snapshot.failure = group.getFailure();
		}
		boolean cancelRequested = group.isCancelRequested();
		snapshot.cancelRequested = cancelRequested;
		boolean ended = snapshot.hasEnded();
		if (cancelRequested && !ended) {
			// A null message is shown as an empty one, as in the progress.
			String cancellingMessage = group.getCancellingMessage();
			if (cancellingMessage == null) {
				cancellingMessage = "";
			}
			snapshot.message = cancellingMessage;
		}
		return snapshot;
	}

	/**
	 * Reads the console of the execution, the lines written by its tasks with
	 * {@link Task#notifyConsole(String)}, from a line number on. The user
	 * interface reads it after each snapshot, asking the next time for the
	 * number returned. Nothing is consumed, and it does not block. The console
	 * keeps the last 10,000 lines: if the first line returned is after the one
	 * asked, the lines in between were dropped.
	 * <p>
	 * Once the snapshot has ended, the console has all its lines: a read after it
	 * returns the last ones.
	 *
	 * @param fromLine The number of the first line to read, the next line of the
	 *                 last read, zero the first time.
	 * @return The lines, with the number to ask in the next read.
	 * @throws IllegalArgumentException If the number is negative or beyond the
	 *                                  lines written.
	 */
	public ConsoleLines getConsole(long fromLine) {
		ConsoleLines lines = progress.getConsole(fromLine);
		return lines;
	}

	/**
	 * Tells whether the execution of all the tasks has ended. It does not block
	 * and it costs the same whatever the number of tasks, so a user interface can
	 * poll it.
	 *
	 * @return True if all the tasks have ended, also if none was submitted.
	 */
	public boolean hasTerminated() {
		long remaining = latch.getCount();
		return remaining == 0;
	}

	/**
	 * Waits until the execution of all the tasks has ended.
	 * <p>
	 * It can not be called from a task running in the same pool: the waiting
	 * thread is taken from the pool, and with all its threads waiting for tasks
	 * queued behind them the pool deadlocks, silently and only when it is busy.
	 * The call is rejected at once instead, every time. A task that needs
	 * subtasks submits them and returns without waiting, or runs them in another
	 * pool.
	 *
	 * @throws IllegalStateException If called from a thread of the pool that runs
	 *                               the execution.
	 * @throws InterruptedException  If the waiting thread is interrupted.
	 */
	public void await() throws InterruptedException {
		ForkJoinPool current = ForkJoinTask.getPool();
		if (current == pool) {
			throw new IllegalStateException("An execution can not be awaited from a thread of its own pool");
		}
		latch.await();
	}
}
