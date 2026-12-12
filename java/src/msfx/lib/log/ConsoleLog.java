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

import java.time.LocalDateTime;

/**
 * A log that prints to the standard error: the log of the objects that have
 * not received the one of their session yet, and the fallback of a session
 * that can not write to its table. It writes every level.
 *
 * @author Miquel Sas
 */
public class ConsoleLog implements Log {

	/**
	 * Creates the log.
	 */
	public ConsoleLog() {
	}

	/**
	 * Prints the entry: the time, the level, the source and the message on one
	 * line, followed by the stack trace of the exception, if any.
	 */
	@Override
	public void log(Level level, String source, String message, Throwable exception) {
		StringBuilder line = new StringBuilder();
		line.append(LocalDateTime.now());
		line.append(" ");
		line.append(level);
		line.append(" ");
		line.append(source);
		line.append(": ");
		line.append(message);
		System.err.println(line);
		if (exception != null) {
			exception.printStackTrace();
		}
	}
}
