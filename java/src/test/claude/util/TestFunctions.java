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

package test.claude.util;

import static test.claude.Check.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import msfx.lib.log.Level;
import msfx.lib.util.LazyMap;
import msfx.lib.util.UUIDs;
import msfx.lib.util.function.Consumer;
import msfx.lib.util.function.Function;
import test.claude.Check;

/**
 * Tests {@link Consumer} and {@link Function}: the exception type parameter is
 * inferred as RuntimeException when the lambda throws no checked exception, so
 * the caller has nothing to catch, and as the checked exception thrown
 * otherwise. That this class compiles is part of the test: the calls without
 * a checked exception have no try block. Also {@link LazyMap}, whose loader
 * and updates are these functions.
 *
 * @author Miquel Sas
 */
public class TestFunctions {

	/**
	 * Calls a consumer for each item, as a reader would for each record.
	 *
	 * @param <E>    The exception thrown by the consumer.
	 * @param items  The items.
	 * @param action The consumer of the index and the item.
	 * @throws E If the consumer throws it.
	 */
	private static <E extends Exception> void forEach(List<String> items, Consumer.P2<Integer, String, E> action) throws E {
		for (int i = 0; i < items.size(); i++) {
			action.call(i, items.get(i));
		}
	}

	/**
	 * Maps each item with a function.
	 *
	 * @param <R>    The type of the result.
	 * @param <E>    The exception thrown by the function.
	 * @param items  The items.
	 * @param mapper The function.
	 * @return The results.
	 * @throws E If the function throws it.
	 */
	private static <R, E extends Exception> List<R> map(List<String> items, Function.P1<String, R, E> mapper) throws E {
		List<R> results = new ArrayList<>();
		for (String item : items) {
			results.add(mapper.call(item));
		}
		return results;
	}

	/**
	 * Returns the length of a text, failing with a checked exception if it is
	 * empty.
	 *
	 * @param text The text.
	 * @return The length.
	 * @throws IOException If the text is empty.
	 */
	private static int lengthOf(String text) throws IOException {
		if (text.isEmpty()) {
			throw new IOException("Empty text");
		}
		return text.length();
	}

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestFunctions");

		List<String> items = List.of("LCZ", "RSA", "ABCD");

		section("Without checked exceptions: no try block");
		StringBuilder visited = new StringBuilder();
		forEach(items, (index, item) -> {
			visited.append(index);
			visited.append(item);
		});
		report(visited.toString().equals("0LCZ1RSA2ABCD"), "Consumer.P2", visited.toString(), "0LCZ1RSA2ABCD");

		List<Integer> lengths = map(items, item -> item.length());
		report(lengths.toString().equals("[3, 3, 4]"), "Function.P1", lengths.toString(), "[3, 3, 4]");

		Function.P6<Integer, Integer, Integer, Integer, Integer, Integer, Integer, RuntimeException> sum;
		sum = (a, b, c, d, e, f) -> a + b + c + d + e + f;
		String total = String.valueOf(sum.call(1, 2, 3, 4, 5, 6));
		report(total.equals("21"), "Function.P6 in a variable, E given as RuntimeException", total, "21");

		section("With a checked exception: inferred and caught");
		String result;
		try {
			result = map(items, item -> lengthOf(item)).toString();
		} catch (IOException exc) {
			result = exc.getMessage();
		}
		report(result.equals("[3, 3, 4]"), "Function.P1 throwing IOException, no error", result, "[3, 3, 4]");

		try {
			result = map(List.of("LCZ", ""), item -> lengthOf(item)).toString();
		} catch (IOException exc) {
			result = exc.getMessage();
		}
		report(result.equals("Empty text"), "Function.P1 throwing IOException, caught as IOException", result, "Empty text");

		Consumer.P0<IOException> failing = () -> {
			throw new IOException("Failed");
		};
		try {
			failing.call();
			result = "no error";
		} catch (IOException exc) {
			result = exc.getMessage();
		}
		report(result.equals("Failed"), "Consumer.P0 in a variable, E given as IOException", result, "Failed");

		lazyMap();
		uuids();
	}

	/**
	 * Checks {@link UUIDs#timeOrdered()}: the layout of version 7, uniqueness,
	 * and the order of UUIDs of different milliseconds; and the levels of the
	 * log.
	 */
	private static void uuids() {
		section("Time-ordered UUIDs");
		String uuid = UUIDs.timeOrdered();
		boolean layout = uuid.matches("[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");
		report(layout, "Layout of version 7", uuid, "xxxxxxxx-xxxx-7xxx-[89ab]xxx-xxxxxxxxxxxx");
		Set<String> uuids = new HashSet<>();
		for (int i = 0; i < 100000; i++) {
			uuids.add(UUIDs.timeOrdered());
		}
		equal("100000 created, all different", String.valueOf(uuids.size()), "100000");
		String first = UUIDs.timeOrdered();
		try {
			Thread.sleep(2);
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
		}
		String second = UUIDs.timeOrdered();
		report(first.compareTo(second) < 0, "Of a later millisecond, sorts after", second, first);

		section("Log levels");
		StringBuilder written = new StringBuilder();
		for (Level level : Level.values()) {
			if (level.isWritten(Level.INFO)) {
				written.append(level);
				written.append(" ");
			}
		}
		equal("Written by a log of minimum INFO", written.toString().trim(), "ERROR WARNING INFO");
	}

	/**
	 * Checks {@link LazyMap}: a value loaded once and kept, a null not kept,
	 * updates, removals, the exception of the loader, and the loads of
	 * concurrent callers: one per key, the keys loaded in parallel.
	 */
	private static void lazyMap() {
		section("Lazy map");
		AtomicInteger loads = new AtomicInteger();
		Function.P1<String, String, IOException> loader = key -> {
			loads.incrementAndGet();
			if (key.equals("none")) {
				return null;
			}
			if (key.equals("fail")) {
				throw new IOException("Load failed");
			}
			return key.toUpperCase();
		};
		LazyMap<String, String, IOException> map = new LazyMap<>(loader);
		StringBuilder b = new StringBuilder();
		try {
			b.append(map.get("a"));
			b.append(map.get("a"));
			b.append(" ");
			b.append(loads.get());
			equal("Loaded once and kept", b.toString(), "AA 1");

			b.setLength(0);
			b.append(map.get("none"));
			b.append(map.get("none"));
			b.append(" ");
			b.append(loads.get());
			equal("A null is not kept", b.toString(), "nullnull 3");

			Function.P1<String, String, IOException> append = value -> value.concat("+");
			b.setLength(0);
			b.append(map.update("a", append));
			b.append(" ");
			b.append(map.get("a"));
			b.append(" ");
			b.append(map.update("b", append));
			b.append(" ");
			b.append(loads.get());
			equal("Update of a kept value, and of one loaded first", b.toString(), "A+ A+ B+ 4");

			Function.P1<String, String, IOException> keep = value -> null;
			equal("An update that returns null keeps the value", map.update("a", keep), "A+");

			map.remove("a");
			b.setLength(0);
			b.append(map.get("a"));
			b.append(" ");
			b.append(loads.get());
			map.clear();
			b.append(" ");
			b.append(map.get("b"));
			b.append(" ");
			b.append(loads.get());
			equal("Removed and cleared: loaded again", b.toString(), "A 5 B 6");
		} catch (IOException exc) {
			report(false, "Lazy map", exc.getMessage(), "no error");
		}
		error("The exception of the loader", IOException.class, () -> map.get("fail"));

		AtomicInteger slowLoads = new AtomicInteger();
		AtomicInteger running = new AtomicInteger();
		AtomicInteger maxRunning = new AtomicInteger();
		Function.P1<String, String, RuntimeException> slow = key -> {
			slowLoads.incrementAndGet();
			int now = running.incrementAndGet();
			maxRunning.accumulateAndGet(now, Math::max);
			try {
				Thread.sleep(200);
			} catch (InterruptedException exc) {
				Thread.currentThread().interrupt();
			}
			running.decrementAndGet();
			return key;
		};
		LazyMap<String, String, RuntimeException> slowMap = new LazyMap<>(slow);
		List<Thread> threads = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			Runnable same = () -> slowMap.get("same");
			threads.add(new Thread(same));
		}
		runAll(threads);
		equal("Eight callers of a key: one load", String.valueOf(slowLoads.get()), "1");
		threads.clear();
		slowLoads.set(0);
		maxRunning.set(0);
		for (int i = 0; i < 4; i++) {
			String key = String.valueOf(i);
			Runnable other = () -> slowMap.get(key);
			threads.add(new Thread(other));
		}
		runAll(threads);
		StringBuilder parallel = new StringBuilder();
		parallel.append(slowLoads.get());
		parallel.append(" loads, ");
		parallel.append(maxRunning.get() > 1 ? "in parallel" : "one after another");
		equal("Four keys loaded by four callers", parallel.toString(), "4 loads, in parallel");
	}

	/**
	 * Starts the threads and waits for them all.
	 *
	 * @param threads The threads.
	 */
	private static void runAll(List<Thread> threads) {
		for (Thread thread : threads) {
			thread.start();
		}
		for (Thread thread : threads) {
			try {
				thread.join();
			} catch (InterruptedException exc) {
				Thread.currentThread().interrupt();
			}
		}
	}

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		summary();
	}
}
