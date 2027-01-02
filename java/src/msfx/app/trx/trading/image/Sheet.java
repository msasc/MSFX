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
package msfx.app.trx.trading.image;

import java.util.BitSet;

/**
 * A sheet of an image: a grid of pixels where an object is drawn, each one with
 * or without a stroke, no colors. The first row is the highest. Every line is one
 * pixel wide, whatever the size.
 *
 * @author Miquel Sas
 */
public class Sheet {

	/**
	 * The number of columns.
	 */
	private final int width;
	/**
	 * The number of rows.
	 */
	private final int height;
	/**
	 * The pixels, a bit for each one, row after row from the top.
	 */
	private final BitSet pixels;

	/**
	 * Creates an empty sheet.
	 *
	 * @param width  The number of columns.
	 * @param height The number of rows.
	 */
	Sheet(int width, int height) {
		this.width = width;
		this.height = height;
		pixels = new BitSet(width * height);
	}

	/**
	 * @return The number of columns.
	 */
	public int getWidth() {
		return width;
	}

	/**
	 * @return The number of rows.
	 */
	public int getHeight() {
		return height;
	}

	/**
	 * @param column The column.
	 * @param row    The row.
	 * @return Whether the pixel has a stroke.
	 */
	public boolean isDrawn(int column, int row) {
		return pixels.get(row * width + column);
	}

	/**
	 * Paints the strokes over the pixels of an image of the same size, leaving the
	 * others as they are.
	 *
	 * @param argb  The colors of the image, row after row from the top.
	 * @param color The color of the strokes.
	 */
	public void paint(int[] argb, int color) {
		int pixel = pixels.nextSetBit(0);
		while (pixel >= 0) {
			argb[pixel] = color;
			pixel = pixels.nextSetBit(pixel + 1);
		}
	}

	/**
	 * Draws a line one pixel wide between two points, both included.
	 *
	 * @param fromColumn The column of the first point.
	 * @param fromRow    The row of the first point.
	 * @param toColumn   The column of the second point.
	 * @param toRow      The row of the second point.
	 */
	void drawLine(int fromColumn, int fromRow, int toColumn, int toRow) {
		int columns = toColumn - fromColumn;
		int rows = toRow - fromRow;
		// A pixel for each step along the longest side, so it is never thicker.
		int steps = Math.max(Math.abs(columns), Math.abs(rows));
		drawPixel(fromColumn, fromRow);
		for (int step = 1; step <= steps; step++) {
			int column = fromColumn + (int) Math.rint((double) columns * step / steps);
			int row = fromRow + (int) Math.rint((double) rows * step / steps);
			drawPixel(column, row);
		}
	}

	/**
	 * Draws a circle, its line one pixel wide and its inside empty.
	 *
	 * @param column The column of the center.
	 * @param row    The row of the center.
	 * @param radius The radius, in pixels.
	 */
	void drawCircle(int column, int row, int radius) {
		// An eighth of the circle, repeated by its symmetries.
		int diagonal = (int) Math.ceil(radius * Math.sqrt(0.5));
		for (int side = 0; side <= diagonal; side++) {
			int other = (int) Math.rint(Math.sqrt(radius * radius - side * side));
			for (int sign = -1; sign <= 1; sign += 2) {
				drawPixel(column + side, row + sign * other);
				drawPixel(column - side, row + sign * other);
				drawPixel(column + sign * other, row + side);
				drawPixel(column + sign * other, row - side);
			}
		}
	}

	/**
	 * Draws a pixel. Out of the sheet, it is left out.
	 *
	 * @param column The column.
	 * @param row    The row.
	 */
	private void drawPixel(int column, int row) {
		boolean inside = column >= 0 && column < width && row >= 0 && row < height;
		if (inside) {
			pixels.set(row * width + column);
		}
	}

	/**
	 * Draws a horizontal line from side to side, continuous or dotted. A row out of
	 * the sheet is left out.
	 *
	 * @param row  The row.
	 * @param step The columns from a dot to the next one, 1 for a continuous line.
	 */
	void drawRow(int row, int step) {
		if (row < 0 || row >= height) {
			return;
		}
		for (int column = 0; column < width; column += step) {
			pixels.set(row * width + column);
		}
	}
}
