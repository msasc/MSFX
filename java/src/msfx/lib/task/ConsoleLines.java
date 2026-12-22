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

import java.util.List;

/**
 * The lines of the console of an execution returned by a read, see
 * {@link Execution#getConsole(long)}: consecutive lines, the number of the
 * first one and the number to ask in the next read. If the first line is
 * after the one asked, the lines in between were dropped before they were
 * read: the console keeps only the last ones.
 *
 * @param firstLine The number of the first line returned, or of the next line
 *                  to be written if none is returned.
 * @param lines     The lines, in the order they were written, possibly none.
 * @param nextLine  The number of the line to ask in the next read.
 * @author Miquel Sas
 */
public record ConsoleLines(long firstLine, List<String> lines, long nextLine) {
}
