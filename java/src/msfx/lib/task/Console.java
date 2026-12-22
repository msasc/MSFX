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
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.BinaryOperator;

/**
 * The console of an execution: the lines that its tasks write, kept by its
 * progress and read by the user interface through
 * {@link Execution#getConsole(long)}. It is internal to the package.
 * <p>
 * <b>Numbering.</b> Every line gets a number when it is written, from zero, in
 * the order of the writes. The console keeps the last {@link #CAPACITY} lines;
 * an older line is dropped when a new one takes its place, and the number of
 * lines dropped follows from the numbers.
 * <p>
 * <b>Reading.</b> A reader asks for the lines from a number, the next one it
 * has not read, and gets them with the number to ask next time. Nothing is
 * consumed, so any number of readers can follow the same console, each at its
 * own pace. A reader that fell behind by more than the capacity gets the lines
 * from the oldest one kept, and tells the lines it missed from the number of
 * the first line returned.
 * <p>
 * <b>Threads.</b> Any number of threads write at a time without locks: a write
 * takes the next number from an atomic counter and puts the line in its slot of
 * a ring, never over a newer line. A reader stops at the first line not put
 * yet, so the lines it returns are always consecutive, and the next read
 * returns that line and the following ones.
 *
 * @author Miquel Sas
 */
final class Console {

	/**
	 * The number of lines kept, the last ones written.
	 */
	static final int CAPACITY = 10000;

	/**
	 * A line with its number.
	 *
	 * @param number The number, from zero in the order of the writes.
	 * @param text   The text.
	 */
	private record Line(long number, String text) {
	}

	/**
	 * Chooses the line left in a slot: the one given, unless the slot already
	 * holds a newer one, put by a writer that overtook a slower one by a whole
	 * ring.
	 */
	private static final BinaryOperator<Line> NEWER = (current, given) -> {
		if (current == null || current.number() < given.number()) {
			return given;
		}
		return current;
	};

	/**
	 * The ring of the lines kept: the line of number n is in the slot n modulo
	 * the capacity.
	 */
	private final AtomicReferenceArray<Line> ring = new AtomicReferenceArray<>(CAPACITY);
	/**
	 * The number of the next line to write, which is also the number of lines
	 * written.
	 */
	private final AtomicLong next = new AtomicLong();

	/**
	 * Creates an empty console.
	 */
	Console() {
	}

	/**
	 * Writes a line, from any thread, without blocking. A null text is written
	 * as an empty line.
	 *
	 * @param text The text of the line.
	 */
	void write(String text) {
		if (text == null) {
			text = "";
		}
		long number = next.getAndIncrement();
		int slot = (int) (number % CAPACITY);
		Line line = new Line(number, text);
		ring.accumulateAndGet(slot, line, NEWER);
	}

	/**
	 * Reads the lines from a number on, the ones written so far and still kept.
	 * The lines returned are consecutive: from the number asked, or from the
	 * oldest line kept if the one asked was dropped, up to the last line written,
	 * or up to the first one that a writer has not put yet.
	 *
	 * @param fromLine The number of the first line to read, the next line of the
	 *                 last read, zero the first time.
	 * @return The lines, with the number of the first one and the number to ask
	 *         in the next read.
	 * @throws IllegalArgumentException If the number is negative or beyond the
	 *                                  lines written.
	 */
	ConsoleLines read(long fromLine) {
		long written = next.get();
		if (fromLine < 0 || fromLine > written) {
			StringBuilder msg = new StringBuilder();
			msg.append("Invalid line number ");
			msg.append(fromLine);
			msg.append(", lines written ");
			msg.append(written);
			throw new IllegalArgumentException(msg.toString());
		}
		long oldest = Math.max(0, written - CAPACITY);
		long first = Math.max(fromLine, oldest);
		List<String> lines = new ArrayList<>();
		long number = first;
		while (number < written) {
			int slot = (int) (number % CAPACITY);
			Line line = ring.get(slot);
			// Not put yet, or overwritten by a newer line while reading: the lines read
			// so far are consecutive, and the next read goes on from here.
			if (line == null || line.number() != number) {
				break;
			}
			lines.add(line.text());
			number++;
		}
		ConsoleLines read = new ConsoleLines(first, lines, number);
		return read;
	}
}
