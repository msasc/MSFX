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

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * UUID utilities.
 *
 * @author Miquel Sas
 */
public final class UUIDs {

	/**
	 * Private constructor, only static methods.
	 */
	private UUIDs() {
	}

	/**
	 * Returns a new time-ordered UUID, in the layout of version 7: the
	 * milliseconds since the epoch in the first 48 bits, then the version, 12
	 * random bits, the variant and 62 random bits. As text, UUIDs of different
	 * milliseconds sort in the order they were created, so a primary key made of
	 * them grows at its end. Within the same millisecond the order is random.
	 * <p>
	 * The random bits make it unique across threads and processes without
	 * coordination; they are not meant to be unguessable.
	 *
	 * @return The UUID, 36 characters in lower case.
	 */
	public static String timeOrdered() {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		long millis = System.currentTimeMillis();
		long randomA = random.nextLong(1L << 12);
		long randomB = random.nextLong() & 0x3FFFFFFFFFFFFFFFL;
		long mostSignificant = (millis << 16) | (0x7L << 12) | randomA;
		long leastSignificant = 0x8000000000000000L | randomB;
		UUID uuid = new UUID(mostSignificant, leastSignificant);
		return uuid.toString();
	}
}
