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
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A group of tasks meant to succeed all together, so that the rest stop when
 * one of them can not succeed: a cancel request on any of them, or the failure
 * of any of them, by an exception or an error, asks the rest to stop. The
 * tasks are written as usual and do not need to know the group. See the
 * <b>Groups</b> section of {@link Task}.
 * <p>
 * <b>Building.</b> The group is built once, with all its tasks, before any of
 * them is submitted, and it does not change afterwards. This is not validated:
 * adding a task to a group whose tasks are already running is a programming
 * error, and the task may miss a cancel request or break the broadcast.
 * <p>
 * <b>Membership.</b> A task belongs to one group only and is added to it once.
 * <p>
 * <b>Single use.</b> Like its tasks, a group is executed once: once a cancel
 * request has been broadcast, the group does not broadcast again.
 *
 * @author Miquel Sas
 */
public final class TaskGroup {
	/**
	 * The tasks of the group, in the order they were added.
	 */
	private final List<Task> tasks = new ArrayList<>();
	/**
	 * A flag set by the first cancel request on the group, from outside or from
	 * one of its tasks, so that the request is broadcast only once.
	 */
	private final AtomicBoolean cancelRequested = new AtomicBoolean(false);

	/**
	 * Creates an empty group, to which the tasks are added with
	 * {@link #add(Task)} or {@link #addAll(Collection)} before submitting them.
	 */
	public TaskGroup() {
	}

	/**
	 * Creates a group with the given tasks, in the order of the collection.
	 *
	 * @param tasks The tasks of the group.
	 * @throws IllegalStateException If a task already belongs to a group, or is
	 *                               twice in the collection.
	 */
	public TaskGroup(Collection<? extends Task> tasks) {
		addAll(tasks);
	}

	/**
	 * Adds a task to the group, before any task of the group is submitted. The
	 * check reads the group the task already knows, so it costs the same whatever
	 * the size of the group, and it rejects both a task added twice and a task of
	 * another group.
	 *
	 * @param task The task to add.
	 * @throws IllegalStateException If the task already belongs to a group, this
	 *                               one or another.
	 */
	public void add(Task task) {
		if (task.group != null) {
			throw new IllegalStateException("The task already belongs to a group");
		}
		task.group = this;
		tasks.add(task);
	}

	/**
	 * Adds the given tasks to the group, in the order of the collection, with the
	 * same check as {@link #add(Task)}. If a task is rejected, the tasks before it
	 * remain added.
	 *
	 * @param tasks The tasks to add.
	 * @throws IllegalStateException If a task already belongs to a group, or is
	 *                               twice in the collection.
	 */
	public void addAll(Collection<? extends Task> tasks) {
		for (Task task : tasks) {
			add(task);
		}
	}

	/**
	 * Returns the tasks of the group, to submit them or to follow them.
	 *
	 * @return An unmodifiable view of the tasks, in the order they were added.
	 */
	public List<Task> getTasks() {
		return Collections.unmodifiableList(tasks);
	}

	/**
	 * Asks all the tasks of the group to stop, from outside the group, for
	 * instance from the user interface. Only the first request on the group is
	 * broadcast, and the tasks already terminated are left untouched, see
	 * {@link #requestCancel(Task)}. Cancelling one task not yet terminated with
	 * {@link Task#requestCancel()} has the same effect.
	 */
	public void requestCancel() {
		requestCancel(null);
	}

	/**
	 * Asks the tasks of the group to stop, except the source of the request, which
	 * either has already set its own flag or has failed. Only the first call
	 * broadcasts the request: the compare and set lets one caller through even
	 * when several tasks call it at the same time from different threads. Each
	 * task gets only its flag set, without calling back the group, and a
	 * terminated task is left untouched.
	 *
	 * @param source The task that asks the group to cancel, or null if the request
	 *               comes from outside the group.
	 */
	void requestCancel(Task source) {
		boolean first = cancelRequested.compareAndSet(false, true);
		if (!first) {
			return;
		}
		for (Task task : tasks) {
			if (task == source) {
				continue;
			}
			task.setCancelRequested();
		}
	}
}
