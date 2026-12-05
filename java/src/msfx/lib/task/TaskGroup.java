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

import msfx.lib.util.Strings;

/**
 * A group of tasks meant to succeed all together, so that the rest stop when
 * one of them can not succeed: a cancel request on any of them, or the failure
 * of any of them, by an exception or an error, asks the rest to stop. The
 * tasks are written as usual and do not need to know the group. See the
 * <b>Groups</b> section of {@link Task}.
 * <p>
 * <b>Building.</b> The group is built once, with all its tasks and messages,
 * before it is submitted, and it does not change afterwards. This is not
 * validated: adding a task to a group whose tasks are already running is a
 * programming error, and the task may miss a cancel request or break the
 * broadcast; a message set afterwards is not shown.
 * <p>
 * <b>Membership.</b> A task belongs to one group only and is added to it once.
 * <p>
 * <b>Single use.</b> Like its tasks, a group is executed once: once a cancel
 * request has been broadcast, the group does not broadcast again.
 * <p>
 * <b>Key and title.</b> Every execution has a key and a title, required on
 * creation. The key tells the kind of execution, a code fixed by the
 * application, the same in every run of the same process, to follow its runs.
 * The title is shown by the user interface while it follows the execution.
 * <p>
 * <b>Messages.</b> The message shown while the execution runs is set by the
 * pool: the counting message while the total work of the tasks is counted,
 * and the processing message while the tasks do their work. Both have an
 * English default and can be changed before the group is submitted. When the
 * group has a single task, the messages of the task replace the processing
 * message; with several tasks running at a time, their messages would make an
 * unreadable mix, so they are ignored.
 *
 * @author Miquel Sas
 */
public final class TaskGroup {
	/**
	 * The default message while the total work of the tasks is counted.
	 */
	public static final String COUNTING_MESSAGE = "Counting...";
	/**
	 * The default message while the tasks do their work.
	 */
	public static final String PROCESSING_MESSAGE = "Processing...";

	/**
	 * The key of the execution, the kind of process it runs.
	 */
	private final String key;
	/**
	 * The title of the execution, shown by the user interface.
	 */
	private final String title;
	/**
	 * The message shown while the total work of the tasks is counted.
	 */
	private String countingMessage = COUNTING_MESSAGE;
	/**
	 * The message shown while the tasks do their work.
	 */
	private String processingMessage = PROCESSING_MESSAGE;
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
	 * The progress of the execution of the group, null until the group is
	 * submitted. Created by the pool, indeterminate if any task is, and notified
	 * by the pool and the tasks of the group. Volatile, because it is set by the
	 * submitting thread and read by the tasks.
	 */
	volatile Progress progress;

	/**
	 * Creates an empty group, to which the tasks are added with
	 * {@link #add(Task)} or {@link #addAll(Collection)} before submitting them.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 */
	public TaskGroup(String key, String title) {
		if (Strings.isEmpty(key)) {
			throw new IllegalArgumentException("The key of the group can not be empty");
		}
		if (Strings.isEmpty(title)) {
			throw new IllegalArgumentException("The title of the group can not be empty");
		}
		this.key = key;
		this.title = title;
	}

	/**
	 * Creates a group with the given tasks, in the order of the collection.
	 *
	 * @param key   The key of the execution, the kind of process it runs.
	 * @param title The title of the execution, shown by the user interface.
	 * @param tasks The tasks of the group.
	 * @throws IllegalArgumentException If the key or the title is null or empty.
	 * @throws IllegalStateException    If a task already belongs to a group, or
	 *                                  is twice in the collection.
	 */
	public TaskGroup(String key, String title, Collection<? extends Task> tasks) {
		this(key, title);
		addAll(tasks);
	}

	/**
	 * Returns the key of the execution, the kind of process it runs.
	 *
	 * @return The key, never empty.
	 */
	public String getKey() {
		return key;
	}

	/**
	 * Returns the title of the execution, shown by the user interface.
	 *
	 * @return The title, never empty.
	 */
	public String getTitle() {
		return title;
	}

	/**
	 * Returns the message shown while the total work of the tasks is counted.
	 *
	 * @return The counting message.
	 */
	public String getCountingMessage() {
		return countingMessage;
	}

	/**
	 * Sets the message shown while the total work of the tasks is counted, before
	 * the group is submitted.
	 *
	 * @param countingMessage The counting message.
	 */
	public void setCountingMessage(String countingMessage) {
		this.countingMessage = countingMessage;
	}

	/**
	 * Returns the message shown while the tasks do their work.
	 *
	 * @return The processing message.
	 */
	public String getProcessingMessage() {
		return processingMessage;
	}

	/**
	 * Sets the message shown while the tasks do their work, before the group is
	 * submitted. When the group has a single task, the messages of the task
	 * replace it.
	 *
	 * @param processingMessage The processing message.
	 */
	public void setProcessingMessage(String processingMessage) {
		this.processingMessage = processingMessage;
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
