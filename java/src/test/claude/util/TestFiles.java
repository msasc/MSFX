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

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

import msfx.lib.util.Files;
import test.claude.Check;

/**
 * Tests {@link Files}: files found in the folders of the class path. The file
 * searched is the compiled class of this test, present in any run.
 *
 * @author Miquel Sas
 */
public class TestFiles {

	/**
	 * The compiled class of this test, relative to a folder of the class path.
	 */
	private static final String CLASS_FILE = "test/claude/util/TestFiles.class";

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestFiles");

		section("Class path");
		List<String> entries = Files.getClassPathEntries();
		report(!entries.isEmpty(), "Entries of the class path", String.valueOf(entries.size()), "at least one");

		section("Files found");
		String result;
		File found = null;
		try {
			found = Files.findFileFromClassPath(CLASS_FILE);
			result = String.valueOf(found.isFile());
		} catch (FileNotFoundException exc) {
			result = exc.getMessage();
		}
		equal("Relative name, found in a folder of the class path", result, "true");
		try {
			String backslashes = CLASS_FILE.replace('/', '\\');
			File again = Files.findFileFromClassPath(backslashes);
			result = String.valueOf(again.equals(found));
		} catch (FileNotFoundException exc) {
			result = exc.getMessage();
		}
		equal("Relative name with \\ as separator", result, "true");
		if (found != null) {
			String absolute = found.getAbsolutePath();
			try {
				File same = Files.findFileFromClassPath(absolute);
				result = same.getAbsolutePath();
			} catch (FileNotFoundException exc) {
				result = exc.getMessage();
			}
			equal("Absolute name, returned as is", result, absolute);
		}

		section("Files not found");
		error("Relative name not in the class path", FileNotFoundException.class,
				() -> Files.findFileFromClassPath("no/such/file.json"));
		File missing = new File("no_such_file.json");
		String absoluteMissing = missing.getAbsolutePath();
		error("Absolute name of a missing file", FileNotFoundException.class,
				() -> Files.findFileFromClassPath(absoluteMissing));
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
