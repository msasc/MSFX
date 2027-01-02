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

/**
 * The horizontal scale of a chart: converts between positions of the time axis
 * and x coordinates, in pixels from the left edge of the pane, and between
 * slots and x through its {@link SlotIndex}: with all the slots a position is
 * its slot, without the empty slots the positions are the slots with a bar.
 * The bars are drawn only in the plot band, the width of the pane less a space
 * at the left and at the right, the same percentage of the width, always kept
 * empty. The scale is defined by the position at the left edge of the band,
 * fractional so that a pan moves smoothly, and the width of a position, the
 * slot width, in pixels, which a zoom changes.
 * <p>
 * Once the positions of the series are known, the chart opens with the last
 * bar at the right edge of the band, zooms out until the whole series fills the
 * band, and the pan stops when the first bar reaches the left edge of the band.
 * To the other side the pan goes on past the end of the series, opening empty
 * space at the right for what is drawn after the last bar, a forecast, until
 * the last bar reaches the left edge of the band: the space at the right of
 * the band is the minimum (ADR 0037). Beyond the last bar each position is the
 * next slot (see {@link SlotIndex}). The position of a scroll bar covers the
 * series only: in the space after it, it stays at the end.
 *
 * @author Miquel Sas
 */
public class TimeScale {

	/**
	 * The initial width of a slot, in pixels.
	 */
	public static final double DEFAULT_SLOT_WIDTH = 6;
	/**
	 * The smallest width of a slot, in pixels, ten slots per pixel, while the
	 * slots of the series are not known.
	 */
	public static final double MIN_SLOT_WIDTH = 0.1;
	/**
	 * The largest width of a slot, in pixels.
	 */
	public static final double MAX_SLOT_WIDTH = 60;
	/**
	 * The space kept at the left and at the right of the plot band, as a
	 * fraction of the width.
	 */
	public static final double MARGIN = 0.02;

	/**
	 * The positions of the axis and their slots.
	 */
	private SlotIndex index = SlotIndex.allSlots();
	/**
	 * The position at the left edge of the plot band, fractional.
	 */
	private double firstPosition = 0;
	/**
	 * The width of a position, a slot, in pixels.
	 */
	private double slotWidth = DEFAULT_SLOT_WIDTH;
	/**
	 * The width of the pane, in pixels.
	 */
	private double width = 0;
	/**
	 * Whether the positions of the series are known.
	 */
	private boolean seriesKnown = false;
	/**
	 * The position of the first bar of the series.
	 */
	private long seriesFirstPosition;
	/**
	 * The position of the last bar of the series.
	 */
	private long seriesLastPosition;

	/**
	 * Creates the scale, with all the slots, the default slot width and no
	 * width.
	 */
	public TimeScale() {
	}

	/**
	 * @return The positions of the axis and their slots.
	 */
	public SlotIndex getIndex() {
		return index;
	}

	/**
	 * Sets the positions of the axis and their slots, before the positions of
	 * the series are set.
	 *
	 * @param index The index.
	 */
	public void setIndex(SlotIndex index) {
		this.index = index;
	}

	/**
	 * @return The width of the pane, in pixels.
	 */
	public double getWidth() {
		return width;
	}

	/**
	 * Sets the width of the pane. Once the series is known, the slot width
	 * grows if the series no longer fills the plot band, and the scale is kept
	 * within the limits of the pan. With the last bar shown, at the right edge
	 * of the band or with empty space after it, the last bar keeps its distance
	 * to the right edge, so it is never hidden by a narrower pane; otherwise the
	 * left edge keeps its position.
	 *
	 * @param width The width of the pane, in pixels.
	 */
	public void setWidth(double width) {
		boolean lastShown = seriesKnown && this.width > 0 && firstPosition >= getLastAtRightPosition();
		double spaceAfter = lastShown ? firstPosition - getLastAtRightPosition() : 0;
		this.width = width;
		if (!seriesKnown) {
			return;
		}
		double minimum = getMinSlotWidth();
		slotWidth = Math.max(slotWidth, minimum);
		if (lastShown) {
			double lastAtRight = getLastAtRightPosition();
			firstPosition = lastAtRight + spaceAfter;
		}
		limit();
	}

	/**
	 * @return The x coordinate of the left edge of the plot band, in pixels.
	 */
	public double getPlotLeft() {
		double left = width * MARGIN;
		return left;
	}

	/**
	 * @return The x coordinate of the right edge of the plot band, in pixels.
	 */
	public double getPlotRight() {
		double right = width - width * MARGIN;
		return right;
	}

	/**
	 * @return The width of the plot band, in pixels.
	 */
	private double getPlotWidth() {
		double left = getPlotLeft();
		double right = getPlotRight();
		return right - left;
	}

	/**
	 * @return The width of a position, a slot, in pixels.
	 */
	public double getSlotWidth() {
		return slotWidth;
	}

	/**
	 * Sets the positions of the series, which limit the zoom out and the pan.
	 *
	 * @param firstPosition The position of the first bar.
	 * @param lastPosition  The position of the last bar.
	 */
	public void setSeries(long firstPosition, long lastPosition) {
		seriesKnown = true;
		seriesFirstPosition = firstPosition;
		seriesLastPosition = lastPosition;
	}

	/**
	 * Returns the smallest width of a slot: the one that fits the whole series
	 * in the plot band, never more than the largest one, or
	 * {@link #MIN_SLOT_WIDTH} while the series or the width are not known.
	 *
	 * @return The smallest width of a slot, in pixels.
	 */
	public double getMinSlotWidth() {
		if (!seriesKnown || width <= 0) {
			return MIN_SLOT_WIDTH;
		}
		double plotWidth = getPlotWidth();
		long positions = seriesLastPosition - seriesFirstPosition + 1;
		double fit = plotWidth / positions;
		double minimum = Math.min(fit, MAX_SLOT_WIDTH);
		return minimum;
	}

	/**
	 * Returns the x coordinate of a position on the time axis.
	 *
	 * @param position The position: the start of position <i>i</i> is <i>i</i>,
	 *                 its center <i>i</i> + 0.5.
	 * @return The x coordinate, in pixels from the left edge of the pane.
	 */
	public double toX(double position) {
		double left = getPlotLeft();
		double x = left + (position - firstPosition) * slotWidth;
		return x;
	}

	/**
	 * Returns the x coordinate of the center of a slot, at its position, or at
	 * the position of the next slot with a bar if the empty slots are removed.
	 *
	 * @param slot The slot.
	 * @return The x coordinate, in pixels from the left edge of the pane.
	 */
	public double slotX(long slot) {
		long position = index.positionOf(slot);
		double x = toX(position + 0.5);
		return x;
	}

	/**
	 * Returns the position on the time axis of an x coordinate.
	 *
	 * @param x The x coordinate, in pixels from the left edge of the pane.
	 * @return The position, fractional.
	 */
	public double toPosition(double x) {
		double left = getPlotLeft();
		double position = firstPosition + (x - left) / slotWidth;
		return position;
	}

	/**
	 * @return The first slot visible in the plot band, at least partly.
	 */
	public long getFirstVisibleSlot() {
		long position = (long) Math.floor(firstPosition);
		long slot = index.slotAt(position);
		return slot;
	}

	/**
	 * @return The last slot visible in the plot band, at least partly.
	 */
	public long getLastVisibleSlot() {
		double plotWidth = getPlotWidth();
		long position = (long) Math.floor(firstPosition + plotWidth / slotWidth);
		long slot = index.slotAt(position);
		return slot;
	}

	/**
	 * Places the last bar of the series at the right edge of the plot band,
	 * with the slot width grown if the series does not fill the band. Does
	 * nothing while the series is not known.
	 */
	public void showLast() {
		if (!seriesKnown) {
			return;
		}
		double minimum = getMinSlotWidth();
		slotWidth = Math.max(slotWidth, minimum);
		firstPosition = getLastAtRightPosition();
	}

	/**
	 * Moves the scale with the mouse, within the limits of the pan: a drag to
	 * the right shows earlier positions.
	 *
	 * @param dx The horizontal movement, in pixels.
	 */
	public void pan(double dx) {
		firstPosition -= dx / slotWidth;
		limit();
	}

	/**
	 * Zooms around an x coordinate, which keeps its position, within the limits
	 * of the slot width and the pan. Without empty space after the last bar, the
	 * zoom opens none: the last bar does not leave the right edge of the band.
	 *
	 * @param factor The factor of the slot width, greater than one to zoom in.
	 * @param x      The x coordinate that stays fixed, in pixels from the left
	 *               edge of the pane.
	 */
	public void zoom(double factor, double x) {
		boolean noSpaceAfter = seriesKnown && firstPosition <= getLastAtRightPosition();
		double anchor = toPosition(x);
		double minimum = getMinSlotWidth();
		double newWidth = slotWidth * factor;
		newWidth = Math.max(newWidth, minimum);
		newWidth = Math.min(newWidth, MAX_SLOT_WIDTH);
		slotWidth = newWidth;
		double left = getPlotLeft();
		firstPosition = anchor - (x - left) / slotWidth;
		if (noSpaceAfter) {
			double lastAtRight = getLastAtRightPosition();
			firstPosition = Math.min(firstPosition, lastAtRight);
		}
		limit();
	}

	/**
	 * Returns the fraction of the positions of the series visible in the plot
	 * band, the size of the thumb of a scroll bar.
	 *
	 * @return The fraction, from 0 to 1; 1 while the series or the width are not
	 *         known.
	 */
	public double getVisibleFraction() {
		if (!seriesKnown || width <= 0) {
			return 1;
		}
		double plotWidth = getPlotWidth();
		double visible = plotWidth / slotWidth;
		long total = seriesLastPosition - seriesFirstPosition + 1;
		double fraction = visible / total;
		fraction = Math.min(fraction, 1);
		return fraction;
	}

	/**
	 * Returns the position of the visible part within the series, the position
	 * of the thumb of a scroll bar: 0 with the first bar at the left edge of the
	 * band, 1 with the last bar at the right edge, and also past it, with empty
	 * space after the last bar.
	 *
	 * @return The position, from 0 to 1; 1 when the whole series is visible, 0
	 *         while the series is not known.
	 */
	public double getPosition() {
		if (!seriesKnown) {
			return 0;
		}
		double lowest = seriesFirstPosition;
		double highest = getLastAtRightPosition();
		if (highest <= lowest) {
			return 1;
		}
		double position = (firstPosition - lowest) / (highest - lowest);
		position = Math.max(position, 0);
		position = Math.min(position, 1);
		return position;
	}

	/**
	 * Moves the visible part to a position within the series, as the thumb of a
	 * scroll bar does. Does nothing while the series is not known.
	 *
	 * @param position The position, from 0, the first bar at the left edge of
	 *                 the band, to 1, the last bar at the right edge.
	 */
	public void setPosition(double position) {
		if (!seriesKnown) {
			return;
		}
		double lowest = seriesFirstPosition;
		double highest = getLastAtRightPosition();
		firstPosition = lowest + position * (highest - lowest);
		limit();
	}

	/**
	 * @return The position at the left edge of the band that places the end of
	 *         the last bar at the right edge of the band: where the chart opens
	 *         and where the position of a scroll bar ends.
	 */
	private double getLastAtRightPosition() {
		double plotWidth = getPlotWidth();
		double position = seriesLastPosition + 1 - plotWidth / slotWidth;
		return position;
	}

	/**
	 * Keeps the position at the left edge of the band within the limits of the
	 * pan, once the series is known: the first bar not to the right of the left
	 * edge, and the last bar not to the left of it, the space after it empty.
	 * When the series is narrower than the band, it can not move to the right of
	 * where its last bar is at the right edge.
	 */
	private void limit() {
		if (!seriesKnown) {
			return;
		}
		double lastAtRight = getLastAtRightPosition();
		double lowest = Math.min(seriesFirstPosition, lastAtRight);
		double highest = seriesLastPosition;
		firstPosition = Math.max(firstPosition, lowest);
		firstPosition = Math.min(firstPosition, highest);
	}
}
