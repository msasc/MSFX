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

/**
 * The execution of the tasks submitted together to a {@link TaskPool}, a group
 * or a collection, returned by {@link TaskPool#submit(TaskGroup)} and
 * {@link TaskPool#submit(java.util.Collection)}. It tells whether all the
 * tasks have terminated, and lets a thread wait for them.
 * <p>
 * Each task counts down a latch when its execution ends, also when an error
 * passes through and the task stays RUNNING, so the execution always
 * terminates. The outcome of each task is read from the task itself.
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
	 * Creates the execution of the given number of tasks. Called only by the pool.
	 *
	 * @param count The number of tasks submitted.
	 */
	Execution(int count) {
		latch = new CountDownLatch(count);
	}

	/**
	 * Counts down one task whose execution has ended. Called only by the pool.
	 */
	void countDown() {
		latch.countDown();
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
