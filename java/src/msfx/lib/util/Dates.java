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
package msfx.lib.util;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Date and time utilities, added as they are needed.
 *
 * @author Miquel Sas
 */
public class Dates {
	private Dates() { }

	/**
	 * Returns the milliseconds since the epoch of a date-time in UTC.
	 *
	 * @param time The date-time, in UTC.
	 * @return The milliseconds since 1970-01-01T00:00Z.
	 */
	public static long toEpochMilli(LocalDateTime time) {
		Instant instant = time.toInstant(ZoneOffset.UTC);
		long millis = instant.toEpochMilli();
		return millis;
	}

	/**
	 * Returns the date-time in UTC of some milliseconds since the epoch.
	 *
	 * @param millis The milliseconds since 1970-01-01T00:00Z.
	 * @return The date-time, in UTC.
	 */
	public static LocalDateTime fromEpochMilli(long millis) {
		Instant instant = Instant.ofEpochMilli(millis);
		LocalDateTime time = LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
		return time;
	}
}
