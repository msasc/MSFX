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
 * <li>A free window returns to the frame when it is moved by its title and
 * released over a dock, in the centre or at an edge. Closing it closes the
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
	 * Opacity of a free window moved over a dock of the frame.
	 */
	private static final double HOVER_OPACITY = 0.6;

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
	 * Whether the view being dragged was dropped on a dock.
	 */
	private boolean dropped;
	/**
	 * The dock of the frame under the mouse while a free window is moved, or
	 * null.
	 */
	private Dock hovered;
	/**
	 * The zone of the hovered dock, or null.
	 */
	private Dock.Zone hoveredZone;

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
	 * Closes a view from the code, as its own close button does: removes it from
	 * its dock or closes its free window. A view already closed is left as it is.
	 *
	 * @param view The view.
	 */
	public void closeView(View view) {
		Dock dock = getDock(view);
		if (dock != null) {
			dock.remove(view);
			return;
		}
		ViewWindow window = windows.get(view);
		if (window != null) {
			windowClosed(window);
		}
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
		dragged = null;
		dropped = true;
		place(view, target, zone);
	}

	/**
	 * Called while a free window is moved: shows the zone of the dock of the
	 * frame under the mouse, if any, and makes the window translucent over it.
	 *
	 * @param window  The free window.
	 * @param screenX The x coordinate of the mouse, on the screen.
	 * @param screenY The y coordinate of the mouse, on the screen.
	 */
	void windowMoved(ViewWindow window, double screenX, double screenY) {
		Dock dock = null;
		Dock.Zone zone = null;
		if (!frame.isIconified()) {
			for (Dock candidate : pane.getDocks()) {
				zone = candidate.getZoneAtScreen(screenX, screenY);
				if (zone != null) {
					dock = candidate;
					break;
				}
			}
		}
		if (hovered != null && hovered != dock) {
			hovered.hideIndicator();
		}
		hovered = dock;
		hoveredZone = zone;
		if (dock != null) {
			dock.showIndicator(zone);
		}
		double opacity = (dock != null ? HOVER_OPACITY : 1.0);
		window.getStage().setOpacity(opacity);
	}

	/**
	 * Called when the move of a free window ends: if the mouse is over a dock
	 * of the frame, the view is placed there and the window closes.
	 *
	 * @param window  The free window.
	 * @param screenX The x coordinate of the mouse, on the screen.
	 * @param screenY The y coordinate of the mouse, on the screen.
	 */
	void windowReleased(ViewWindow window, double screenX, double screenY) {
		windowMoved(window, screenX, screenY);
		Dock dock = hovered;
		Dock.Zone zone = hoveredZone;
		if (dock != null) {
			dock.hideIndicator();
		}
		hovered = null;
		hoveredZone = null;
		window.getStage().setOpacity(1.0);
		if (dock == null) {
			return;
		}
		place(window.getView(), dock, zone);
		frame.toFront();
	}

	/**
	 * Closes a free window and its view, from its close button.
	 *
	 * @param window The free window.
	 */
	void windowClosed(ViewWindow window) {
		windows.remove(window.getView());
		window.getStage().close();
	}

	/**
	 * Places a view in a zone of a dock: as a tab in the centre, or in a new
	 * dock that splits it at an edge.
	 *
	 * @param view   The view.
	 * @param target The dock.
	 * @param zone   The zone.
	 */
	private void place(View view, Dock target, Dock.Zone zone) {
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
		dropped = false;
		event.consume();
	}

	/**
	 * Ends the drag of a tab. If no dock took it and the mouse is outside the
	 * frame, the view is detached to a free window there. The transfer mode is
	 * not looked at: another application under the mouse may accept the drop.
	 *
	 * @param view  The view.
	 * @param event The drag event.
	 */
	private void tabDragDone(View view, DragEvent event) {
		dragged = null;
		event.consume();
		if (dropped) {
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
