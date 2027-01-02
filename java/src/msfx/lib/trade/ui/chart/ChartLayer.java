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

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;

/**
 * A layer of a chart pane: a canvas of the size of the pane, transparent,
 * redrawn whole on every pan, zoom or resize. A redraw has two phases: first
 * every layer of the pane reads the data of the visible slots and tells its
 * lowest and highest prices, so the pane can fit its price scale; then every
 * layer draws, in the order of the layers. A hidden layer is neither read nor
 * drawn, and takes no part in fitting the price scale.
 * <p>
 * The layers live in the sub-packages of the chart, one per kind of layer
 * (the series, the indicators), so the contract is protected: the
 * implementations override it and the pane, in this package, calls it.
 *
 * @author Miquel Sas
 */
public abstract class ChartLayer {

	/**
	 * The canvas, sized by the pane and not laid out by it.
	 */
	private final Canvas canvas = new Canvas();
	/**
	 * Whether the layer is shown.
	 */
	private boolean shown = true;

	/**
	 * Creates the layer and its canvas.
	 */
	protected ChartLayer() {
		canvas.setManaged(false);
	}

	/**
	 * @return The canvas.
	 */
	Canvas getCanvas() {
		return canvas;
	}

	/**
	 * @return Whether the layer is shown.
	 */
	public boolean isShown() {
		return shown;
	}

	/**
	 * Shows or hides the layer and its canvas, set by the pane, which redraws.
	 *
	 * @param shown Whether the layer is shown.
	 */
	void setShown(boolean shown) {
		this.shown = shown;
		canvas.setVisible(shown);
	}

	/**
	 * Reads the data of the visible slots, first phase of a redraw.
	 *
	 * @param firstSlot The first visible slot.
	 * @param lastSlot  The last visible slot.
	 * @throws Exception If the data can not be read.
	 */
	protected abstract void read(long firstSlot, long lastSlot) throws Exception;

	/**
	 * @return The lowest price of the visible data read, or NaN if there is
	 *         none.
	 */
	protected abstract double getMinimum();

	/**
	 * @return The highest price of the visible data read, or NaN if there is
	 *         none.
	 */
	protected abstract double getMaximum();

	/**
	 * Draws the data read on the canvas, already cleared, second phase of a
	 * redraw.
	 *
	 * @param gc         The graphics context of the canvas.
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	protected abstract void draw(GraphicsContext gc, TimeScale timeScale, PriceScale priceScale);

	/**
	 * Clears the canvas and draws the layer, clipped to the plot band of the
	 * time scale, so the side spaces stay empty.
	 *
	 * @param timeScale  The time scale.
	 * @param priceScale The price scale of the pane.
	 */
	void redraw(TimeScale timeScale, PriceScale priceScale) {
		GraphicsContext gc = canvas.getGraphicsContext2D();
		double width = canvas.getWidth();
		double height = canvas.getHeight();
		gc.clearRect(0, 0, width, height);
		double left = timeScale.getPlotLeft();
		double right = timeScale.getPlotRight();
		gc.save();
		gc.beginPath();
		gc.rect(left, 0, right - left, height);
		gc.clip();
		draw(gc, timeScale, priceScale);
		gc.restore();
	}
}
