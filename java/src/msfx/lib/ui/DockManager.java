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
package msfx.lib.ui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.robot.Robot;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

/**
 * Manages the frame, the main window and the only one with docks, and the free
 * windows of the detached views, and every move of a view among them:
 * <ul>
 * <li>A view is added to the active dock, the last one clicked.</li>
 * <li>A view dragged to the centre of a dock is added as a tab; dragged to an
 * edge, it splits the dock.</li>
 * <li>A tab dropped outside the frame is detached to a free window of its own,
 * out of any tab pane.</li>
 * <li>A free window returns to the frame by dragging its strip to a dock, or
 * with its return button, to the active dock. Closing it closes the
 * view.</li>
 * <li>A dock left empty is removed; the frame keeps at least one dock.</li>
 * <li>Closing the frame closes the free windows.</li>
 * </ul>
 * First stage, a sample.
 *
 * @author Miquel Sas
 */
public class DockManager {

	/**
	 * Data format of a dragged view. Only the manager knows which view it is.
	 */
	private static final DataFormat VIEW_FORMAT = new DataFormat("msfx/view");
	/**
	 * Minimum width of a free window.
	 */
	private static final double MIN_WIDTH = 300;
	/**
	 * Minimum height of a free window.
	 */
	private static final double MIN_HEIGHT = 200;

	/**
	 * The frame.
	 */
	private final Stage frame;
	/**
	 * The dock pane of the frame.
	 */
	private final DockPane pane;
	/**
	 * The free windows, by view.
	 */
	private final Map<View, ViewWindow> windows = new LinkedHashMap<>();
	/**
	 * The accelerators installed in the scene of every window.
	 */
	private final Map<KeyCombination, Runnable> accelerators = new LinkedHashMap<>();
	/**
	 * The active dock, where views are added.
	 */
	private Dock active;
	/**
	 * The view being dragged, or null.
	 */
	private View dragged;

	/**
	 * Creates the manager and sets the scene of the frame, with a dock pane
	 * holding one empty dock.
	 *
	 * @param stage  The frame, the main window.
	 * @param width  The width of the scene.
	 * @param height The height of the scene.
	 * @throws NullPointerException If the stage is null.
	 */
	public DockManager(Stage stage, double width, double height) {
		frame = Objects.requireNonNull(stage, "Stage can not be null");
		Dock dock = new Dock(this);
		pane = new DockPane(dock);
		Scene scene = new Scene(pane, width, height);
		frame.setScene(scene);
		EventHandler<WindowEvent> hidden = event -> closeWindows();
		frame.setOnHidden(hidden);
		active = dock;
	}

	/**
	 * Installs an accelerator in the scene of every window, present and future.
	 *
	 * @param keys   The key combination.
	 * @param action The action.
	 */
	public void addAccelerator(KeyCombination keys, Runnable action) {
		accelerators.put(keys, action);
		frame.getScene().getAccelerators().put(keys, action);
		for (ViewWindow window : windows.values()) {
			window.getStage().getScene().getAccelerators().put(keys, action);
		}
	}

	/**
	 * Adds a view to the active dock.
	 *
	 * @param view The view.
	 * @throws NullPointerException If the view is null.
	 */
	public void addView(View view) {
		Objects.requireNonNull(view, "View can not be null");
		Dock dock = getTargetDock();
		move(view, dock);
	}

	/**
	 * @param dock The dock clicked.
	 */
	void setActive(Dock dock) {
		active = dock;
	}

	/**
	 * @return Whether a view is being dragged.
	 */
	boolean isDragging() {
		return dragged != null;
	}

	/**
	 * Drops the dragged view on a dock.
	 *
	 * @param target The dock.
	 * @param zone   The zone of the dock.
	 */
	void drop(Dock target, Dock.Zone zone) {
		View view = dragged;
		// The drop may close the window where the drag started, so the end of
		// the drag may never arrive there.
		dragged = null;
		Dock source = getDock(view);
		if (zone == Dock.Zone.CENTER) {
			if (source != target) {
				move(view, target);
			}
			return;
		}
		/* Splitting a dock to place its only view beside it changes nothing. */
		if (source == target && target.getViews().size() == 1) {
			return;
		}
		Dock added = new Dock(this);
		pane.split(target, added, zone);
		move(view, added);
	}

	/**
	 * Returns a free view to the active dock of the frame.
	 *
	 * @param view The view.
	 */
	void returnToFrame(View view) {
		Dock dock = getTargetDock();
		move(view, dock);
		frame.toFront();
	}

	/**
	 * Called by a dock that becomes empty. It is removed later, once the event
	 * that emptied it has ended, if it is still empty and is not the root dock
	 * of the frame.
	 *
	 * @param dock The dock.
	 */
	void dockEmptied(Dock dock) {
		Runnable removal = () -> removeEmpty(dock);
		Platform.runLater(removal);
	}

	/**
	 * Removes an empty dock, see {@link #dockEmptied(Dock)}.
	 *
	 * @param dock The dock.
	 */
	private void removeEmpty(Dock dock) {
		if (!dock.isEmpty() || dock == pane.getRoot() || !pane.contains(dock)) {
			return;
		}
		pane.remove(dock);
	}

	/**
	 * Moves a view to a dock, from the dock or the free window it is in, if
	 * any, and makes the dock active.
	 *
	 * @param view The view.
	 * @param dock The dock.
	 */
	private void move(View view, Dock dock) {
		install(view);
		Dock source = getDock(view);
		if (source != null) {
			source.remove(view);
		}
		ViewWindow window = windows.remove(view);
		if (window != null) {
			window.release();
		}
		dock.add(view);
		active = dock;
	}

	/**
	 * Installs the drag handlers on the label of the tab of a view, once.
	 *
	 * @param view The view.
	 */
	private void install(View view) {
		if (view.isInstalled()) {
			return;
		}
		Label label = view.getLabel();
		EventHandler<MouseEvent> detected = event -> dragDetected(view, label, event);
		label.setOnDragDetected(detected);
		EventHandler<DragEvent> done = event -> tabDragDone(view, event);
		label.setOnDragDone(done);
		view.setInstalled();
	}

	/**
	 * Starts the drag of a view, from the label of its tab or the strip of its
	 * free window.
	 *
	 * @param view   The view.
	 * @param source The node where the drag starts.
	 * @param event  The mouse event.
	 */
	private void dragDetected(View view, Node source, MouseEvent event) {
		Dragboard board = source.startDragAndDrop(TransferMode.MOVE);
		ClipboardContent content = new ClipboardContent();
		content.put(VIEW_FORMAT, view.getTitle());
		board.setContent(content);
		WritableImage image = view.getLabel().snapshot(null, null);
		board.setDragView(image);
		dragged = view;
		event.consume();
	}

	/**
	 * Ends the drag of a tab. If no dock took it and the mouse is outside the
	 * frame, the view is detached to a free window there.
	 *
	 * @param view  The view.
	 * @param event The drag event.
	 */
	private void tabDragDone(View view, DragEvent event) {
		dragged = null;
		event.consume();
		if (event.getTransferMode() != null) {
			return;
		}
		Robot robot = new Robot();
		Point2D mouse = robot.getMousePosition();
		boolean insideX = mouse.getX() >= frame.getX() && mouse.getX() < frame.getX() + frame.getWidth();
		boolean insideY = mouse.getY() >= frame.getY() && mouse.getY() < frame.getY() + frame.getHeight();
		if (insideX && insideY) {
			return;
		}
		detach(view, mouse);
	}

	/**
	 * Ends the drag of the strip of a free window: a dock took it or not, the
	 * window is not moved.
	 *
	 * @param event The drag event.
	 */
	private void stripDragDone(DragEvent event) {
		dragged = null;
		event.consume();
	}

	/**
	 * Detaches a view to a free window, of the size of the dock it leaves.
	 *
	 * @param view     The view.
	 * @param location The location of the window, on the screen.
	 */
	private void detach(View view, Point2D location) {
		Dock source = getDock(view);
		double width = Math.max(MIN_WIDTH, source.getWidth());
		double height = Math.max(MIN_HEIGHT, source.getHeight());
		source.remove(view);
		ViewWindow window = new ViewWindow(this, view, width, height);
		Stage stage = window.getStage();
		stage.getScene().getAccelerators().putAll(accelerators);
		stage.setX(location.getX());
		stage.setY(location.getY());
		HBox strip = window.getStrip();
		EventHandler<MouseEvent> detected = event -> dragDetected(view, strip, event);
		strip.setOnDragDetected(detected);
		EventHandler<DragEvent> done = event -> stripDragDone(event);
		strip.setOnDragDone(done);
		EventHandler<WindowEvent> closing = event -> windows.remove(view);
		stage.setOnCloseRequest(closing);
		windows.put(view, window);
		stage.show();
	}

	/**
	 * Closes the free windows, when the frame is closed.
	 */
	private void closeWindows() {
		List<ViewWindow> list = new ArrayList<>(windows.values());
		windows.clear();
		for (ViewWindow window : list) {
			window.getStage().close();
		}
	}

	/**
	 * @return The active dock if it is still in the frame, otherwise the first
	 *         dock of the frame.
	 */
	private Dock getTargetDock() {
		if (active != null && pane.contains(active)) {
			return active;
		}
		return pane.getFirstDock();
	}

	/**
	 * @param view The view.
	 * @return The dock that holds the view, or null if it is in a free window
	 *         or nowhere.
	 */
	private Dock getDock(View view) {
		TabPane tabPane = view.getTab().getTabPane();
		if (tabPane == null) {
			return null;
		}
		return (Dock) tabPane.getParent();
	}
}
