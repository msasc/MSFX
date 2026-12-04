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

import java.util.Collection;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.concurrent.atomic.AtomicInteger;

import msfx.lib.util.Numbers;
import msfx.lib.util.Strings;

/**
 * A pool of threads that executes tasks, internally a {@link ForkJoinPool} in
 * FIFO mode, with its threads named after the pool.
 * <p>
 * <b>Submitting.</b> Tasks are submitted together, either a {@link TaskGroup}
 * or a collection of tasks that do not belong to a group. With
 * {@code submit} the call returns at once, with an {@link Execution} to check
 * whether all the tasks have terminated or to wait for them. With
 * {@code execute} the call waits until all the tasks have terminated.
 * <p>
 * <b>Validation.</b> Every task submitted must be READY, and the tasks of a
 * collection must not belong to a group, so that a group is always submitted
 * whole.
 * <p>
 * <b>Errors.</b> A task keeps its exceptions, so only an {@link Error}, or the
 * exception of a task started elsewhere after it was validated, reaches the
 * threads of the pool: its stack trace is printed, and the task is counted
 * down in its execution all the same.
 * <p>
 * <b>Nested waiting.</b> A task running in the pool must not wait for tasks
 * submitted to the same pool: the waiting thread is taken from the pool, and
 * with all its threads waiting the pool deadlocks.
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
	 * The wrapper submitted to the fork join pool for each task: it executes the
	 * task and counts it down in the execution, always, also when an error
	 * passes through.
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
		 * Creates the wrapper.
		 *
		 * @param task      The task to execute.
		 * @param execution The execution the task belongs to.
		 */
		private Runner(Task task, Execution execution) {
			this.task = task;
			this.execution = execution;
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
	 * Creates the pool. The threads are created by the fork join pool as the
	 * tasks need them.
	 *
	 * @param name     The name of the pool, the root of the names of its threads.
	 * @param poolSize The number of threads, at least one.
	 * @throws IllegalArgumentException If the pool size is less than one.
	 */
	public TaskPool(String name, int poolSize) {
		if (poolSize < 1) {
			StringBuilder msg = new StringBuilder();
			msg.append("Invalid pool size ");
			msg.append(poolSize);
			throw new IllegalArgumentException(msg.toString());
		}
		this.name = name;
		ForkJoinPool.ForkJoinWorkerThreadFactory factory = fjp -> newWorker(fjp);
		Thread.UncaughtExceptionHandler handler = (thread, exc) -> {
			// TODO Use Logger
			exc.printStackTrace();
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
	 * Submits the tasks of a group and returns at once.
	 *
	 * @param group The group.
	 * @return The execution, to check whether the tasks have terminated or to wait
	 *         for them.
	 * @throws IllegalStateException If a task is not READY.
	 */
	public Execution submit(TaskGroup group) {
		List<Task> tasks = group.getTasks();
		for (Task task : tasks) {
			checkReady(task);
		}
		Execution execution = start(tasks);
		return execution;
	}

	/**
	 * Submits a collection of tasks that do not belong to a group and returns at
	 * once.
	 *
	 * @param tasks The tasks.
	 * @return The execution, to check whether the tasks have terminated or to wait
	 *         for them.
	 * @throws IllegalArgumentException If a task belongs to a group.
	 * @throws IllegalStateException    If a task is not READY.
	 */
	public Execution submit(Collection<? extends Task> tasks) {
		for (Task task : tasks) {
			if (task.group != null) {
				throw new IllegalArgumentException("A task of a group must be submitted with its group");
			}
			checkReady(task);
		}
		Execution execution = start(tasks);
		return execution;
	}

	/**
	 * Executes the tasks of a group and waits until all of them have terminated.
	 *
	 * @param group The group.
	 * @throws IllegalStateException If a task is not READY.
	 * @throws InterruptedException  If the waiting thread is interrupted.
	 */
	public void execute(TaskGroup group) throws InterruptedException {
		Execution execution = submit(group);
		execution.await();
	}

	/**
	 * Executes a collection of tasks that do not belong to a group and waits
	 * until all of them have terminated.
	 *
	 * @param tasks The tasks.
	 * @throws IllegalArgumentException If a task belongs to a group.
	 * @throws IllegalStateException    If a task is not READY.
	 * @throws InterruptedException     If the waiting thread is interrupted.
	 */
	public void execute(Collection<? extends Task> tasks) throws InterruptedException {
		Execution execution = submit(tasks);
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
	 * Submits the tasks, already validated, wrapped in runners that count them
	 * down in a new execution.
	 * <p>
	 * Submitting after {@link #shutdown()} is a bug: the fork join pool throws a
	 * rejected execution exception, which passes through, and the execution is
	 * lost with the tasks already submitted running.
	 *
	 * @param tasks The tasks.
	 * @return The execution.
	 */
	private Execution start(Collection<? extends Task> tasks) {
		int count = tasks.size();
		Execution execution = new Execution(count);
		for (Task task : tasks) {
			Runner runner = new Runner(task, execution);
			pool.execute(runner);
		}
		return execution;
	}

	/**
	 * Stops accepting tasks. The tasks already submitted run until they end.
	 */
	public void shutdown() {
		pool.shutdown();
	}
}
