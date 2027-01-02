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
package msfx.lib.trade.ui.chart.drawings;

import java.util.List;

import msfx.lib.trade.ui.chart.PriceScale;
import msfx.lib.trade.ui.chart.TimeScale;

/**
 * Finds the drawing under the mouse, and the part of it, with the scales of
 * the pane, without JavaFX: the mouse touches a drawing within
 * {@link #TOLERANCE} pixels of its line, by the shape of its kind, and a point
 * of a drawing of two points, its handle, within {@link #HANDLE_TOLERANCE}.
 * The labels of the rules are not touched, only their segments. Of several
 * drawings under the mouse, the one drawn last wins, and the handles of the
 * selected drawing come before anything else.
 *
 * @author Miquel Sas
 */
public final class DrawingHit {
	private DrawingHit() { }

	/**
	 * The distance from a line within which the mouse touches it, in pixels.
	 */
	public static final double TOLERANCE = 4;
	/**
	 * The distance from a point within which the mouse touches its handle, in
	 * pixels.
	 */
	public static final double HANDLE_TOLERANCE = 6;

	/**
	 * The part of a drawing under the mouse.
	 */
	public enum Part {
		/**
		 * The drawing is not under the mouse.
		 */
		NONE,
		/**
		 * The line of the drawing: a drag moves it whole.
		 */
		BODY,
		/**
		 * The handle of the first point: a drag moves that point.
		 */
		FROM,
		/**
		 * The handle of the second point: a drag moves that point.
		 */
		TO
	}

	/**
	 * A drawing under the mouse and the part of it.
	 *
	 * @param drawing The drawing.
	 * @param part    The part, not {@link Part#NONE}.
	 */
	public record Found(Drawing drawing, Part part) {
	}

	/**
	 * Finds the drawing under the mouse: first the handles of the selected
	 * drawing, then the drawings shown, from the last drawn to the first.
	 *
	 * @param drawings   The drawings, in the order they were drawn.
	 * @param selected   The selected drawing, or null.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale.
	 * @param x          The x coordinate of the mouse.
	 * @param y          The y coordinate of the mouse.
	 * @return The drawing and the part under the mouse, or null if there is none.
	 */
	public static Found find(List<Drawing> drawings, Drawing selected, TimeScale timeScale, PriceScale priceScale,
			double x, double y) {
		if (selected != null && selected.isShown()) {
			Part part = hit(selected, timeScale, priceScale, x, y);
			if (part == Part.FROM || part == Part.TO) {
				Found found = new Found(selected, part);
				return found;
			}
		}
		for (int i = drawings.size() - 1; i >= 0; i--) {
			Drawing drawing = drawings.get(i);
			if (!drawing.isShown()) {
				continue;
			}
			Part part = hit(drawing, timeScale, priceScale, x, y);
			if (part != Part.NONE) {
				Found found = new Found(drawing, part);
				return found;
			}
		}
		return null;
	}

	/**
	 * Tells the part of a drawing under the mouse: a handle of a drawing of two
	 * points, its line by the shape of its kind, or none. The single point of a
	 * drawing of one point is its line: a drag moves it whole.
	 *
	 * @param drawing    The drawing.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale.
	 * @param x          The x coordinate of the mouse.
	 * @param y          The y coordinate of the mouse.
	 * @return The part.
	 */
	public static Part hit(Drawing drawing, TimeScale timeScale, PriceScale priceScale, double x, double y) {
		double x1 = timeScale.slotX(drawing.getFromSlot());
		double y1 = priceScale.toY(drawing.getFromPrice());
		double x2 = timeScale.slotX(drawing.getToSlot());
		double y2 = priceScale.toY(drawing.getToPrice());
		DrawingKind kind = drawing.getKind();
		if (kind.isDragged()) {
			if (Math.hypot(x - x1, y - y1) <= HANDLE_TOLERANCE) {
				return Part.FROM;
			}
			if (Math.hypot(x - x2, y - y2) <= HANDLE_TOLERANCE) {
				return Part.TO;
			}
		}
		boolean touched = switch (kind) {
			case VERTICAL_LINE:
				yield Math.abs(x - x1) <= TOLERANCE;
			case VERTICAL_SEGMENT, VERTICAL_RULE:
				yield Math.abs(x - x1) <= TOLERANCE && within(y, y1, y2);
			case HORIZONTAL_LINE:
				yield Math.abs(y - y1) <= TOLERANCE;
			case HORIZONTAL_LINE_FROM_BAR:
				yield Math.abs(y - y1) <= TOLERANCE && x >= x1 - TOLERANCE;
			case HORIZONTAL_SEGMENT, HORIZONTAL_RULE:
				yield Math.abs(y - y1) <= TOLERANCE && within(x, x1, x2);
			case TREND_LINE:
				yield distanceToSegment(x, y, x1, y1, x2, y2) <= TOLERANCE;
			case RECTANGLE:
				yield onBorder(x, y, x1, y1, x2, y2);
		};
		Part part = touched ? Part.BODY : Part.NONE;
		return part;
	}

	/**
	 * Tells whether a point is on the border of a rectangle, within the
	 * tolerance: its inside is left to the pan, so a large rectangle does not
	 * take every drag.
	 *
	 * @param x  The x coordinate of the point.
	 * @param y  The y coordinate of the point.
	 * @param x1 The x coordinate of one corner.
	 * @param y1 The y coordinate of that corner.
	 * @param x2 The x coordinate of the opposite corner.
	 * @param y2 The y coordinate of the opposite corner.
	 * @return True if the point is on a side.
	 */
	private static boolean onBorder(double x, double y, double x1, double y1, double x2, double y2) {
		boolean onVertical = (Math.abs(x - x1) <= TOLERANCE || Math.abs(x - x2) <= TOLERANCE) && within(y, y1, y2);
		boolean onHorizontal = (Math.abs(y - y1) <= TOLERANCE || Math.abs(y - y2) <= TOLERANCE) && within(x, x1, x2);
		boolean border = onVertical || onHorizontal;
		return border;
	}

	/**
	 * @param value A coordinate.
	 * @param end1  One end of a range.
	 * @param end2  The other end.
	 * @return True if the coordinate is within the range, widened by the
	 *         tolerance.
	 */
	private static boolean within(double value, double end1, double end2) {
		double low = Math.min(end1, end2) - TOLERANCE;
		double high = Math.max(end1, end2) + TOLERANCE;
		boolean inside = value >= low && value <= high;
		return inside;
	}

	/**
	 * @param x  The x coordinate of a point.
	 * @param y  The y coordinate of the point.
	 * @param x1 The x coordinate of one end of a segment.
	 * @param y1 The y coordinate of that end.
	 * @param x2 The x coordinate of the other end.
	 * @param y2 The y coordinate of the other end.
	 * @return The distance from the point to the segment, in pixels.
	 */
	private static double distanceToSegment(double x, double y, double x1, double y1, double x2, double y2) {
		double dx = x2 - x1;
		double dy = y2 - y1;
		double length = dx * dx + dy * dy;
		if (length == 0) {
			double distance = Math.hypot(x - x1, y - y1);
			return distance;
		}
		double along = ((x - x1) * dx + (y - y1) * dy) / length;
		double clamped = Math.clamp(along, 0, 1);
		double nearX = x1 + clamped * dx;
		double nearY = y1 + clamped * dy;
		double distance = Math.hypot(x - nearX, y - nearY);
		return distance;
	}
}
