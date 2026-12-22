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

import java.time.Duration;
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

	/**
	 * Writes a duration as hours, minutes and seconds, HH:MM:SS, the hours with
	 * at least two digits and beyond 24 when the duration is longer than a day.
	 * The fraction of a second is dropped.
	 *
	 * @param duration The duration, zero or positive.
	 * @return The text, like 00:02:15 or 31:40:05.
	 */
	public static String toHMS(Duration duration) {
		long seconds = duration.getSeconds();
		long hours = seconds / 3600;
		long minutes = (seconds / 60) % 60;
		long secs = seconds % 60;
		String hh = Strings.leftPad(hours, 2, "0");
		String mm = Strings.leftPad(minutes, 2, "0");
		String ss = Strings.leftPad(secs, 2, "0");
		StringBuilder text = new StringBuilder();
		text.append(hh);
		text.append(":");
		text.append(mm);
		text.append(":");
		text.append(ss);
		return text.toString();
	}
}
