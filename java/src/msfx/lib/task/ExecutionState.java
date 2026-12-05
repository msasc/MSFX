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

/**
 * The states of an execution, read with {@link Snapshot#getState()}. An
 * execution starts when it is submitted, COUNTING if the pool counts the total
 * work of its tasks, then RUNNING while the tasks do their work, and ends in
 * one of the final states SUCCEEDED, FAILED or CANCELLED. An execution with
 * nothing to count starts RUNNING; one cancelled while counting ends without
 * RUNNING.
 * <p>
 * The final state is resolved from the states of the tasks once all have
 * terminated, by precedence: FAILED if any task failed, CANCELLED otherwise if
 * any was cancelled, SUCCEEDED if all succeeded. The tasks of a group are meant
 * to succeed together, so a part done is not a success.
 *
 * @author Miquel Sas
 */
public enum ExecutionState {
	/**
	 * The pool is counting the total work of the tasks, before any of them
	 * starts.
	 */
	COUNTING,
	/**
	 * The tasks are doing their work, or waiting for a thread of the pool to do
	 * it.
	 */
	RUNNING,
	/**
	 * All the tasks have succeeded, also when the group has no tasks.
	 */
	SUCCEEDED,
	/**
	 * No task failed, and at least one was cancelled: the work was not done
	 * whole.
	 */
	CANCELLED,
	/**
	 * At least one task failed, by an exception or by an error that passed
	 * through and left it running.
	 */
	FAILED

}
