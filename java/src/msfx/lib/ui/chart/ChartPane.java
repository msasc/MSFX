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
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import msfx.lib.ui.Desktop;

/**
 * A pane of a chart: the layers, canvases stacked in their order and redrawn
 * whole, and on top of them the lines of the mouse, a vertical and a
 * horizontal line that are scene nodes and move without redrawing the layers.
 * First stage, a skeleton: one layer, the bars of a series.
 * <p>
 * Dragging pans the chart and the wheel zooms it around the mouse. The events
 * only mark the pane to redraw, and a timer redraws it once per frame at most,
 * reading the bars of the visible slots and fitting the price scale to them.
 * The first redraw gives the time scale the slots of the series and places the
 * last bar at the right space.
 * <p>
 * If the bars can not be read, the pane stops redrawing and reports the
 * exception on the desktop, once.
 *
 * @author Miquel Sas
 */
class ChartPane extends Pane {

	/**
	 * The color of the background.
	 */
	private static final Color BACKGROUND = Color.rgb(24, 24, 28);
	/**
	 * The color of the lines of the mouse.
	 */
	private static final Color MOUSE_LINES = Color.rgb(150, 150, 150);
	/**
	 * The factor of the slot width for each step of the wheel.
	 */
	private static final double ZOOM_FACTOR = 1.1;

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
	 * The source of the bars.
	 */
	private final BarSource source;
	/**
	 * The time scale.
	 */
	private final TimeScale timeScale = new TimeScale();
	/**
	 * The price scale.
	 */
	private final PriceScale priceScale = new PriceScale();
	/**
	 * The layers, in the order they are drawn.
	 */
	private final List<ChartLayer> layers = new ArrayList<>();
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
	 * Creates the pane of the bars of a series.
	 *
	 * @param desktop The desktop, to report an exception.
	 * @param source  The source of the bars.
	 */
	ChartPane(Desktop desktop, BarSource source) {
		this.desktop = desktop;
		this.source = source;
		BackgroundFill fill = new BackgroundFill(BACKGROUND, null, null);
		setBackground(new Background(fill));
		setMinSize(0, 0);
		setCursor(Cursor.CROSSHAIR);

		ChartLayer barLayer = new BarLayer(source);
		layers.add(barLayer);
		for (ChartLayer layer : layers) {
			Canvas canvas = layer.getCanvas();
			canvas.widthProperty().bind(widthProperty());
			canvas.heightProperty().bind(heightProperty());
			getChildren().add(canvas);
		}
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
	 * Pans the chart with a drag of the mouse.
	 *
	 * @param event The drag event.
	 */
	private void drag(MouseEvent event) {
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
	 * Moves the lines of the mouse: the vertical one to the center of the slot
	 * under the mouse, the horizontal one to the mouse, both at the middle of a
	 * pixel so that they are sharp.
	 *
	 * @param x The x coordinate of the mouse.
	 * @param y The y coordinate of the mouse.
	 */
	private void moveMouseLines(double x, double y) {
		double slot = Math.floor(timeScale.toSlot(x));
		double center = timeScale.toX(slot + 0.5);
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
	}

	/**
	 * @param show True to show the lines of the mouse, false to hide them.
	 */
	private void showMouseLines(boolean show) {
		vertical.setVisible(show);
		horizontal.setVisible(show);
	}

	/**
	 * Redraws the layers: places the time scale at the last bar the first time,
	 * reads the visible slots in every layer, fits the price scale to their
	 * prices and draws them. If the data can not be read, stops redrawing and
	 * reports the exception.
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
				layer.read(firstSlot, lastSlot);
			}
		} catch (Exception exc) {
			redrawer.stop();
			desktop.report(getClass().getName(), exc);
			return;
		}
		fitPriceScale();
		for (ChartLayer layer : layers) {
			layer.redraw(timeScale, priceScale);
		}
	}

	/**
	 * Gives the time scale the slots of the first and last bars of the source,
	 * which limit the zoom out and the pan, and places the last bar at the right
	 * space. Without bars, the time scale stays where it is.
	 *
	 * @throws Exception If the times of the first and last bars can not be read.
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
		timeScale.setSeries(firstSlot, lastSlot);
		timeScale.showLast();
	}

	/**
	 * Fits the price scale to the lowest and highest prices of the layers. Without
	 * prices, the scale keeps its range.
	 */
	private void fitPriceScale() {
		double minimum = Double.NaN;
		double maximum = Double.NaN;
		for (ChartLayer layer : layers) {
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
