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
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Writes arrays in the NumPy format, the files with the extension npy that
 * Python reads with numpy.load: a signature, the version, a short text header
 * with the type of the elements, the order and the shape, and then the raw
 * elements, little-endian, in row-major order. The header is padded so the
 * elements start at a multiple of 64 bytes, which lets Python map the file
 * instead of reading it. It is the format of the data that Java prepares for
 * the training in Python (ADR 0001).
 *
 * @author Miquel Sas
 */
public class NumPy {

	/**
	 * The signature that starts every file.
	 */
	private static final byte[] MAGIC = { (byte) 0x93, 'N', 'U', 'M', 'P', 'Y' };
	/**
	 * The major version of the format: version 1.0 has a header of up to 65535
	 * bytes.
	 */
	private static final byte MAJOR_VERSION = 1;
	/**
	 * The minor version of the format.
	 */
	private static final byte MINOR_VERSION = 0;
	/**
	 * The alignment of the start of the elements, in bytes.
	 */
	private static final int ALIGNMENT = 64;
	/**
	 * The size of the buffer of the elements written at once, in bytes.
	 */
	private static final int BUFFER_SIZE = 1 << 20;

	/**
	 * Puts an element of an array in a buffer.
	 */
	@FunctionalInterface
	private interface ElementWriter {
		/**
		 * @param buffer The buffer, little-endian.
		 * @param index  The index of the element in the array.
		 */
		void put(ByteBuffer buffer, int index);
	}

	/**
	 * Private constructor, only static methods.
	 */
	private NumPy() {
	}

	/**
	 * Writes an array of 64-bit integers.
	 *
	 * @param file  The file, replaced if it exists.
	 * @param data  The elements, in row-major order.
	 * @param shape The shape, the product of its dimensions the number of
	 *              elements.
	 * @throws IllegalArgumentException If the shape does not match the number of
	 *                                  elements.
	 * @throws IOException              If the file can not be written.
	 */
	public static void writeInt64(File file, long[] data, int... shape) throws IOException {
		ElementWriter writer = (buffer, index) -> buffer.putLong(data[index]);
		write(file, "<i8", Long.BYTES, data.length, shape, writer);
	}

	/**
	 * Writes an array of 64-bit floating point numbers.
	 *
	 * @param file  The file, replaced if it exists.
	 * @param data  The elements, in row-major order.
	 * @param shape The shape, the product of its dimensions the number of
	 *              elements.
	 * @throws IllegalArgumentException If the shape does not match the number of
	 *                                  elements.
	 * @throws IOException              If the file can not be written.
	 */
	public static void writeFloat64(File file, double[] data, int... shape) throws IOException {
		ElementWriter writer = (buffer, index) -> buffer.putDouble(data[index]);
		write(file, "<f8", Double.BYTES, data.length, shape, writer);
	}

	/**
	 * Writes an array of 32-bit floating point numbers.
	 *
	 * @param file  The file, replaced if it exists.
	 * @param data  The elements, in row-major order.
	 * @param shape The shape, the product of its dimensions the number of
	 *              elements.
	 * @throws IllegalArgumentException If the shape does not match the number of
	 *                                  elements.
	 * @throws IOException              If the file can not be written.
	 */
	public static void writeFloat32(File file, float[] data, int... shape) throws IOException {
		ElementWriter writer = (buffer, index) -> buffer.putFloat(data[index]);
		write(file, "<f4", Float.BYTES, data.length, shape, writer);
	}

	/**
	 * Writes the header and the elements of an array.
	 *
	 * @param file     The file.
	 * @param descr    The type of the elements in the notation of NumPy.
	 * @param itemSize The size of an element, in bytes.
	 * @param length   The number of elements.
	 * @param shape    The shape.
	 * @param writer   The writer of an element.
	 * @throws IllegalArgumentException If the shape does not match the number of
	 *                                  elements.
	 * @throws IOException              If the file can not be written.
	 */
	private static void write(File file, String descr, int itemSize, int length, int[] shape, ElementWriter writer)
			throws IOException {
		long elements = 1;
		for (int dimension : shape) {
			elements *= dimension;
		}
		if (shape.length == 0 || elements != length) {
			throw new IllegalArgumentException("The shape does not match the number of elements");
		}
		byte[] header = header(descr, shape);
		ByteBuffer buffer = ByteBuffer.allocate(BUFFER_SIZE);
		buffer.order(ByteOrder.LITTLE_ENDIAN);
		Path path = file.toPath();
		try (FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
				StandardOpenOption.TRUNCATE_EXISTING)) {
			buffer.put(header);
			for (int i = 0; i < length; i++) {
				if (buffer.remaining() < itemSize) {
					flush(channel, buffer);
				}
				writer.put(buffer, i);
			}
			flush(channel, buffer);
		}
	}

	/**
	 * Writes the content of a buffer to a channel and clears it.
	 *
	 * @param channel The channel.
	 * @param buffer  The buffer.
	 * @throws IOException If the channel can not be written.
	 */
	private static void flush(FileChannel channel, ByteBuffer buffer) throws IOException {
		buffer.flip();
		while (buffer.hasRemaining()) {
			channel.write(buffer);
		}
		buffer.clear();
	}

	/**
	 * Returns the header of a file: the signature, the version, the length of
	 * the text and the text, a Python dictionary with the type, the order and
	 * the shape, padded with spaces and ended by a new line so the elements
	 * start at a multiple of the alignment.
	 *
	 * @param descr The type of the elements in the notation of NumPy.
	 * @param shape The shape.
	 * @return The header.
	 */
	private static byte[] header(String descr, int[] shape) {
		StringBuilder text = new StringBuilder();
		text.append("{'descr': '");
		text.append(descr);
		text.append("', 'fortran_order': False, 'shape': (");
		for (int i = 0; i < shape.length; i++) {
			if (i > 0) {
				text.append(", ");
			}
			text.append(shape[i]);
		}
		// A tuple of one element needs its comma.
		if (shape.length == 1) {
			text.append(",");
		}
		text.append("), }");
		// The signature, the two bytes of the version and the two of the length.
		int prefix = MAGIC.length + 4;
		int unpadded = prefix + text.length() + 1;
		int padding = (ALIGNMENT - unpadded % ALIGNMENT) % ALIGNMENT;
		text.append(" ".repeat(padding));
		text.append("\n");
		byte[] dictionary = text.toString().getBytes(StandardCharsets.US_ASCII);
		ByteBuffer header = ByteBuffer.allocate(prefix + dictionary.length);
		header.order(ByteOrder.LITTLE_ENDIAN);
		header.put(MAGIC);
		header.put(MAJOR_VERSION);
		header.put(MINOR_VERSION);
		header.putShort((short) dictionary.length);
		header.put(dictionary);
		byte[] bytes = header.array();
		return bytes;
	}
}
