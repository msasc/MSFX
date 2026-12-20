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

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

/**
 * Image utilities, without AWT or JavaFX: the images are arrays of pixels.
 *
 * @author Miquel Sas
 */
public class Images {

	/**
	 * The signature that starts every PNG file.
	 */
	private static final byte[] PNG_SIGNATURE = { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n' };
	/**
	 * The bits of each channel of a pixel.
	 */
	private static final int PNG_BIT_DEPTH = 8;
	/**
	 * The color type of red, green, blue and alpha.
	 */
	private static final int PNG_COLOR_RGBA = 6;
	/**
	 * The filter of a row of pixels that leaves them as they are.
	 */
	private static final int PNG_FILTER_NONE = 0;

	/**
	 * Private constructor, only static methods.
	 */
	private Images() {
	}

	/**
	 * Writes an image as a PNG file: eight bits per channel with alpha, the rows
	 * not filtered and compressed together with the default level.
	 *
	 * @param file   The file, replaced if it exists.
	 * @param width  The width of the image, in pixels.
	 * @param height The height of the image, in pixels.
	 * @param argb   The pixels, row after row from the top, each one an int
	 *               with alpha, red, green and blue from the high byte to the low
	 *               one.
	 * @throws IllegalArgumentException If the size is not positive, or the
	 *                                  number of pixels does not match it.
	 * @throws IOException              If the file can not be written.
	 */
	public static void writePNG(File file, int width, int height, int[] argb) throws IOException {
		if (width <= 0 || height <= 0) {
			throw new IllegalArgumentException("The width and the height must be greater than 0");
		}
		long size = (long) width * height;
		if (argb.length != size) {
			throw new IllegalArgumentException("The number of pixels does not match the size");
		}

		ByteArrayOutputStream header = new ByteArrayOutputStream();
		DataOutputStream headerData = new DataOutputStream(header);
		headerData.writeInt(width);
		headerData.writeInt(height);
		headerData.writeByte(PNG_BIT_DEPTH);
		headerData.writeByte(PNG_COLOR_RGBA);
		// Compression, filter method and interlace: the only standard
		// compression and filter method, and no interlace.
		headerData.writeByte(0);
		headerData.writeByte(0);
		headerData.writeByte(0);

		ByteArrayOutputStream pixels = new ByteArrayOutputStream();
		try (DeflaterOutputStream deflater = new DeflaterOutputStream(pixels)) {
			byte[] row = new byte[1 + width * 4];
			row[0] = PNG_FILTER_NONE;
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					int pixel = argb[y * width + x];
					int offset = 1 + x * 4;
					row[offset] = (byte) (pixel >>> 16);
					row[offset + 1] = (byte) (pixel >>> 8);
					row[offset + 2] = (byte) pixel;
					row[offset + 3] = (byte) (pixel >>> 24);
				}
				deflater.write(row);
			}
		}

		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
			out.write(PNG_SIGNATURE);
			byte[] headerBytes = header.toByteArray();
			writePNGChunk(out, "IHDR", headerBytes);
			byte[] pixelBytes = pixels.toByteArray();
			writePNGChunk(out, "IDAT", pixelBytes);
			writePNGChunk(out, "IEND", new byte[0]);
		}
	}

	/**
	 * Writes a chunk of a PNG file: the length of the data, the type, the data
	 * and the CRC of the type and the data.
	 *
	 * @param out  The output.
	 * @param type The type of the chunk, four letters.
	 * @param data The data.
	 * @throws IOException If the chunk can not be written.
	 */
	private static void writePNGChunk(DataOutputStream out, String type, byte[] data) throws IOException {
		byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
		CRC32 crc = new CRC32();
		crc.update(typeBytes);
		crc.update(data);
		out.writeInt(data.length);
		out.write(typeBytes);
		out.write(data);
		out.writeInt((int) crc.getValue());
	}
}
