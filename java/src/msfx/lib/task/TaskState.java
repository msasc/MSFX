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
 * The states of a task through its lifecycle. A task starts READY, moves to
 * RUNNING, and ends in one of the final states SUCCEEDED, FAILED or CANCELLED.
 * A task may also be cancelled before it starts.
 *
 * @author Miquel Sas
 */
public enum TaskState {
	/**
	 * The task is ready to be executed.
	 */
	READY,
	/**
	 * The task is running.
	 */
	RUNNING,
	/**
	 * The task has completed successfully.
	 */
	SUCCEEDED,
	/**
	 * The task has been cancelled before completing, either before it started or
	 * while it was running.
	 */
	CANCELLED,
	/**
	 * The task has failed, an exception can be retrieved from the task.
	 */
	FAILED

}
