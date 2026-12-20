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

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

import msfx.lib.util.Images;
import test.claude.Check;

/**
 * Tests {@link Images}: a PNG written and read back with the image reader of
 * the JDK, which the library does not use.
 *
 * @author Miquel Sas
 */
public class TestImages {

	/**
	 * Runs the checks.
	 */
	public static void run() {
		Check.start("TestImages");

		section("PNG");
		// Three by two pixels: opaque red, green and blue on the first row; on
		// the second, white, black at half alpha and a gray fully transparent.
		int[] argb = { 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFFFF, 0x80000000, 0x00808080 };
		String result;
		try {
			File file = File.createTempFile("TestImages", ".png");
			try {
				Images.writePNG(file, 3, 2, argb);
				BufferedImage image = ImageIO.read(file);
				StringBuilder size = new StringBuilder();
				size.append(image.getWidth());
				size.append("x");
				size.append(image.getHeight());
				equal("Size read back", size.toString(), "3x2");
				StringBuilder pixels = new StringBuilder();
				for (int y = 0; y < 2; y++) {
					for (int x = 0; x < 3; x++) {
						if (!pixels.isEmpty()) {
							pixels.append(" ");
						}
						int pixel = image.getRGB(x, y);
						pixels.append(Integer.toHexString(pixel));
					}
				}
				result = pixels.toString();
			} finally {
				file.delete();
			}
		} catch (IOException exc) {
			result = exc.getMessage();
		}
		equal("Pixels read back, with their alpha", result, "ffff0000 ff00ff00 ff0000ff ffffffff 80000000 808080");

		File unused = new File("unused.png");
		error("No width", IllegalArgumentException.class, () -> Images.writePNG(unused, 0, 2, new int[0]));
		error("Pixels not matching the size", IllegalArgumentException.class,
				() -> Images.writePNG(unused, 3, 2, new int[5]));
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
