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
package msfx.lib.ui.chart;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javafx.animation.AnimationTimer;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import msfx.lib.md.Record;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.IndicatorLayer;
import msfx.lib.ui.chart.series.ChartType;
import msfx.lib.ui.chart.series.SeriesLayer;

/**
 * A pane of a chart: the layers, canvases stacked in their order and redrawn
 * whole, and on top of them the lines of the mouse, a vertical and a
 * horizontal line that are scene nodes and move without redrawing the layers.
 * The first layer is the bars of a series; the indicators installed from the
 * menu of the chart add their layers on top, and can be removed. Any layer can
 * be hidden: it is not read nor drawn, and the price scale fits the layers
 * shown.
 * <p>
 * Dragging pans the chart and the wheel zooms it around the mouse. The events
 * only mark the pane to redraw, and a timer redraws it once per frame at most,
 * reading the bars of the visible slots and fitting the price scale to them.
 * The first redraw gives the time scale the positions of the series and places
 * the last bar at the right space; without the empty slots
 * ({@link TimeAxisMode#BAR_SLOTS}), it first reads the times of all the bars,
 * whose slots become the positions of the axis.
 * <p>
 * If the bars can not be read, the pane stops redrawing and reports the
 * exception on the desktop, once.
 *
 * @author Miquel Sas
 */
class ChartPane extends Pane {

	/**
	 * The color of the lines of the mouse.
	 */
	private static final Color MOUSE_LINES = Color.rgb(150, 150, 150);
	/**
	 * The factor of the slot width for each step of the wheel.
	 */
	private static final double ZOOM_FACTOR = 1.1;
	/**
	 * The slot under the mouse when the mouse is not over the pane.
	 */
	private static final long NO_SLOT = Long.MIN_VALUE;

	/**
	 * The timer that redraws the pane, at most once per frame, when it is marked
	 * to redraw.
	 */
	private class Redrawer extends AnimationTimer {
		/**
		 * Creates the timer.
		 */
		Redrawer() {
		}

		/**
		 * Redraws the pane if it is marked to redraw.
		 *
		 * @param now The time of the frame, in nanoseconds.
		 */
		@Override
		public void handle(long now) {
			if (dirty) {
				dirty = false;
				redraw();
			}
		}
	}

	/**
	 * The desktop, to report an exception.
	 */
	private final Desktop desktop;
	/**
	 * The source of the bars, through the cache shared by the layers.
	 */
	private final BarSource source;
	/**
	 * The slots of the time axis, all or only those with a bar.
	 */
	private final TimeAxisMode mode;
	/**
	 * The time scale.
	 */
	private final TimeScale timeScale = new TimeScale();
	/**
	 * The price scale.
	 */
	private final PriceScale priceScale = new PriceScale();
	/**
	 * The price axis, at the right of the pane, redrawn with it.
	 */
	private final PriceAxis priceAxis = new PriceAxis(priceScale);
	/**
	 * The time axis, under the pane, redrawn with it.
	 */
	private final TimeAxis timeAxis;
	/**
	 * The information of the bar under the mouse, or of the last one shown,
	 * placed by the view in the toolbar.
	 */
	private final BarInfo barInfo;
	/**
	 * The layer of the bars of the series.
	 */
	private final SeriesLayer seriesLayer;
	/**
	 * The layers, in the order they are drawn.
	 */
	private final List<ChartLayer> layers = new ArrayList<>();
	/**
	 * The layers of the installed indicators, in the order they were installed.
	 */
	private final List<IndicatorLayer> indicators = new ArrayList<>();
	/**
	 * The vertical line of the mouse.
	 */
	private final Line vertical = new Line();
	/**
	 * The horizontal line of the mouse.
	 */
	private final Line horizontal = new Line();
	/**
	 * The timer that redraws the pane.
	 */
	private final Redrawer redrawer = new Redrawer();
	/**
	 * Whether the pane must be redrawn at the next frame.
	 */
	private boolean dirty = true;
	/**
	 * Whether the time scale has been placed at the last bar.
	 */
	private boolean placed = false;
	/**
	 * The x coordinate of the last mouse event of a drag.
	 */
	private double dragX;
	/**
	 * The slot under the mouse, or {@link #NO_SLOT} when the mouse is not over
	 * the pane.
	 */
	private long cursorSlot = NO_SLOT;
	/**
	 * The action run after each redraw, or null for none.
	 */
	private Runnable onRedraw;
	/**
	 * The number of indicators installed, to give each the next color.
	 */
	private int indicatorCount = 0;

	/**
	 * Creates the pane of the bars of a series.
	 *
	 * @param desktop The desktop, to report an exception.
	 * @param source  The source of the bars, read through a cache.
	 * @param mode    The slots of the time axis, all or only those with a bar.
	 */
	ChartPane(Desktop desktop, BarSource source, TimeAxisMode mode) {
		CachedBarSource cached = new CachedBarSource(source);
		this.desktop = desktop;
		this.source = cached;
		this.mode = mode;
		long period = source.getPeriod().toMillis();
		this.timeAxis = new TimeAxis(timeScale, period);
		int decimals = source.getPriceDecimals();
		this.barInfo = new BarInfo(period, decimals);
		setBackground(ChartStyle.background());
		setMinSize(0, 0);
		setCursor(Cursor.CROSSHAIR);

		this.seriesLayer = new SeriesLayer(cached);
		addLayer(seriesLayer);
		configureMouseLine(vertical);
		configureMouseLine(horizontal);

		InvalidationListener resized = observable -> dirty = true;
		widthProperty().addListener(resized);
		heightProperty().addListener(resized);
		EventHandler<MouseEvent> pressed = event -> dragX = event.getX();
		setOnMousePressed(pressed);
		EventHandler<MouseEvent> dragged = event -> drag(event);
		setOnMouseDragged(dragged);
		EventHandler<MouseEvent> moved = event -> moveMouseLines(event.getX(), event.getY());
		setOnMouseMoved(moved);
		EventHandler<MouseEvent> exited = event -> showMouseLines(false);
		setOnMouseExited(exited);
		EventHandler<ScrollEvent> scrolled = event -> zoom(event);
		setOnScroll(scrolled);

		// The timer runs while the pane is in a scene: a detached view moves the
		// pane to the scene of its window, and a closed one leaves it in none.
		ChangeListener<Scene> sceneChanged = (observable, oldScene, newScene) -> {
			if (newScene == null) {
				redrawer.stop();
			} else {
				dirty = true;
				redrawer.start();
			}
		};
		sceneProperty().addListener(sceneChanged);
	}

	/**
	 * Configures a line of the mouse: not laid out, transparent to the mouse and
	 * hidden until the mouse moves over the pane.
	 *
	 * @param line The line.
	 */
	private void configureMouseLine(Line line) {
		line.setStroke(MOUSE_LINES);
		line.setStrokeWidth(1);
		line.setManaged(false);
		line.setMouseTransparent(true);
		line.setVisible(false);
		getChildren().add(line);
	}

	/**
	 * Pans the chart with a drag of the mouse with the primary button; the
	 * secondary one opens the menu of the chart.
	 *
	 * @param event The drag event.
	 */
	private void drag(MouseEvent event) {
		boolean primary = event.isPrimaryButtonDown();
		if (!primary) {
			return;
		}
		double x = event.getX();
		double dx = x - dragX;
		dragX = x;
		timeScale.pan(dx);
		dirty = true;
		moveMouseLines(x, event.getY());
	}

	/**
	 * Zooms the chart around the mouse, one step per notch of the wheel.
	 *
	 * @param event The scroll event.
	 */
	private void zoom(ScrollEvent event) {
		double delta = event.getDeltaY();
		if (delta == 0) {
			return;
		}
		double factor = delta > 0 ? ZOOM_FACTOR : 1 / ZOOM_FACTOR;
		timeScale.zoom(factor, event.getX());
		dirty = true;
		moveMouseLines(event.getX(), event.getY());
	}

	/**
	 * Moves the lines of the mouse: the vertical one to the center of the
	 * position under the mouse, the horizontal one to the mouse, both at the
	 * middle of a pixel so that they are sharp.
	 *
	 * @param x The x coordinate of the mouse.
	 * @param y The y coordinate of the mouse.
	 */
	private void moveMouseLines(double x, double y) {
		double position = Math.floor(timeScale.toPosition(x));
		double center = timeScale.toX(position + 0.5);
		SlotIndex index = timeScale.getIndex();
		long slot = index.slotAt((long) position);
		double lineX = Math.floor(center) + 0.5;
		double lineY = Math.floor(y) + 0.5;
		double width = getWidth();
		double height = getHeight();
		vertical.setStartX(lineX);
		vertical.setEndX(lineX);
		vertical.setStartY(0);
		vertical.setEndY(height);
		horizontal.setStartX(0);
		horizontal.setEndX(width);
		horizontal.setStartY(lineY);
		horizontal.setEndY(lineY);
		showMouseLines(true);
		priceAxis.showCursor(lineY);
		timeAxis.showCursor(slot, lineX);
		cursorSlot = slot;
		showBarInfo();
	}

	/**
	 * Shows or hides the lines of the mouse; hiding them also hides the labels
	 * of the mouse on the axes, and the information shows the last bar.
	 *
	 * @param show True to show the lines of the mouse, false to hide them.
	 */
	private void showMouseLines(boolean show) {
		vertical.setVisible(show);
		horizontal.setVisible(show);
		if (!show) {
			priceAxis.hideCursor();
			timeAxis.hideCursor();
			cursorSlot = NO_SLOT;
			showBarInfo();
		}
	}

	/**
	 * Shows in the information the bar under the mouse, or the last one shown
	 * when the mouse is not over the pane, from the bars of the series read
	 * last; nothing while the bars are hidden.
	 */
	private void showBarInfo() {
		Bars bars = seriesLayer.getBars();
		boolean shown = seriesLayer.isShown();
		if (bars == null || !shown) {
			barInfo.clear();
			return;
		}
		if (cursorSlot == NO_SLOT) {
			barInfo.showLast(bars);
			return;
		}
		barInfo.show(cursorSlot, bars);
	}

	/**
	 * Redraws the layers: places the time scale at the last bar the first time,
	 * reads the visible slots in every layer shown, fits the price scale to
	 * their prices and draws them. If the data can not be read, stops redrawing
	 * and reports the exception.
	 */
	private void redraw() {
		double width = getWidth();
		double height = getHeight();
		if (width <= 0 || height <= 0) {
			return;
		}
		timeScale.setWidth(width);
		priceScale.setHeight(height);
		try {
			if (!placed) {
				placeAtLastBar();
				placed = true;
			}
			long firstSlot = timeScale.getFirstVisibleSlot();
			long lastSlot = timeScale.getLastVisibleSlot();
			for (ChartLayer layer : layers) {
				if (layer.isShown()) {
					layer.read(firstSlot, lastSlot);
				}
			}
		} catch (Exception exc) {
			redrawer.stop();
			desktop.report(getClass().getName(), exc);
			return;
		}
		fitPriceScale();
		for (ChartLayer layer : layers) {
			if (layer.isShown()) {
				layer.redraw(timeScale, priceScale);
			}
		}
		priceAxis.redraw();
		timeAxis.redraw();
		showBarInfo();
		if (onRedraw != null) {
			onRedraw.run();
		}
	}

	/**
	 * Adds a layer on top of the others and under the lines of the mouse, its
	 * canvas sized with the pane, and redraws the pane.
	 *
	 * @param layer The layer.
	 */
	private void addLayer(ChartLayer layer) {
		Canvas canvas = layer.getCanvas();
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		int index = layers.size();
		getChildren().add(index, canvas);
		layers.add(layer);
		dirty = true;
	}

	/**
	 * Installs an indicator of a kind over the bars of the series, drawn on its
	 * own layer on top of the others, in the next color of the palette.
	 *
	 * @param kind   The kind of indicator.
	 * @param values The values of its parameters, already checked.
	 */
	void installIndicator(IndicatorKind kind, Record values) {
		int colors = ChartStyle.INDICATOR_COLORS.length;
		Color color = ChartStyle.INDICATOR_COLORS[indicatorCount % colors];
		indicatorCount++;
		IndicatorLayer layer = new IndicatorLayer(source, kind, values, color);
		indicators.add(layer);
		addLayer(layer);
	}

	/**
	 * Removes an installed indicator, its layer and its canvas, and redraws the
	 * pane. The colors of the palette keep their turn.
	 *
	 * @param layer The layer of the indicator.
	 */
	void removeIndicator(IndicatorLayer layer) {
		// The canvas is reached as a chart layer: the package-private methods of
		// the base are not members of a subclass of another package.
		ChartLayer chartLayer = layer;
		Canvas canvas = chartLayer.getCanvas();
		canvas.widthProperty().unbind();
		canvas.heightProperty().unbind();
		getChildren().remove(canvas);
		layers.remove(layer);
		indicators.remove(layer);
		dirty = true;
	}

	/**
	 * @return The layers of the installed indicators, in the order they were
	 *         installed, not to be modified.
	 */
	List<IndicatorLayer> getIndicators() {
		List<IndicatorLayer> installed = Collections.unmodifiableList(indicators);
		return installed;
	}

	/**
	 * @return The layer of the bars of the series.
	 */
	ChartLayer getSeriesLayer() {
		return seriesLayer;
	}

	/**
	 * Shows or hides a layer and redraws the pane.
	 *
	 * @param layer The layer.
	 * @param shown Whether the layer is shown.
	 */
	void setLayerShown(ChartLayer layer, boolean shown) {
		layer.setShown(shown);
		dirty = true;
	}

	/**
	 * @return The type of chart of the series.
	 */
	ChartType getChartType() {
		ChartType type = seriesLayer.getType();
		return type;
	}

	/**
	 * Changes the type of chart of the series and redraws the pane.
	 *
	 * @param type The type of chart.
	 */
	void setChartType(ChartType type) {
		seriesLayer.setType(type);
		dirty = true;
	}

	/**
	 * @param onRedraw The action run after each redraw, to follow the scales, or
	 *                 null for none.
	 */
	void setOnRedraw(Runnable onRedraw) {
		this.onRedraw = onRedraw;
	}

	/**
	 * @return The fraction of the slots of the series visible, from 0 to 1.
	 */
	double getVisibleFraction() {
		double fraction = timeScale.getVisibleFraction();
		return fraction;
	}

	/**
	 * @return The position of the visible part within the series, from 0, the
	 *         start, to 1, the end.
	 */
	double getPosition() {
		double position = timeScale.getPosition();
		return position;
	}

	/**
	 * Moves the visible part to a position within the series and redraws the
	 * pane.
	 *
	 * @param position The position, from 0, the start, to 1, the end.
	 */
	void setPosition(double position) {
		timeScale.setPosition(position);
		dirty = true;
	}

	/**
	 * @return The type of the price scale.
	 */
	PriceScale.Type getScaleType() {
		return priceScale.getType();
	}

	/**
	 * Changes the type of the price scale and redraws the pane.
	 *
	 * @param type The type of the price scale.
	 */
	void setScaleType(PriceScale.Type type) {
		priceScale.setType(type);
		dirty = true;
	}

	/**
	 * @return The price axis, placed by the view at the right of the pane.
	 */
	PriceAxis getPriceAxis() {
		return priceAxis;
	}

	/**
	 * @return The time axis, placed by the view under the pane.
	 */
	TimeAxis getTimeAxis() {
		return timeAxis;
	}

	/**
	 * @return The information of the bar, placed by the view in the toolbar.
	 */
	BarInfo getBarInfo() {
		return barInfo;
	}

	/**
	 * Gives the time scale the index of its positions, by the mode of the axis,
	 * and the positions of the first and last bars of the source, which limit
	 * the zoom out and the pan, and places the last bar at the right space.
	 * Without bars, the time scale stays where it is.
	 *
	 * @throws Exception If the times of the bars can not be read.
	 */
	private void placeAtLastBar() throws Exception {
		long firstTime = source.getFirstTime();
		long lastTime = source.getLastTime();
		if (firstTime < 0 || lastTime < 0) {
			return;
		}
		long period = source.getPeriod().toMillis();
		long firstSlot = Slots.slotOf(firstTime, period);
		long lastSlot = Slots.slotOf(lastTime, period);
		SlotIndex index = switch (mode) {
			case ALL_SLOTS:
				yield SlotIndex.allSlots();
			case BAR_SLOTS:
				yield readBarSlots(period);
		};
		timeScale.setIndex(index);
		long firstPosition = index.positionOf(firstSlot);
		long lastPosition = index.positionOf(lastSlot);
		timeScale.setSeries(firstPosition, lastPosition);
		timeScale.showLast();
	}

	/**
	 * Reads the times of all the bars and returns the index of their slots.
	 *
	 * @param period The period of the bars, in milliseconds.
	 * @return The index of the slots with a bar.
	 * @throws Exception If the times of the bars can not be read.
	 */
	private SlotIndex readBarSlots(long period) throws Exception {
		long[] times = source.readTimes();
		// The times become their slots in place, to keep one array.
		for (int i = 0; i < times.length; i++) {
			times[i] = Slots.slotOf(times[i], period);
		}
		SlotIndex index = SlotIndex.barSlots(times);
		return index;
	}

	/**
	 * Fits the price scale to the lowest and highest prices of the layers shown.
	 * Without prices, the scale keeps its range.
	 */
	private void fitPriceScale() {
		double minimum = Double.NaN;
		double maximum = Double.NaN;
		for (ChartLayer layer : layers) {
			if (!layer.isShown()) {
				continue;
			}
			double layerMinimum = layer.getMinimum();
			double layerMaximum = layer.getMaximum();
			if (!Double.isNaN(layerMinimum) && (Double.isNaN(minimum) || layerMinimum < minimum)) {
				minimum = layerMinimum;
			}
			if (!Double.isNaN(layerMaximum) && (Double.isNaN(maximum) || layerMaximum > maximum)) {
				maximum = layerMaximum;
			}
		}
		if (Double.isNaN(minimum) || Double.isNaN(maximum)) {
			return;
		}
		priceScale.setRange(minimum, maximum);
	}
}
