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
import java.util.List;

import javafx.collections.ListChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.event.EventHandler;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.DragEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * A dock: a tab pane that holds views, the leaf of the split tree of a
 * {@link DockPane}. While a view is dragged over it, an indicator shows where
 * it would go: the centre adds it as a tab, an edge splits the dock. First
 * stage, a sample.
 *
 * @author Miquel Sas
 */
public class Dock extends StackPane {

	/**
	 * Where a dragged view is dropped on a dock.
	 */
	enum Zone {
		/** Added as a tab of the dock. */
		CENTER,
		/** In a new dock at the left. */
		LEFT,
		/** In a new dock at the right. */
		RIGHT,
		/** In a new dock above. */
		TOP,
		/** In a new dock below. */
		BOTTOM
	}

	/**
	 * Fraction of the width or height of the dock that makes the edge zones.
	 */
	private static final double EDGE = 0.25;
	/**
	 * Style of the drop indicator.
	 */
	private static final String INDICATOR_STYLE =
			"-fx-background-color: rgba(0, 120, 215, 0.25); -fx-border-color: rgb(0, 120, 215); -fx-border-width: 2;";

	/**
	 * The manager of the docks.
	 */
	private final DockManager manager;
	/**
	 * The tab pane that holds the views.
	 */
	private final TabPane tabPane = new TabPane();
	/**
	 * The indicator of the drop zone, shown while a view is dragged over.
	 */
	private final Region indicator = new Region();

	/**
	 * @param manager The manager of the docks.
	 */
	Dock(DockManager manager) {
		this.manager = manager;
		indicator.setStyle(INDICATOR_STYLE);
		indicator.setManaged(false);
		indicator.setMouseTransparent(true);
		indicator.setVisible(false);
		getChildren().addAll(tabPane, indicator);

		ListChangeListener<Tab> tabsListener = change -> tabsChanged();
		tabPane.getTabs().addListener(tabsListener);
		EventHandler<MouseEvent> pressed = event -> manager.setActive(this);
		addEventFilter(MouseEvent.MOUSE_PRESSED, pressed);
		EventHandler<DragEvent> over = event -> dragOver(event);
		setOnDragOver(over);
		EventHandler<DragEvent> exited = event -> hideIndicator();
		setOnDragExited(exited);
		EventHandler<DragEvent> dropped = event -> dragDropped(event);
		setOnDragDropped(dropped);
	}

	/**
	 * Adds a view as the last tab and selects it.
	 *
	 * @param view The view.
	 */
	void add(View view) {
		Tab tab = view.getTab();
		tabPane.getTabs().add(tab);
		tabPane.getSelectionModel().select(tab);
	}

	/**
	 * Removes a view.
	 *
	 * @param view The view.
	 */
	void remove(View view) {
		tabPane.getTabs().remove(view.getTab());
	}

	/**
	 * @return The views, in the order of their tabs.
	 */
	List<View> getViews() {
		List<View> views = new ArrayList<>();
		for (Tab tab : tabPane.getTabs()) {
			views.add((View) tab.getUserData());
		}
		return views;
	}

	/**
	 * @return Whether the dock has no views.
	 */
	boolean isEmpty() {
		return tabPane.getTabs().isEmpty();
	}

	/**
	 * Tells the manager when the dock becomes empty, to remove it.
	 */
	private void tabsChanged() {
		if (isEmpty()) {
			manager.dockEmptied(this);
		}
	}

	/**
	 * Accepts a dragged view and shows the zone where it would go.
	 *
	 * @param event The drag event.
	 */
	private void dragOver(DragEvent event) {
		if (!manager.isDragging()) {
			return;
		}
		event.acceptTransferModes(TransferMode.MOVE);
		Zone zone = getZone(event.getX(), event.getY());
		showIndicator(zone);
		event.consume();
	}

	/**
	 * Shows where a view dropped in a zone would go.
	 *
	 * @param zone The zone.
	 */
	void showIndicator(Zone zone) {
		double w = getWidth();
		double h = getHeight();
		switch (zone) {
			case CENTER:
				indicator.resizeRelocate(0, 0, w, h);
				break;
			case LEFT:
				indicator.resizeRelocate(0, 0, w / 2, h);
				break;
			case RIGHT:
				indicator.resizeRelocate(w / 2, 0, w / 2, h);
				break;
			case TOP:
				indicator.resizeRelocate(0, 0, w, h / 2);
				break;
			case BOTTOM:
				indicator.resizeRelocate(0, h / 2, w, h / 2);
				break;
		}
		indicator.setVisible(true);
	}

	/**
	 * Hides the indicator of the drop zone.
	 */
	void hideIndicator() {
		indicator.setVisible(false);
	}

	/**
	 * @param screenX The x coordinate, on the screen.
	 * @param screenY The y coordinate, on the screen.
	 * @return The zone of the point, or null if it is outside the dock.
	 */
	Zone getZoneAtScreen(double screenX, double screenY) {
		Point2D point = screenToLocal(screenX, screenY);
		if (point == null) {
			return null;
		}
		double x = point.getX();
		double y = point.getY();
		if (x < 0 || y < 0 || x >= getWidth() || y >= getHeight()) {
			return null;
		}
		Zone zone = getZone(x, y);
		return zone;
	}

	/**
	 * Drops the dragged view in the zone.
	 *
	 * @param event The drag event.
	 */
	private void dragDropped(DragEvent event) {
		hideIndicator();
		if (!manager.isDragging()) {
			return;
		}
		Zone zone = getZone(event.getX(), event.getY());
		manager.drop(this, zone);
		event.setDropCompleted(true);
		event.consume();
	}

	/**
	 * Returns the zone of a point. The header of the tabs is always the centre,
	 * to join the views of the dock, and the edges are measured on the area
	 * below it.
	 *
	 * @param x The x coordinate, in the dock.
	 * @param y The y coordinate, in the dock.
	 * @return The zone of the point.
	 */
	private Zone getZone(double x, double y) {
		double top = getHeaderBottom();
		if (y < top) {
			return Zone.CENTER;
		}
		double w = getWidth();
		double h = getHeight() - top;
		double below = y - top;
		if (x < w * EDGE) {
			return Zone.LEFT;
		}
		if (x > w * (1 - EDGE)) {
			return Zone.RIGHT;
		}
		if (below < h * EDGE) {
			return Zone.TOP;
		}
		if (below > h * (1 - EDGE)) {
			return Zone.BOTTOM;
		}
		return Zone.CENTER;
	}

	/**
	 * @return The bottom of the header of the tabs, in the dock, or zero if the
	 *         tab pane has no header yet.
	 */
	private double getHeaderBottom() {
		Node header = tabPane.lookup(".tab-header-area");
		if (header == null) {
			return 0;
		}
		Bounds inScene = header.localToScene(header.getBoundsInLocal());
		Bounds inDock = sceneToLocal(inScene);
		return inDock.getMaxY();
	}
}
