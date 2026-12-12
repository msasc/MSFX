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
 * A log, where the code writes what happens. It is the narrow interface that
 * the lower packages, like db and task, receive: they never see the session
 * that implements it, which writes to its system table of logs.
 * <p>
 * Writing to a log never fails the code that writes: a log that can not
 * write prints the entry to the standard error.
 *
 * @author Miquel Sas
 */
public interface Log {

	/**
	 * Writes an entry, if its level is written by the log.
	 *
	 * @param level     The level.
	 * @param source    Where the entry comes from, normally a class name.
	 * @param message   The message.
	 * @param exception The exception, or null.
	 */
	void log(Level level, String source, String message, Throwable exception);

	/**
	 * Writes an error.
	 *
	 * @param source    Where the entry comes from, normally a class name.
	 * @param message   The message.
	 * @param exception The exception, or null.
	 */
	default void error(String source, String message, Throwable exception) {
		log(Level.ERROR, source, message, exception);
	}

	/**
	 * Writes a warning.
	 *
	 * @param source  Where the entry comes from, normally a class name.
	 * @param message The message.
	 */
	default void warning(String source, String message) {
		log(Level.WARNING, source, message, null);
	}

	/**
	 * Writes an information entry.
	 *
	 * @param source  Where the entry comes from, normally a class name.
	 * @param message The message.
	 */
	default void info(String source, String message) {
		log(Level.INFO, source, message, null);
	}

	/**
	 * Writes a debug entry.
	 *
	 * @param source  Where the entry comes from, normally a class name.
	 * @param message The message.
	 */
	default void debug(String source, String message) {
		log(Level.DEBUG, source, message, null);
	}

	/**
	 * Writes a trace entry.
	 *
	 * @param source  Where the entry comes from, normally a class name.
	 * @param message The message.
	 */
	default void trace(String source, String message) {
		log(Level.TRACE, source, message, null);
	}
}
