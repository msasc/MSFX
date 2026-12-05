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
 * start. A caller that is not a user interface uses {@link #hasTerminated()}
 * or {@link #await()}.
 * <p>
 * <b>Terminating.</b> Each task counts down a latch when its execution ends,
 * also when an error passes through and the task stays RUNNING, so the
 * execution always terminates. The outcome of each task is read from the task
 * itself. The last task counted down ends the progress, before releasing the
 * latch, so that a thread that sees the execution terminated sees the
 * snapshot ended.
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
	 * The progress of the group, ended by the last task counted down.
	 */
	private final Progress progress;

	/**
	 * Creates the execution of the given number of tasks. Called only by the pool.
	 *
	 * @param count    The number of tasks submitted.
	 * @param progress The progress of the group.
	 */
	Execution(int count, Progress progress) {
		this.latch = new CountDownLatch(count);
		this.remaining = new AtomicInteger(count);
		this.progress = progress;
	}

	/**
	 * Counts down one task whose execution has ended. Called only by the pool.
	 * The last one ends the progress before releasing the latch.
	 */
	void countDown() {
		int left = remaining.decrementAndGet();
		if (left == 0) {
			progress.notifyEnd();
		}
		latch.countDown();
	}

	/**
	 * Takes a snapshot of the progress of the execution, with all the information
	 * the user interface shows: the title, the message, the work and the times.
	 * It does not block and it can be called from any thread, so a user interface
	 * can poll it at its own pace. See {@link Snapshot}.
	 *
	 * @return A new snapshot, never null.
	 */
	public Snapshot getSnapshot() {
		Snapshot snapshot = progress.getSnapshot();
		return snapshot;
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
	 * Waits until the execution of all the tasks has ended. It must not be called
	 * from a task running in the same pool: the waiting thread is taken from the
	 * pool, and with all its threads waiting the pool deadlocks.
	 *
	 * @throws InterruptedException If the waiting thread is interrupted.
	 */
	public void await() throws InterruptedException {
		latch.await();
	}
}
