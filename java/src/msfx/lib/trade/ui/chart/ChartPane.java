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
import java.util.Collections;
import java.util.List;

import javafx.animation.AnimationTimer;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.md.Record;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.forecast.ForecastModel;
import msfx.lib.trade.forecast.Forecaster;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.market.BarSource;
import msfx.lib.trade.market.Bars;
import msfx.lib.trade.market.CachedBarSource;
import msfx.lib.trade.market.Slots;
import msfx.lib.trade.ui.chart.drawings.Drawing;
import msfx.lib.trade.ui.chart.drawings.DrawingDialog;
import msfx.lib.trade.ui.chart.drawings.DrawingHit;
import msfx.lib.trade.ui.chart.drawings.DrawingKind;
import msfx.lib.trade.ui.chart.drawings.DrawingLayer;
import msfx.lib.trade.ui.chart.forecast.ForecastLayer;
import msfx.lib.trade.ui.chart.indicators.IndicatorLayer;
import msfx.lib.trade.ui.chart.series.ChartType;
import msfx.lib.trade.ui.chart.series.SeriesLayer;
import msfx.lib.ui.Desktop;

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
 * The first redraw reads the times of all the bars, gives the time scale the
 * positions of the series and places the last bar at the right space; without
 * the empty slots ({@link TimeAxisMode#BAR_SLOTS}), the slots of the bars
 * become the positions of the axis. With every slot, they still count the
 * bars of the ruler.
 * <p>
 * The ruler, chosen in the tools of the menu of the chart, changes what a drag
 * does: instead of panning, it measures from the point where the drag starts
 * to the mouse (see {@link Ruler}); the lines of the mouse take the color of
 * the ruler and a hint shows in the toolbar. The measure stays until the next
 * drag, and Esc clears it and returns to panning. The wheel still zooms.
 * <p>
 * The forecast, also a tool of the menu, installs the layer of a model (one at
 * a time, a new one replaces it) and activates its tool: a click, a press and
 * release without moving, chooses the bar t of the forecast, while a drag
 * still pans; the lines of the mouse and the hint take the color of the
 * forecast, and the hint tells when a bar can not be forecast. Esc ends the
 * tool and the forecast stays.
 * <p>
 * The drawings, chosen in their menu of the chart, are kept on a layer on top
 * of all the others (see {@link DrawingLayer}). Each activates its tool: a
 * drawing of one point is placed with a click, while a drag still pans; one
 * of two points with a drag from the first point to the second, drawn fainter
 * while it moves, only the layer of the drawings redrawn. The tool ends once
 * the drawing is placed, and Esc ends it before.
 * <p>
 * With no tool active, the drawings can be taken (see {@link DrawingHit}): the
 * mouse over one shows a hand, a press selects it, drawn brighter with a
 * square handle at each point, and a drag moves it whole, on bars, or moves the
 * point of a handle along what its kind leaves free. A double-click opens its
 * properties, the exact prices and whether it is shown (see
 * {@link DrawingDialog}). Del removes the selected drawing, with the mouse
 * over the pane; Esc, a press elsewhere or a tool clears the selection. A
 * press elsewhere still pans.
 * <p>
 * If the bars can not be read, the pane stops redrawing and reports the
 * exception on the desktop, once.
 *
 * @author Miquel Sas
 */
class ChartPane extends Pane {

	/**
	 * What the mouse does on the pane.
	 */
	private enum Tool {
		/**
		 * A drag pans: no tool active.
		 */
		PAN,
		/**
		 * A drag measures.
		 */
		RULER,
		/**
		 * A click chooses the bar of the forecast, a drag pans.
		 */
		FORECAST,
		/**
		 * A click places a drawing of one point, and a drag pans; a drag places a
		 * drawing of two points.
		 */
		DRAW
	}

	/**
	 * The color of the lines of the mouse.
	 */
	private static final Color MOUSE_LINES = Color.rgb(150, 150, 150);
	/**
	 * The largest movement of the mouse between a press and a release that is
	 * still a click, in pixels.
	 */
	private static final double CLICK_TOLERANCE = 3;
	/**
	 * The factor of the slot width for each step of the wheel.
	 */
	private static final double ZOOM_FACTOR = 1.1;
	/**
	 * The slot under the mouse when the mouse is not over the pane.
	 */
	private static final long NO_SLOT = Long.MIN_VALUE;
	/**
	 * The side of the square handles of the selected drawing, in pixels.
	 */
	private static final double HANDLE_SIZE = 7;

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
				drawingsDirty = false;
				redraw();
				return;
			}
			if (drawingsDirty) {
				drawingsDirty = false;
				redrawDrawings();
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
	 * The measure of the ruler, over the layers.
	 */
	private final Ruler ruler;
	/**
	 * The hint of the tool, placed by the view in the toolbar and shown while a
	 * tool is active.
	 */
	private final Label toolHint = new Label();
	/**
	 * The layer of the forecast, or null.
	 */
	private ForecastLayer forecastLayer;
	/**
	 * The layer of the drawings, always on top of the other layers.
	 */
	private final DrawingLayer drawingLayer;
	/**
	 * The kind of the drawing being placed while its tool is active, or null.
	 */
	private DrawingKind drawingKind;
	/**
	 * The slot of the last press, the first point of a drawing.
	 */
	private long pressSlot;
	/**
	 * The price of the last press, the first point of a drawing.
	 */
	private double pressPrice;
	/**
	 * Whether only the layer of the drawings must be redrawn at the next frame,
	 * while a drawing is dragged into place or moved.
	 */
	private boolean drawingsDirty = false;
	/**
	 * The selected drawing, or null.
	 */
	private Drawing selected;
	/**
	 * The selected drawing as it was when the drag that moves it started, or
	 * null when no drawing is being moved.
	 */
	private Drawing grabbed;
	/**
	 * The part of the drawing grabbed: its line, moved whole, or a point.
	 */
	private DrawingHit.Part grabbedPart = DrawingHit.Part.NONE;
	/**
	 * The handle of the first point of the selected drawing.
	 */
	private final Rectangle fromHandle = new Rectangle(HANDLE_SIZE, HANDLE_SIZE);
	/**
	 * The handle of the second point of the selected drawing, shown for the
	 * drawings of two points.
	 */
	private final Rectangle toHandle = new Rectangle(HANDLE_SIZE, HANDLE_SIZE);
	/**
	 * The filter of Del and Esc on the scene of the pane while a drawing is
	 * selected.
	 */
	private final EventHandler<KeyEvent> selectionFilter = event -> selectionKeyPressed(event);
	/**
	 * The scene that holds the filter of the selection while a drawing is
	 * selected, or null.
	 */
	private Scene selectionScene;
	/**
	 * Whether the mouse is over the pane, so Del removes the selected drawing of
	 * this chart and not of another one of the same window.
	 */
	private boolean mouseOver = false;
	/**
	 * The timer that redraws the pane.
	 */
	private final Redrawer redrawer = new Redrawer();
	/**
	 * The index of the slots with a bar, to count the bars of the ruler, or null
	 * until the first redraw or if the series has no bars.
	 */
	private SlotIndex barIndex;
	/**
	 * The filter of Esc on the scene of the pane while a tool is active.
	 */
	private final EventHandler<KeyEvent> escapeFilter = event -> escapePressed(event);
	/**
	 * The tool active, what the mouse does.
	 */
	private Tool tool = Tool.PAN;
	/**
	 * The scene that holds the filter of Esc while a tool is active, or null.
	 */
	private Scene toolScene;
	/**
	 * The x coordinate of the last press, to tell a click from a drag.
	 */
	private double pressX;
	/**
	 * The y coordinate of the last press, to tell a click from a drag.
	 */
	private double pressY;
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
		this.drawingLayer = new DrawingLayer(period, decimals);
		addLayer(drawingLayer);
		configureMouseLine(vertical);
		configureMouseLine(horizontal);
		this.ruler = new Ruler(period, decimals);
		List<Node> rulerNodes = ruler.getNodes();
		getChildren().addAll(rulerNodes);
		configureHandle(fromHandle);
		configureHandle(toHandle);
		configureToolHint();
		// The measure of the ruler may reach beyond the pane after a zoom.
		Rectangle clip = new Rectangle();
		clip.widthProperty().bind(widthProperty());
		clip.heightProperty().bind(heightProperty());
		setClip(clip);

		InvalidationListener resized = observable -> dirty = true;
		widthProperty().addListener(resized);
		heightProperty().addListener(resized);
		EventHandler<MouseEvent> pressed = event -> press(event);
		setOnMousePressed(pressed);
		EventHandler<MouseEvent> dragged = event -> drag(event);
		setOnMouseDragged(dragged);
		EventHandler<MouseEvent> released = event -> release(event);
		setOnMouseReleased(released);
		EventHandler<MouseEvent> clicked = event -> mouseClicked(event);
		setOnMouseClicked(clicked);
		EventHandler<MouseEvent> moved = event -> mouseMoved(event);
		setOnMouseMoved(moved);
		EventHandler<MouseEvent> exited = event -> {
			mouseOver = false;
			showMouseLines(false);
		};
		setOnMouseExited(exited);
		EventHandler<ScrollEvent> scrolled = event -> zoom(event);
		setOnScroll(scrolled);

		// The timer runs while the pane is in a scene: a detached view moves the
		// pane to the scene of its window, and a closed one leaves it in none.
		// The tool ends, since its filter of Esc is in the scene it leaves.
		ChangeListener<Scene> sceneChanged = (observable, oldScene, newScene) -> {
			endTool();
			select(null);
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
	 * Configures a handle of the selected drawing: a small square in the
	 * background of the labels of the mouse, bordered in the color of the
	 * selected drawing, not laid out, transparent to the mouse, the pane finding
	 * it by its point, and hidden until a drawing is selected.
	 *
	 * @param handle The handle.
	 */
	private void configureHandle(Rectangle handle) {
		handle.setFill(ChartStyle.CURSOR_BACKGROUND);
		handle.setStroke(ChartStyle.DRAWING_SELECTED);
		handle.setStrokeWidth(1);
		handle.setManaged(false);
		handle.setMouseTransparent(true);
		handle.setVisible(false);
		getChildren().add(handle);
	}

	/**
	 * Configures the hint of the tools: the font of the labels, hidden and
	 * taking no room until a tool is active.
	 */
	private void configureToolHint() {
		toolHint.setFont(ChartStyle.FONT);
		toolHint.setVisible(false);
		toolHint.setManaged(false);
	}

	/**
	 * Activates the ruler: a drag measures instead of panning, the lines of the
	 * mouse take its color and its hint shows.
	 */
	void activateRuler() {
		startTool(Tool.RULER, ChartStyle.RULER_CURSOR);
	}

	/**
	 * Activates the tool of the forecast, if there is a forecast: a click
	 * chooses its bar, the lines of the mouse take its color and its hint shows.
	 */
	private void activateForecast() {
		if (forecastLayer == null) {
			return;
		}
		startTool(Tool.FORECAST, ChartStyle.FORECAST);
	}

	/**
	 * Activates the tool of a drawing, ending the tool active: a click places a
	 * drawing of one point, a drag one of two points; the lines of the mouse and
	 * the hint take the color of the drawings. The tool ends once the drawing is
	 * placed, or with Esc.
	 *
	 * @param kind The kind of drawing.
	 */
	void activateDrawing(DrawingKind kind) {
		endTool();
		drawingKind = kind;
		startTool(Tool.DRAW, ChartStyle.DRAWING);
	}

	/**
	 * Starts a tool, ending the one active. Esc is caught by a filter on the
	 * scene of the pane, not by the pane: in the docks the focus stays on the
	 * tab pane, so the pane would not get the key.
	 *
	 * @param started The tool.
	 * @param color   The color of the lines of the mouse and of the hint.
	 */
	private void startTool(Tool started, Color color) {
		if (tool == started) {
			return;
		}
		endTool();
		select(null);
		tool = started;
		toolScene = getScene();
		toolScene.addEventFilter(KeyEvent.KEY_PRESSED, escapeFilter);
		vertical.setStroke(color);
		horizontal.setStroke(color);
		toolHint.setTextFill(color);
		showToolHint();
		toolHint.setVisible(true);
		toolHint.setManaged(true);
	}

	/**
	 * Ends the tool active, if any: removes its filter of Esc, the measure of the
	 * ruler and a drawing not yet placed, and a drag pans again. A forecast
	 * stays.
	 */
	private void endTool() {
		if (tool == Tool.PAN) {
			return;
		}
		if (tool == Tool.RULER) {
			ruler.clear();
		}
		if (tool == Tool.DRAW) {
			drawingLayer.setPreview(null);
			drawingKind = null;
			drawingsDirty = true;
		}
		tool = Tool.PAN;
		toolScene.removeEventFilter(KeyEvent.KEY_PRESSED, escapeFilter);
		toolScene = null;
		vertical.setStroke(MOUSE_LINES);
		horizontal.setStroke(MOUSE_LINES);
		toolHint.setVisible(false);
		toolHint.setManaged(false);
	}

	/**
	 * Shows the hint of the tool active: how to use it or, with the forecast,
	 * why the bar chosen can not be forecast.
	 */
	private void showToolHint() {
		Session session = Session.getMaster();
		String text = switch (tool) {
			case PAN:
				yield null;
			case RULER:
				yield session.getString(TradeTexts.Chart.RULER_HINT);
			case FORECAST:
				Text problem = forecastLayer.getProblem();
				Text hint = problem != null ? problem : TradeTexts.Chart.FORECAST_HINT;
				yield session.getString(hint);
			case DRAW:
				yield drawingHint();
		};
		if (text == null) {
			return;
		}
		toolHint.setText(text);
	}

	/**
	 * @return The hint of the tool of the drawing being placed: its name and how
	 *         to place it, with a click or with a drag.
	 */
	private String drawingHint() {
		Session session = Session.getMaster();
		String name = session.getString(drawingKind.getName());
		Text howText = drawingKind.isDragged() ? TradeTexts.Chart.DRAWING_DRAG_HINT
					: TradeTexts.Chart.DRAWING_CLICK_HINT;
		String how = session.getString(howText);
		StringBuilder hint = new StringBuilder();
		hint.append(name);
		hint.append(": ");
		hint.append(how);
		return hint.toString();
	}

	/**
	 * @return The hint of the tools, placed by the view in the toolbar.
	 */
	Label getToolHint() {
		return toolHint;
	}

	/**
	 * Ends the tool active with Esc, a key pressed anywhere in the scene of the
	 * pane while a tool is active, and consumes the key.
	 *
	 * @param event The key event.
	 */
	private void escapePressed(KeyEvent event) {
		boolean escape = event.getCode() == KeyCode.ESCAPE;
		if (escape) {
			endTool();
			event.consume();
		}
	}

	/**
	 * Starts a drag with the primary button: keeps the point to pan and to tell
	 * a click; with the ruler active, starts a measure at the mouse; with the
	 * tool of a drawing, keeps the bar and the price of the first point and, for
	 * a drawing of two points, starts its preview.
	 *
	 * @param event The mouse event.
	 */
	private void press(MouseEvent event) {
		mouseOver = true;
		dragX = event.getX();
		pressX = event.getX();
		pressY = event.getY();
		boolean primary = event.getButton() == MouseButton.PRIMARY;
		if (!primary) {
			return;
		}
		double x = event.getX();
		double y = event.getY();
		if (tool == Tool.PAN) {
			pressDrawings(x, y);
			return;
		}
		if (tool == Tool.DRAW) {
			pressSlot = slotAt(x);
			pressPrice = priceScale.toPrice(y);
			if (drawingKind.isDragged()) {
				previewDrawing(pressSlot, pressPrice);
			}
			return;
		}
		if (tool != Tool.RULER) {
			return;
		}
		long slot = slotAt(x);
		double price = priceScale.toPrice(y);
		List<IndicatorLayer> shown = getShownIndicators();
		ruler.start(slot, price, barIndex, shown);
		placeRuler();
	}

	/**
	 * Shows the drawing being placed, from the point pressed to another point.
	 *
	 * @param slot  The slot of the second point.
	 * @param price The price of the second point.
	 */
	private void previewDrawing(long slot, double price) {
		Drawing preview = Drawing.of(drawingKind, pressSlot, pressPrice, slot, price);
		drawingLayer.setPreview(preview);
		drawingsDirty = true;
	}

	/**
	 * Pans the chart with a drag of the mouse with the primary button or, with
	 * the ruler active, moves the second point of the measure, kept within the
	 * pane; with the tool of a drawing of two points, moves its second point,
	 * also within the pane. The secondary button opens the menu of the chart.
	 *
	 * @param event The drag event.
	 */
	private void drag(MouseEvent event) {
		boolean primary = event.isPrimaryButtonDown();
		if (!primary) {
			return;
		}
		if (grabbed != null) {
			moveGrabbed(event.getX(), event.getY());
			moveMouseLines(event.getX(), event.getY());
			return;
		}
		if (tool == Tool.DRAW && drawingKind.isDragged()) {
			double x = Math.clamp(event.getX(), 0, getWidth() - 1);
			double y = Math.clamp(event.getY(), 0, getHeight() - 1);
			long slot = slotAt(x);
			double price = priceScale.toPrice(y);
			previewDrawing(slot, price);
			moveMouseLines(x, y);
			return;
		}
		if (tool == Tool.RULER) {
			double x = Math.clamp(event.getX(), 0, getWidth() - 1);
			double y = Math.clamp(event.getY(), 0, getHeight() - 1);
			long slot = slotAt(x);
			double price = priceScale.toPrice(y);
			List<IndicatorLayer> shown = getShownIndicators();
			ruler.extend(slot, price, barIndex, shown);
			placeRuler();
			moveMouseLines(x, y);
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
	 * Ends a press with the primary button: with the tool of the forecast
	 * active, a click, the mouse not moved, chooses the bar of the forecast at
	 * the mouse; with the tool of a drawing, a click places a drawing of one
	 * point and a drag one of two points (see {@link #releaseDrawing}).
	 *
	 * @param event The mouse event.
	 */
	private void release(MouseEvent event) {
		boolean primary = event.getButton() == MouseButton.PRIMARY;
		if (!primary) {
			return;
		}
		grabbed = null;
		grabbedPart = DrawingHit.Part.NONE;
		double x = event.getX();
		double y = event.getY();
		boolean click = Math.abs(x - pressX) <= CLICK_TOLERANCE && Math.abs(y - pressY) <= CLICK_TOLERANCE;
		if (tool == Tool.DRAW) {
			releaseDrawing(x, y, click);
			return;
		}
		if (tool != Tool.FORECAST || !click) {
			return;
		}
		long slot = slotAt(x);
		forecastLayer.setSlot(slot);
		dirty = true;
	}

	/**
	 * Places the drawing whose tool is active, and ends the tool: a drawing of
	 * one point at the point of a click, a drawing of two points from the point
	 * pressed to the point released, kept within the pane. A drag with a drawing
	 * of one point was a pan, and a click with a drawing of two points places
	 * nothing: the tool stays.
	 *
	 * @param x     The x coordinate of the release.
	 * @param y     The y coordinate of the release.
	 * @param click Whether the mouse did not move from the press.
	 */
	private void releaseDrawing(double x, double y, boolean click) {
		boolean dragged = drawingKind.isDragged();
		if (dragged && click) {
			drawingLayer.setPreview(null);
			drawingsDirty = true;
			return;
		}
		if (!dragged && !click) {
			return;
		}
		Drawing drawing = Drawing.of(drawingKind, pressSlot, pressPrice, pressSlot, pressPrice);
		if (dragged) {
			double toX = Math.clamp(x, 0, getWidth() - 1);
			double toY = Math.clamp(y, 0, getHeight() - 1);
			long slot = slotAt(toX);
			double price = priceScale.toPrice(toY);
			drawing = Drawing.of(drawingKind, pressSlot, pressPrice, slot, price);
		}
		drawingLayer.add(drawing);
		endTool();
	}

	/**
	 * Redraws only the layer of the drawings, while one is dragged into place:
	 * the scales and the other layers have not changed.
	 */
	private void redrawDrawings() {
		// The layer is reached as a chart layer, as for the indicators.
		ChartLayer layer = drawingLayer;
		layer.redraw(timeScale, priceScale);
		placeHandles();
	}

	/**
	 * Moves the lines of the mouse and, with no tool active, shows the hand
	 * over a drawing, which a press selects and a drag moves.
	 *
	 * @param event The mouse event.
	 */
	private void mouseMoved(MouseEvent event) {
		mouseOver = true;
		double x = event.getX();
		double y = event.getY();
		if (tool == Tool.PAN) {
			DrawingHit.Found found = findDrawing(x, y);
			Cursor cursor = found != null ? Cursor.HAND : Cursor.CROSSHAIR;
			setCursor(cursor);
		}
		moveMouseLines(x, y);
	}

	/**
	 * @param x The x coordinate of the mouse.
	 * @param y The y coordinate of the mouse.
	 * @return The drawing and its part under the mouse, or null.
	 */
	private DrawingHit.Found findDrawing(double x, double y) {
		List<Drawing> drawings = drawingLayer.getDrawings();
		DrawingHit.Found found = DrawingHit.find(drawings, selected, timeScale, priceScale, x, y);
		return found;
	}

	/**
	 * A press with no tool active: on a drawing, selects it and grabs the part
	 * pressed, so a drag moves it whole or moves one of its points; elsewhere,
	 * clears the selection, and a drag pans.
	 *
	 * @param x The x coordinate of the press.
	 * @param y The y coordinate of the press.
	 */
	private void pressDrawings(double x, double y) {
		DrawingHit.Found found = findDrawing(x, y);
		if (found == null) {
			select(null);
			return;
		}
		Drawing drawing = found.drawing();
		select(drawing);
		grabbed = drawing;
		grabbedPart = found.part();
	}

	/**
	 * A double-click on a drawing with no tool active, the mouse not moved from
	 * the press: opens its properties (see {@link DrawingDialog}) and puts the
	 * drawing changed in its place, still selected if it is shown.
	 *
	 * @param event The mouse event.
	 */
	private void mouseClicked(MouseEvent event) {
		boolean primary = event.getButton() == MouseButton.PRIMARY;
		boolean doubleClick = event.getClickCount() == 2;
		if (!primary || !doubleClick || tool != Tool.PAN) {
			return;
		}
		double x = event.getX();
		double y = event.getY();
		boolean click = Math.abs(x - pressX) <= CLICK_TOLERANCE && Math.abs(y - pressY) <= CLICK_TOLERANCE;
		if (!click) {
			return;
		}
		DrawingHit.Found found = findDrawing(x, y);
		if (found == null) {
			return;
		}
		Drawing drawing = found.drawing();
		Window owner = getScene().getWindow();
		long period = getPeriod();
		int decimals = getPriceDecimals();
		Drawing changed = DrawingDialog.edit(owner, drawing, period, decimals);
		if (changed == null) {
			return;
		}
		select(null);
		drawingLayer.replace(drawing, changed);
		if (changed.isShown()) {
			select(changed);
		}
		drawingsDirty = true;
	}

	/**
	 * Moves the drawing grabbed by the drag from the press: whole, by the bars
	 * and the pixels the mouse moved, so it keeps its shape and stays on bars;
	 * or one of its points to the mouse, kept within the pane, along what its
	 * kind leaves free (see {@link Drawing#movePoint}). Each move starts from
	 * the drawing as it was at the press, so the steps do not add their
	 * roundings.
	 *
	 * @param x The x coordinate of the mouse.
	 * @param y The y coordinate of the mouse.
	 */
	private void moveGrabbed(double x, double y) {
		double pointX = Math.clamp(x, 0, getWidth() - 1);
		double pointY = Math.clamp(y, 0, getHeight() - 1);
		long slot = slotAt(pointX);
		double price = priceScale.toPrice(pointY);
		Drawing moved = switch (grabbedPart) {
			case NONE:
				yield grabbed;
			case BODY:
				yield moveWhole(grabbed, x - pressX, y - pressY);
			case FROM:
				yield grabbed.movePoint(true, slot, price);
			case TO:
				yield grabbed.movePoint(false, slot, price);
		};
		drawingLayer.replace(selected, moved);
		selected = moved;
		drawingLayer.setSelected(moved);
		drawingsDirty = true;
	}

	/**
	 * Moves a drawing whole: both points by the same positions of the time axis,
	 * the movement of the mouse rounded to positions, so it stays on bars, and
	 * by the same pixels in price, so a logarithmic scale keeps its shape.
	 *
	 * @param drawing The drawing.
	 * @param dx      The movement of the mouse in x, in pixels.
	 * @param dy      The movement of the mouse in y, in pixels.
	 * @return The drawing moved.
	 */
	private Drawing moveWhole(Drawing drawing, double dx, double dy) {
		long positions = Math.round(dx / timeScale.getSlotWidth());
		SlotIndex index = timeScale.getIndex();
		long fromPosition = index.positionOf(drawing.getFromSlot());
		long toPosition = index.positionOf(drawing.getToSlot());
		long fromSlot = index.slotAt(fromPosition + positions);
		long toSlot = index.slotAt(toPosition + positions);
		double fromY = priceScale.toY(drawing.getFromPrice());
		double toY = priceScale.toY(drawing.getToPrice());
		double fromPrice = priceScale.toPrice(fromY + dy);
		double toPrice = priceScale.toPrice(toY + dy);
		Drawing moved = drawing.moveTo(fromSlot, fromPrice, toSlot, toPrice);
		return moved;
	}

	/**
	 * Selects a drawing, or clears the selection: the layer draws it brighter,
	 * its handles show, and Del and Esc are caught by a filter on the scene of
	 * the pane while there is a selection, as Esc for the tools.
	 *
	 * @param drawing The drawing, or null to clear the selection.
	 */
	private void select(Drawing drawing) {
		if (drawing == selected) {
			return;
		}
		selected = drawing;
		drawingLayer.setSelected(drawing);
		drawingsDirty = true;
		if (drawing != null && selectionScene == null) {
			selectionScene = getScene();
			selectionScene.addEventFilter(KeyEvent.KEY_PRESSED, selectionFilter);
		}
		if (drawing == null && selectionScene != null) {
			selectionScene.removeEventFilter(KeyEvent.KEY_PRESSED, selectionFilter);
			selectionScene = null;
		}
		placeHandles();
	}

	/**
	 * Removes the selected drawing with Del, and clears the selection with Esc,
	 * consuming the key. Del acts only with the mouse over the pane, so another
	 * chart of the same window keeps its selected drawing, and is left to a
	 * text field that has the focus.
	 *
	 * @param event The key event.
	 */
	private void selectionKeyPressed(KeyEvent event) {
		KeyCode code = event.getCode();
		if (code == KeyCode.ESCAPE) {
			select(null);
			event.consume();
			return;
		}
		if (code != KeyCode.DELETE || !mouseOver) {
			return;
		}
		Node focused = selectionScene.getFocusOwner();
		if (focused instanceof TextInputControl) {
			return;
		}
		removeDrawing(selected);
		event.consume();
	}

	/**
	 * Places the handles of the selected drawing at its points, at the middle of
	 * the pixels: one for a drawing of one point, two for one of two points.
	 * Without a selection, or with the selected drawing hidden, they hide.
	 */
	private void placeHandles() {
		boolean shown = selected != null && selected.isShown();
		fromHandle.setVisible(shown);
		toHandle.setVisible(shown && selected.getKind().isDragged());
		if (!shown) {
			return;
		}
		double half = HANDLE_SIZE / 2;
		double fromX = Math.floor(timeScale.slotX(selected.getFromSlot())) + 0.5;
		double fromY = Math.floor(priceScale.toY(selected.getFromPrice())) + 0.5;
		double toX = Math.floor(timeScale.slotX(selected.getToSlot())) + 0.5;
		double toY = Math.floor(priceScale.toY(selected.getToPrice())) + 0.5;
		fromHandle.setX(fromX - half);
		fromHandle.setY(fromY - half);
		toHandle.setX(toX - half);
		toHandle.setY(toY - half);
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
	 * @param x An x coordinate.
	 * @return The slot of the position at the coordinate.
	 */
	private long slotAt(double x) {
		double position = Math.floor(timeScale.toPosition(x));
		SlotIndex index = timeScale.getIndex();
		long slot = index.slotAt((long) position);
		return slot;
	}

	/**
	 * Places the measure of the ruler with the scales of the pane.
	 */
	private void placeRuler() {
		double width = getWidth();
		double height = getHeight();
		ruler.place(timeScale, priceScale, width, height);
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
		placeRuler();
		placeHandles();
		showBarInfo();
		showToolHint();
		if (onRedraw != null) {
			onRedraw.run();
		}
	}

	/**
	 * Adds a layer on top of the others but the drawings, which stay on top of
	 * all, and under the lines of the mouse, its canvas sized with the pane, and
	 * redraws the pane.
	 *
	 * @param layer The layer.
	 */
	private void addLayer(ChartLayer layer) {
		Canvas canvas = layer.getCanvas();
		canvas.widthProperty().bind(widthProperty());
		canvas.heightProperty().bind(heightProperty());
		boolean underDrawings = drawingLayer != null && layer != drawingLayer;
		int index = underDrawings ? layers.size() - 1 : layers.size();
		getChildren().add(index, canvas);
		layers.add(index, layer);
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
	 * Installs the forecast of a model on its own layer on top of the others,
	 * replacing the forecast installed before, and activates its tool, so the
	 * next click chooses its bar.
	 *
	 * @param model      The model.
	 * @param forecaster The forecaster of the model.
	 */
	void installForecast(ForecastModel model, Forecaster forecaster) {
		if (forecastLayer != null) {
			removeForecast();
		}
		ForecastLayer layer = new ForecastLayer(source, model, forecaster);
		forecastLayer = layer;
		addLayer(layer);
		activateForecast();
	}

	/**
	 * Removes the forecast, its layer and its canvas, ends its tool if active,
	 * and redraws the pane.
	 */
	void removeForecast() {
		if (tool == Tool.FORECAST) {
			endTool();
		}
		// The canvas is reached as a chart layer, as for the indicators.
		ChartLayer chartLayer = forecastLayer;
		Canvas canvas = chartLayer.getCanvas();
		canvas.widthProperty().unbind();
		canvas.heightProperty().unbind();
		getChildren().remove(canvas);
		layers.remove(chartLayer);
		forecastLayer = null;
		dirty = true;
	}

	/**
	 * @return The layer of the forecast, or null.
	 */
	ForecastLayer getForecast() {
		return forecastLayer;
	}

	/**
	 * @return The drawings, in the order they were placed, not to be modified.
	 */
	List<Drawing> getDrawings() {
		List<Drawing> drawings = drawingLayer.getDrawings();
		return drawings;
	}

	/**
	 * Removes a drawing and redraws its layer.
	 *
	 * @param drawing The drawing.
	 */
	void removeDrawing(Drawing drawing) {
		if (drawing == selected) {
			select(null);
		}
		drawingLayer.remove(drawing);
		drawingsDirty = true;
	}

	/**
	 * Shows or hides a drawing and redraws its layer; a hidden drawing is no
	 * longer selected.
	 *
	 * @param drawing The drawing.
	 * @param shown   Whether the drawing is shown.
	 */
	void setDrawingShown(Drawing drawing, boolean shown) {
		if (!shown && drawing == selected) {
			select(null);
		}
		drawing.setShown(shown);
		drawingsDirty = true;
	}

	/**
	 * @return The period of the slots of the series, in milliseconds.
	 */
	long getPeriod() {
		long period = source.getPeriod().toMillis();
		return period;
	}

	/**
	 * @return The number of decimals of the prices of the series.
	 */
	int getPriceDecimals() {
		int decimals = source.getPriceDecimals();
		return decimals;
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
	 * @return The layers of the installed indicators that are shown, in the
	 *         order they were installed.
	 */
	private List<IndicatorLayer> getShownIndicators() {
		List<IndicatorLayer> shown = new ArrayList<>();
		for (IndicatorLayer indicator : indicators) {
			if (indicator.isShown()) {
				shown.add(indicator);
			}
		}
		return shown;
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
	 * Reads the slots of the bars, which count the bars of the ruler, gives the
	 * time scale the index of its positions, by the mode of the axis, and the
	 * positions of the first and last bars of the source, which limit the zoom
	 * out and the pan, and places the last bar at the right space. Without bars,
	 * the time scale stays where it is.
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
		barIndex = readBarSlots(period);
		drawingLayer.setBarIndex(barIndex);
		SlotIndex index = switch (mode) {
			case ALL_SLOTS:
				yield SlotIndex.allSlots();
			case BAR_SLOTS:
				yield barIndex;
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
