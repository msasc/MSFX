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
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import msfx.lib.util.NumPy;
import test.claude.Check;

/**
 * Tests {@link NumPy}: arrays written and their bytes read back, the
 * signature, the version, the header with the type and the shape, the start of
 * the elements at a multiple of 64 bytes, and the elements little-endian. The
 * reading by numpy itself is checked by the tests of the Python module.
 *
 * @author Miquel Sas
 */
public class TestNumPy {

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestNumPy");

		section("Files");
		String result;
		try {
			ByteBuffer longs = written(file -> NumPy.writeInt64(file, new long[] { 1, -2, 3000000000000L }, 3));
			equal("Header of int64 (3)", header(longs), "{'descr': '<i8', 'fortran_order': False, 'shape': (3,), }");
			StringBuilder values = new StringBuilder();
			for (int i = 0; i < 3; i++) {
				values.append(longs.getLong());
				values.append(" ");
			}
			equal("Elements of int64", values.toString(), "1 -2 3000000000000 ");

			double[] doubles = { 1.5, -2.25, 3, 4, 5, 6.125 };
			ByteBuffer matrix = written(file -> NumPy.writeFloat64(file, doubles, 2, 3));
			equal("Header of float64 (2, 3)", header(matrix),
					"{'descr': '<f8', 'fortran_order': False, 'shape': (2, 3), }");
			int first = matrix.position();
			StringBuilder ends = new StringBuilder();
			ends.append(matrix.getDouble(first));
			ends.append(" ");
			ends.append(matrix.getDouble(first + 5 * Double.BYTES));
			equal("First and last element of float64, row-major", ends.toString(), "1.5 6.125");

			float[] floats = { 0.5f, Float.NaN, -1, 2 };
			ByteBuffer single = written(file -> NumPy.writeFloat32(file, floats, 2, 2));
			equal("Header of float32 (2, 2)", header(single),
					"{'descr': '<f4', 'fortran_order': False, 'shape': (2, 2), }");
			StringBuilder floatValues = new StringBuilder();
			for (int i = 0; i < 4; i++) {
				floatValues.append(single.getFloat());
				floatValues.append(" ");
			}
			equal("Elements of float32, NaN kept", floatValues.toString(), "0.5 NaN -1.0 2.0 ");
			result = "done";
		} catch (IOException exc) {
			result = exc.getMessage();
		}
		equal("Files written and read", result, "done");

		File unused = new File("unused.npy");
		error("A shape that does not match", IllegalArgumentException.class,
				() -> NumPy.writeFloat64(unused, new double[5], 2, 3));
		error("No shape", IllegalArgumentException.class, () -> NumPy.writeFloat64(unused, new double[5]));
	}

	/**
	 * Writes a file.
	 */
	@FunctionalInterface
	private interface FileWriter {
		/**
		 * @param file The file.
		 * @throws IOException If the file can not be written.
		 */
		void write(File file) throws IOException;
	}

	/**
	 * Writes a temporary file, reads its bytes and checks the signature, the
	 * version and the alignment.
	 *
	 * @param writer The writer of the file.
	 * @return The bytes, little-endian, positioned at the length of the header.
	 * @throws IOException If the file can not be written or read.
	 */
	private static ByteBuffer written(FileWriter writer) throws IOException {
		File file = File.createTempFile("TestNumPy", ".npy");
		byte[] bytes;
		try {
			writer.write(file);
			bytes = Files.readAllBytes(file.toPath());
		} finally {
			file.delete();
		}
		ByteBuffer buffer = ByteBuffer.wrap(bytes);
		buffer.order(ByteOrder.LITTLE_ENDIAN);
		boolean magic = (bytes[0] & 0xFF) == 0x93 && bytes[1] == 'N' && bytes[5] == 'Y';
		StringBuilder signature = new StringBuilder();
		signature.append(magic);
		signature.append(" ");
		signature.append(bytes[6]);
		signature.append(".");
		signature.append(bytes[7]);
		equal("Signature and version 1.0", signature.toString(), "true 1.0");
		buffer.position(8);
		return buffer;
	}

	/**
	 * Reads the header text, checks that the elements start at a multiple of 64
	 * bytes and leaves the buffer at the first element.
	 *
	 * @param buffer The bytes, positioned at the length of the header.
	 * @return The header text, without the padding and the new line.
	 */
	private static String header(ByteBuffer buffer) {
		int length = buffer.getShort() & 0xFFFF;
		byte[] text = new byte[length];
		buffer.get(text);
		int start = buffer.position();
		equal("Elements aligned to 64 bytes", String.valueOf(start % 64), "0");
		String header = new String(text, StandardCharsets.US_ASCII);
		equal("Header ended by a new line", String.valueOf(header.endsWith("\n")), "true");
		String trimmed = header.strip();
		return trimmed;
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
