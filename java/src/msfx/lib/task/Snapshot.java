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

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * The progress of an execution at a point in time, taken with
 * {@link Execution#getSnapshot()}: all the information the user interface
 * shows, in one call. It is a copy that is not updated: to follow the
 * execution, the user interface takes a new snapshot from a timer, started
 * when the execution is submitted and stopped when {@link #hasEnded()}.
 * <p>
 * <b>State.</b> The state of the execution, {@link #getState()}, is COUNTING
 * or RUNNING while it runs, and its final state once it ends: SUCCEEDED,
 * FAILED or CANCELLED, see {@link ExecutionState}. Once ended, the message
 * tells the final state: "Execution succeeded", "Execution failed" or
 * "Execution was cancelled". A failed execution gives its cause with
 * {@link #getFailure()}.
 * <p>
 * <b>Phases.</b> An execution runs in two phases, told apart by the state.
 * While counting, the work done and the total work are the tasks counted and
 * the tasks to count, and there are no estimates: the total work of the
 * execution is not known yet. While processing, they are the units of work of
 * the tasks, and the estimates are projected from the rate of the processing
 * alone, so that the time spent counting does not spoil it. An execution with
 * nothing to count starts processing at once.
 * <p>
 * <b>Times.</b> The start time and the elapsed duration cover the whole
 * execution, the counting included, and do not change when the processing
 * starts. Once ended, the snapshot is frozen at the end time and the
 * estimates are the actual values.
 * <p>
 * <b>Indeterminate.</b> An execution with any indeterminate task has no work
 * figures and no estimates until it ends: only the title, the message and the
 * times.
 * <p>
 * <b>Cancel.</b> From a cancel request on the execution, from the user
 * interface, by a task or by the failure of a task, the snapshot tells it and
 * shows the cancelling message of the group until all the tasks have
 * terminated. A cancel requested while counting cancels the whole execution:
 * the processing is not launched, and the snapshot stays in the counting
 * until the end.
 *
 * @author Miquel Sas
 */
public final class Snapshot {
	/**
	 * The title of the execution.
	 */
	String title;
	/**
	 * The state of the execution.
	 */
	ExecutionState state;
	/**
	 * The time when the execution started, null if it has not started.
	 */
	LocalDateTime startTime;
	/**
	 * The time when the snapshot was taken.
	 */
	LocalDateTime currentTime;
	/**
	 * The time when the execution ended, null if it has not ended.
	 */
	LocalDateTime endTime;
	/**
	 * The time when the execution is expected to end, the end time once ended,
	 * null if it can not be estimated.
	 */
	LocalDateTime expectedEndTime;
	/**
	 * The last message notified, empty if none or null.
	 */
	String message;
	/**
	 * The work done when the snapshot was taken.
	 */
	long workDone;
	/**
	 * The total work, zero if not known.
	 */
	long totalWork;
	/**
	 * True if the total work of the execution is unknown.
	 */
	boolean indeterminate;
	/**
	 * True if a cancel has been requested on the execution.
	 */
	boolean cancelRequested;
	/**
	 * The exception of the first task that failed, once the execution has ended
	 * FAILED, null otherwise.
	 */
	Exception failure;
	/**
	 * The duration from the start to the current time, or to the end time once
	 * ended, null if the execution has not started.
	 */
	Duration elapsedDuration;
	/**
	 * The estimated duration of the whole execution, the actual one once ended,
	 * null if it can not be estimated.
	 */
	Duration estimatedDuration;
	/**
	 * The duration estimated to be pending until the end, zero once ended, null
	 * if it can not be estimated.
	 */
	Duration pendingDuration;

	/**
	 * Creates an empty snapshot, filled by the progress that takes it.
	 */
	Snapshot() {
	}

	/**
	 * Returns the title of the execution, given with its group.
	 *
	 * @return The title, never empty.
	 */
	public String getTitle() {
		return title;
	}

	/**
	 * Returns the state of the execution: COUNTING or RUNNING while it runs, and
	 * its final state once it ends.
	 *
	 * @return The state, never null.
	 */
	public ExecutionState getState() {
		return state;
	}

	/**
	 * Returns the time when the execution started, when it was submitted.
	 *
	 * @return The start time, or null if the execution has not started.
	 */
	public LocalDateTime getStartTime() {
		return startTime;
	}

	/**
	 * Returns the time when the snapshot was taken.
	 *
	 * @return The current time.
	 */
	public LocalDateTime getCurrentTime() {
		return currentTime;
	}

	/**
	 * Returns the time when the execution ended.
	 *
	 * @return The end time, or null if the execution has not ended.
	 */
	public LocalDateTime getEndTime() {
		return endTime;
	}

	/**
	 * Tells whether the whole execution has ended, all its tasks terminated, so
	 * that the user interface can stop following it. Once ended, the snapshot is
	 * frozen at the end time, the estimates are the actual values and the state
	 * is the final one.
	 *
	 * @return True if the execution has ended.
	 */
	public boolean hasEnded() {
		return endTime != null;
	}

	/**
	 * Returns the time when the execution is expected to end, the end time once
	 * ended.
	 *
	 * @return The expected end time, or null if it can not be estimated yet:
	 *         while counting, without total work or without work done.
	 */
	public LocalDateTime getExpectedEndTime() {
		return expectedEndTime;
	}

	/**
	 * Tells whether a cancel has been requested on the execution, from the user
	 * interface, by a task or by the failure of a task. The execution goes on
	 * until its tasks stop, and then ends.
	 *
	 * @return True if a cancel has been requested.
	 */
	public boolean isCancelRequested() {
		return cancelRequested;
	}

	/**
	 * Returns the cause of the failure of the execution, for the user interface
	 * to show it with the final message: the exception of the first task that
	 * failed, in its count or in its work. The first failure is the cause; the
	 * rest of the tasks were cancelled because of it, or failed after it.
	 * <p>
	 * It is given only once the execution has ended FAILED. It is null in any
	 * other state, and also when the execution failed because an error passed
	 * through a task: an error is not kept, it reaches the thread of the pool,
	 * which prints it.
	 *
	 * @return The exception, or null.
	 */
	public Exception getFailure() {
		return failure;
	}

	/**
	 * Returns the message that describes what is being done: the counting
	 * message while counting, and the processing message, or the messages of
	 * the task when it is alone in its group, while processing. From a cancel
	 * request until the end, the cancelling message. Once ended, the message of
	 * the final state.
	 *
	 * @return The message, empty if none was notified or it was null, never
	 *         null.
	 */
	public String getMessage() {
		return message;
	}

	/**
	 * Returns the work done when the snapshot was taken: the tasks counted while
	 * counting, the units of work of the tasks while processing.
	 *
	 * @return The work done, always zero for an indeterminate execution.
	 */
	public long getWorkDone() {
		return workDone;
	}

	/**
	 * Returns the total work to do: the tasks to count while counting, the sum of
	 * the totals of the tasks while processing.
	 *
	 * @return The total work, zero if not known, always zero for an
	 *         indeterminate execution.
	 */
	public long getTotalWork() {
		return totalWork;
	}

	/**
	 * Tells whether the execution is indeterminate, that is, whether its total
	 * work is unknown because any of its tasks is. An indeterminate execution has
	 * no work and no estimates until it ends.
	 *
	 * @return True if the execution is indeterminate.
	 */
	public boolean isIndeterminate() {
		return indeterminate;
	}

	/**
	 * Returns the duration elapsed from the start to the current time, or to the
	 * end time once ended, the counting included.
	 *
	 * @return The elapsed duration, or null if the execution has not started.
	 */
	public Duration getElapsedDuration() {
		return elapsedDuration;
	}

	/**
	 * Returns the estimated duration of the whole execution, the counting
	 * included, the actual duration once ended. It is never shorter than the
	 * elapsed duration.
	 *
	 * @return The estimated duration, or null if it can not be estimated yet:
	 *         while counting, without total work or without work done.
	 */
	public Duration getEstimatedDuration() {
		return estimatedDuration;
	}

	/**
	 * Returns the duration estimated to be pending until the end, zero once
	 * ended. It is never negative.
	 *
	 * @return The pending duration, or null if it can not be estimated yet:
	 *         while counting, without total work or without work done.
	 */
	public Duration getPendingDuration() {
		return pendingDuration;
	}
}
