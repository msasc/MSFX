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
package msfx.lib.log;

/**
 * Levels of the log entries, from the most to the least severe. A log writes
 * the entries of its minimum level and the more severe ones.
 *
 * @author Miquel Sas
 */
public enum Level {
	/** A failure: something did not work. */
	ERROR,
	/** Something unexpected that did not stop the work. */
	WARNING,
	/** A relevant event of the normal work. */
	INFO,
	/** Detail to follow the work while developing. */
	DEBUG,
	/** Finest detail. */
	TRACE;

	/**
	 * @param minimum The minimum level written.
	 * @return Whether an entry of this level is written by a log of the minimum
	 *         level: it is as severe or more.
	 */
	public boolean isWritten(Level minimum) {
		return ordinal() <= minimum.ordinal();
	}
}
