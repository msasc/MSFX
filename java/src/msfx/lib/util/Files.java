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

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * File utilities.
 * <p>
 * Files that an application reads, like its connection file, are not named by
 * a path relative to the working directory, which depends on how the
 * application is launched. Their folders are added to the class path at
 * startup, and the files are found there, by a name relative to those
 * folders.
 *
 * @author Miquel Sas
 */
public class Files {

	/**
	 * Private constructor, only static methods.
	 */
	private Files() {
	}

	/**
	 * @return The entries of the class path, folders and jars, in order.
	 */
	public static List<String> getClassPathEntries() {
		String classPath = System.getProperty("java.class.path");
		String[] entries = classPath.split(File.pathSeparator);
		return List.of(entries);
	}

	/**
	 * Finds a file in the folders of the class path, searched in order: the
	 * first folder that holds the file gives it. An absolute name is returned as
	 * is when the file exists. A relative name is searched only in the class
	 * path, never in the working directory.
	 *
	 * @param name The name of the file, relative to a folder of the class path,
	 *             with / or \ as separator, or an absolute path.
	 * @return The file.
	 * @throws FileNotFoundException If the file is not found.
	 */
	public static File findFileFromClassPath(String name) throws FileNotFoundException {
		File file = new File(name);
		if (file.isAbsolute()) {
			if (file.isFile()) {
				return file;
			}
			StringBuilder msg = new StringBuilder();
			msg.append("File not found: ");
			msg.append(name);
			throw new FileNotFoundException(msg.toString());
		}
		List<String> entries = getClassPathEntries();
		for (String entry : entries) {
			File folder = new File(entry);
			if (!folder.isDirectory()) {
				continue;
			}
			File candidate = new File(folder, name);
			if (candidate.isFile()) {
				return candidate;
			}
		}
		StringBuilder msg = new StringBuilder();
		msg.append("File not found in the class path: ");
		msg.append(name);
		throw new FileNotFoundException(msg.toString());
	}
}
