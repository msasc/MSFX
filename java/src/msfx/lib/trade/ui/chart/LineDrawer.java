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
package msfx.lib.trade.ui.chart;

import java.util.ArrayList;
import java.util.List;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/**
 * Draws a line through points given from left to right, as a single path, the
 * line of the closes of a series or of an indicator. With slots narrower than
 * a pixel, the points of each pixel column are reduced to the first one, the
 * highest, the lowest and the last, so the cost depends on the width of the
 * pane and not on the number of points, and the shape is kept. A gap breaks
 * the line: the next point starts a new stretch.
 * <p>
 * A point that follows empty slots (a weekend, a night, a missing bar) is
 * joined to the previous one by a curve drawn fainter, since there are no
 * data under it: it leaves the previous point in the direction the line was
 * going and reaches the next one in the direction the line goes on, with
 * short bends, and runs straight between them, so it invents no movement
 * across the empty slots.
 * <p>
 * Usage: create it, {@link #add(double, double)} each point,
 * {@link #addAfterEmpty(double, double)} a point that follows empty slots, and
 * {@link #gap()} where the line breaks, then {@link #finish()}, which strokes
 * the path and the joins.
 *
 * @author Miquel Sas
 */
public class LineDrawer {

	/**
	 * The longest bend of a join at each end, in pixels.
	 */
	private static final double BEND = 12;
	/**
	 * The steepest direction of a join at its ends, in pixels of height per
	 * pixel of width, so a steep last segment does not throw the curve away.
	 */
	private static final double MAX_SLOPE = 2;

	/**
	 * The graphics context.
	 */
	private final GraphicsContext gc;
	/**
	 * True to reduce the points of each pixel column.
	 */
	private final boolean columns;
	/**
	 * The color of the line.
	 */
	private final Color color;
	/**
	 * The joins across empty slots, each the start, the two control points and
	 * the end of a cubic curve.
	 */
	private final List<double[]> joins = new ArrayList<>();
	/**
	 * True if the next point continues the current stretch, false if it starts
	 * a new one.
	 */
	private boolean joined = false;
	/**
	 * True while a pixel column has points not added to the path yet.
	 */
	private boolean pending = false;
	/**
	 * The pixel column being reduced.
	 */
	private double column;
	/**
	 * The y coordinate of the first point of the column.
	 */
	private double first;
	/**
	 * The smallest y coordinate of the column, the highest point.
	 */
	private double top;
	/**
	 * The largest y coordinate of the column, the lowest point.
	 */
	private double bottom;
	/**
	 * The y coordinate of the last point of the column.
	 */
	private double last;
	/**
	 * True if there is a previous point in the current stretch.
	 */
	private boolean hasPrevious = false;
	/**
	 * The x coordinate of the previous point, as given.
	 */
	private double previousX;
	/**
	 * The y coordinate of the previous point, as given.
	 */
	private double previousY;
	/**
	 * True if the direction of the line at the previous point is known.
	 */
	private boolean hasSlope = false;
	/**
	 * The direction of the line at the previous point, the slope of the
	 * segment that reached it.
	 */
	private double slope;
	/**
	 * The join waiting for the direction of the line after it: its start, the
	 * direction there and its end; or null.
	 */
	private double[] open;

	/**
	 * Creates the drawer and begins the path.
	 *
	 * @param gc      The graphics context.
	 * @param columns True to reduce the points of each pixel column, with slots
	 *                narrower than a pixel.
	 * @param color   The color of the line; the joins are drawn fainter.
	 */
	public LineDrawer(GraphicsContext gc, boolean columns, Color color) {
		this.gc = gc;
		this.columns = columns;
		this.color = color;
		gc.beginPath();
	}

	/**
	 * Adds a point that follows the previous one without empty slots between.
	 *
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 */
	public void add(double x, double y) {
		track(x, y);
		addPoint(x, y);
	}

	/**
	 * Adds a point that follows empty slots: the line breaks, and a join is
	 * drawn from the previous point. Without a previous point, it is added as
	 * any point.
	 *
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 */
	public void addAfterEmpty(double x, double y) {
		if (!hasPrevious) {
			add(x, y);
			return;
		}
		// A previous join that ends at a point followed by empty slots ends
		// level.
		closeJoin(0);
		flush();
		joined = false;
		double startSlope = hasSlope ? slope : 0;
		open = new double[] { previousX, previousY, startSlope, x, y };
		previousX = x;
		previousY = y;
		hasSlope = false;
		addPoint(x, y);
	}

	/**
	 * Breaks the line: the next point starts a new stretch, with no join.
	 */
	public void gap() {
		flush();
		joined = false;
		closeJoin(0);
		hasPrevious = false;
		hasSlope = false;
	}

	/**
	 * Adds the pending column, strokes the path in the color of the line, and
	 * the joins fainter.
	 */
	public void finish() {
		flush();
		closeJoin(0);
		gc.setStroke(color);
		gc.stroke();
		if (joins.isEmpty()) {
			return;
		}
		Color faint = color.deriveColor(0, 1, 1, ChartStyle.FAINT_OPACITY);
		gc.beginPath();
		for (double[] join : joins) {
			gc.moveTo(join[0], join[1]);
			gc.bezierCurveTo(join[2], join[3], join[4], join[5], join[6], join[7]);
		}
		gc.setStroke(faint);
		gc.stroke();
	}

	/**
	 * Keeps the point as the previous one, with the direction of the segment
	 * that reaches it, and closes the open join with that direction.
	 *
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 */
	private void track(double x, double y) {
		if (hasPrevious && x > previousX) {
			double raw = (y - previousY) / (x - previousX);
			slope = Math.max(-MAX_SLOPE, Math.min(MAX_SLOPE, raw));
			hasSlope = true;
			closeJoin(slope);
		}
		previousX = x;
		previousY = y;
		hasPrevious = true;
	}

	/**
	 * Closes the open join, if any, with the direction of the line after it:
	 * a cubic curve whose control points lie on the directions at both ends,
	 * at a bend of at most {@link #BEND} pixels and a third of its width.
	 *
	 * @param endSlope The direction of the line after the join.
	 */
	private void closeJoin(double endSlope) {
		if (open == null) {
			return;
		}
		double x0 = open[0];
		double y0 = open[1];
		double startSlope = open[2];
		double x1 = open[3];
		double y1 = open[4];
		double bend = Math.min(BEND, (x1 - x0) / 3);
		double c1x = x0 + bend;
		double c1y = y0 + startSlope * bend;
		double c2x = x1 - bend;
		double c2y = y1 - endSlope * bend;
		joins.add(new double[] { x0, y0, c1x, c1y, c2x, c2y, x1, y1 });
		open = null;
	}

	/**
	 * Adds a point to the path, or to the pixel column being reduced.
	 *
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 */
	private void addPoint(double x, double y) {
		if (!columns) {
			addToPath(x, y);
			return;
		}
		double pointColumn = Math.floor(x);
		if (pending && pointColumn == column) {
			top = Math.min(top, y);
			bottom = Math.max(bottom, y);
			last = y;
			return;
		}
		flush();
		pending = true;
		column = pointColumn;
		first = y;
		top = y;
		bottom = y;
		last = y;
	}

	/**
	 * Adds a point to the path, joined to the previous one or starting a new
	 * stretch.
	 *
	 * @param x The x coordinate.
	 * @param y The y coordinate.
	 */
	private void addToPath(double x, double y) {
		if (joined) {
			gc.lineTo(x, y);
		} else {
			gc.moveTo(x, y);
			joined = true;
		}
	}

	/**
	 * Adds the pending column to the path, at the middle of its pixel: from the
	 * first point to the highest and the lowest, and to the last.
	 */
	private void flush() {
		if (!pending) {
			return;
		}
		double x = column + 0.5;
		addToPath(x, first);
		gc.lineTo(x, top);
		gc.lineTo(x, bottom);
		gc.lineTo(x, last);
		pending = false;
	}
}
