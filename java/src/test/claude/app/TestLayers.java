/*
 * Copyright (c) 2027 Miquel Sas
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
package test.claude.app;

import static test.claude.Check.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import test.claude.Check;

/**
 * Checks what each layer of the code is allowed to use (ADR 0048), reading the
 * names written in the compiled classes, so a class used without an import is
 * seen too:
 * <ol>
 * <li>The library never uses an application.</li>
 * <li>The rest of the library never uses its trading part,
 * <code>msfx.lib.trade</code>.</li>
 * <li>In the trading part, only <code>msfx.lib.trade.ui</code> uses JavaFX and
 * the desktop, so the rest serves a program without screens.</li>
 * </ol>
 *
 * @author Miquel Sas
 */
public class TestLayers {

	/**
	 * The compiled class of the session, that tells the folder of the classes.
	 */
	private static final String CLASS_FILE = "msfx/lib/app/Session.class";
	/**
	 * The folder of the library.
	 */
	private static final String LIB = "msfx/lib/";
	/**
	 * The folder of the trading part of the library.
	 */
	private static final String TRADE = "msfx/lib/trade/";
	/**
	 * The folder of the user interface of the trading part.
	 */
	private static final String TRADE_UI = "msfx/lib/trade/ui/";
	/**
	 * The names of the applications.
	 */
	private static final String APP_NAMES = "msfx/app/";
	/**
	 * The names of JavaFX.
	 */
	private static final String JAVAFX_NAMES = "javafx/";
	/**
	 * The names of the desktop.
	 */
	private static final String UI_NAMES = "msfx/lib/ui/";

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestLayers");

		String found;
		try {
			found = check();
		} catch (IOException exc) {
			found = exc.toString();
		}
		equal("No class uses what its layer does not allow", found, "");
	}

	/**
	 * Reads all the classes of the library.
	 *
	 * @return The uses not allowed, one per line, empty if there are none.
	 * @throws IOException If the classes can not be read.
	 */
	private static String check() throws IOException {
		File file = msfx.lib.util.Files.findFileFromClassPath(CLASS_FILE);
		Path root = file.toPath().getParent().getParent().getParent().getParent();
		Path library = root.resolve(LIB);
		Predicate<Path> isClass = path -> path.toString().endsWith(".class");
		List<Path> classes;
		try (Stream<Path> paths = Files.walk(library)) {
			classes = paths.filter(isClass).toList();
		}
		StringBuilder found = new StringBuilder();
		for (Path path : classes) {
			String name = root.relativize(path).toString().replace('\\', '/');
			// The names of the classes used are in the file as plain text.
			byte[] bytes = Files.readAllBytes(path);
			String content = new String(bytes, StandardCharsets.ISO_8859_1);
			reject(found, name, content, APP_NAMES);
			if (!name.startsWith(TRADE)) {
				reject(found, name, content, TRADE);
				continue;
			}
			if (!name.startsWith(TRADE_UI)) {
				reject(found, name, content, JAVAFX_NAMES);
				reject(found, name, content, UI_NAMES);
				reject(found, name, content, TRADE_UI);
			}
		}
		return found.toString();
	}

	/**
	 * Adds a use not allowed.
	 *
	 * @param found   The uses found, where it is added.
	 * @param name    The name of the class.
	 * @param content What the class has written.
	 * @param names   The start of the names it can not use.
	 */
	private static void reject(StringBuilder found, String name, String content, String names) {
		if (!content.contains(names)) {
			return;
		}
		found.append(name);
		found.append(" uses ");
		found.append(names);
		found.append("\n");
	}

	/**
	 * Entry point to run this test alone.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		run();
		Check.summary();
	}
}
