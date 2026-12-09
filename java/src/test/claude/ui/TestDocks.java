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

package test.claude.ui;

import static test.claude.Check.*;

import java.awt.AWTException;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.View;
import test.claude.Check;

/**
 * Tests the docks of {@link DockManager} by driving the mouse over its own
 * window with the AWT robot: a tab dragged to the edge of its dock splits it,
 * and dragged back to the centre of the first dock it returns there, the empty
 * dock being removed. It moves the real mouse for a few seconds; run it by
 * hand, not in RunAll.
 *
 * @author Miquel Sas
 */
public class TestDocks extends Application {

	/**
	 * The stage of the test.
	 */
	private Stage stage;

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		launch(args);
	}

	/**
	 * Creates the test, as JavaFX requires.
	 */
	public TestDocks() {
	}

	/**
	 * Opens the window with three views and starts the robot on another thread.
	 *
	 * @param stage The window.
	 */
	@Override
	public void start(Stage stage) {
		this.stage = stage;
		stage.setTitle("TestDocks");
		stage.setX(100);
		stage.setY(100);
		DockManager docks = new DockManager(stage, 900, 600);
		for (int i = 1; i <= 3; i++) {
			StringBuilder title = new StringBuilder();
			title.append("View-0");
			title.append(i);
			Label label = new Label(title.toString());
			View view = new View(title.toString(), new StackPane(label));
			docks.addView(view);
		}
		// Always on top, so the robot never presses on another application.
		stage.setAlwaysOnTop(true);
		stage.show();
		Runnable robot = () -> drive();
		Thread thread = new Thread(robot);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Drives the mouse and checks the docks after each drag.
	 */
	private void drive() {
		Check.start("TestDocks");
		try {
			Robot robot = new Robot();
			pause(1500);

			section("Split a dock");
			Supplier<Point2D> fromSupplier = () -> getTabLabel("View-02");
			Point2D from = onFX(fromSupplier);
			Supplier<Point2D> edgeSupplier = () -> getEdge();
			Point2D edge = onFX(edgeSupplier);
			drag(robot, from, edge);
			pause(800);
			Supplier<String> state = () -> getState();
			equal("View-02 to the right edge", onFX(state), "[View-01, View-03] [View-02]");

			section("Return to the first dock, by its tab header");
			from = onFX(fromSupplier);
			Supplier<Point2D> headerSupplier = () -> getHeader(0);
			Point2D header = onFX(headerSupplier);
			drag(robot, from, header);
			pause(800);
			equal("View-02 to the tab header of the first dock", onFX(state), "[View-01, View-03, View-02]");

			section("Split again and return by the centre");
			from = onFX(fromSupplier);
			edge = onFX(edgeSupplier);
			drag(robot, from, edge);
			pause(800);
			equal("View-02 to the right edge", onFX(state), "[View-01, View-03] [View-02]");
			from = onFX(fromSupplier);
			Supplier<Point2D> centreSupplier = () -> getCentre(0);
			Point2D centre = onFX(centreSupplier);
			drag(robot, from, centre);
			pause(800);
			equal("View-02 to the centre of the first dock", onFX(state), "[View-01, View-03, View-02]");

			section("Detach and return the free window");
			from = onFX(fromSupplier);
			Supplier<Point2D> outsideSupplier = () -> getOutside();
			Point2D outside = onFX(outsideSupplier);
			drag(robot, from, outside);
			pause(1000);
			equal("View-02 detached", onFX(state), "[View-01, View-03]");
			Runnable onTop = () -> setFreeWindowOnTop();
			Platform.runLater(onTop);
			pause(300);
			Supplier<Integer> windowsSupplier = () -> getWindowCount();
			equal("Windows", String.valueOf(onFX(windowsSupplier)), "2");
			Supplier<Point2D> titleSupplier = () -> getFreeWindowTitle();
			Point2D title = onFX(titleSupplier);
			header = onFX(headerSupplier);
			drag(robot, title, header);
			pause(1000);
			equal("Free window to the tab header", onFX(state), "[View-01, View-03, View-02]");
			equal("Windows", String.valueOf(onFX(windowsSupplier)), "1");
		} catch (AWTException exc) {
			exc.printStackTrace();
		} finally {
			summary();
			Platform.exit();
		}
	}

	/**
	 * Drags with the mouse, in small steps so the drag is detected and followed.
	 *
	 * @param robot The robot.
	 * @param from  The screen point where the drag starts.
	 * @param to    The screen point where it ends.
	 */
	private void drag(Robot robot, Point2D from, Point2D to) {
		robot.mouseMove((int) from.getX(), (int) from.getY());
		pause(200);
		robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
		pause(200);
		int steps = 40;
		for (int i = 1; i <= steps; i++) {
			double x = from.getX() + (to.getX() - from.getX()) * i / steps;
			double y = from.getY() + (to.getY() - from.getY()) * i / steps;
			robot.mouseMove((int) x, (int) y);
			pause(30);
		}
		pause(500);
		robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
	}

	/**
	 * @param title The title of a view.
	 * @return The screen centre of the label of its tab.
	 */
	private Point2D getTabLabel(String title) {
		for (Node node : stage.getScene().getRoot().lookupAll(".tab")) {
			for (Node child : ((Parent) node).lookupAll(".label")) {
				if (child instanceof Label label && title.equals(label.getText())) {
					return getScreenCentre(label);
				}
			}
		}
		throw new IllegalStateException("Tab label not found");
	}

	/**
	 * @return A screen point near the right edge of the first tab pane.
	 */
	private Point2D getEdge() {
		TabPane tabPane = getTabPanes().get(0);
		Bounds bounds = tabPane.localToScreen(tabPane.getBoundsInLocal());
		Point2D edge = new Point2D(bounds.getMaxX() - 20, bounds.getCenterY());
		return edge;
	}

	/**
	 * @param index The index of a tab pane.
	 * @return A screen point in the header of the tab pane, right of its tabs.
	 */
	private Point2D getHeader(int index) {
		TabPane tabPane = getTabPanes().get(index);
		Node header = tabPane.lookup(".tab-header-area");
		Bounds bounds = header.localToScreen(header.getBoundsInLocal());
		Point2D point = new Point2D(bounds.getMinX() + bounds.getWidth() * 0.7, bounds.getCenterY());
		return point;
	}

	/**
	 * @return A screen point right of the window, outside it.
	 */
	private Point2D getOutside() {
		Point2D point = new Point2D(stage.getX() + stage.getWidth() + 150, stage.getY() + 200);
		return point;
	}

	/**
	 * @return The number of windows showing.
	 */
	private int getWindowCount() {
		int count = 0;
		for (Window window : Window.getWindows()) {
			if (window.isShowing()) {
				count++;
			}
		}
		return count;
	}

	/**
	 * Keeps the free window on top, above the stage of the test.
	 */
	private void setFreeWindowOnTop() {
		for (Window window : Window.getWindows()) {
			if (window != stage && window instanceof Stage free) {
				free.setAlwaysOnTop(true);
			}
		}
	}

	/**
	 * @return The screen centre of the title of the free window, the window
	 *         that is not the stage of the test.
	 */
	private Point2D getFreeWindowTitle() {
		for (Window window : Window.getWindows()) {
			if (window == stage || !window.isShowing()) {
				continue;
			}
			for (Node node : window.getScene().getRoot().lookupAll(".label")) {
				if (node instanceof Label label && "View-02".equals(label.getText())) {
					return getScreenCentre(label);
				}
			}
		}
		throw new IllegalStateException("Free window not found");
	}

	/**
	 * @param index The index of a tab pane.
	 * @return The screen centre of the tab pane.
	 */
	private Point2D getCentre(int index) {
		TabPane tabPane = getTabPanes().get(index);
		return getScreenCentre(tabPane);
	}

	/**
	 * @param node A node.
	 * @return The screen centre of the node.
	 */
	private Point2D getScreenCentre(Node node) {
		Bounds bounds = node.localToScreen(node.getBoundsInLocal());
		Point2D centre = new Point2D(bounds.getCenterX(), bounds.getCenterY());
		return centre;
	}

	/**
	 * @return The tab panes of the window, from left to right.
	 */
	private List<TabPane> getTabPanes() {
		List<TabPane> tabPanes = new ArrayList<>();
		for (Node node : stage.getScene().getRoot().lookupAll(".tab-pane")) {
			tabPanes.add((TabPane) node);
		}
		tabPanes.sort((a, b) -> Double.compare(a.localToScreen(0, 0).getX(), b.localToScreen(0, 0).getX()));
		return tabPanes;
	}

	/**
	 * @return The tabs of each tab pane, from left to right, like
	 *         "[View-01, View-03] [View-02]".
	 */
	private String getState() {
		StringBuilder b = new StringBuilder();
		for (TabPane tabPane : getTabPanes()) {
			if (!b.isEmpty()) {
				b.append(" ");
			}
			List<String> titles = new ArrayList<>();
			for (var tab : tabPane.getTabs()) {
				titles.add(((Label) tab.getGraphic()).getText());
			}
			b.append(titles);
		}
		return b.toString();
	}

	/**
	 * Runs a supplier on the JavaFX thread and waits for its result.
	 *
	 * @param <T>      The type of the result.
	 * @param supplier The supplier.
	 * @return The result.
	 */
	private static <T> T onFX(Supplier<T> supplier) {
		AtomicReference<T> result = new AtomicReference<>();
		CountDownLatch latch = new CountDownLatch(1);
		Runnable task = () -> {
			try {
				result.set(supplier.get());
			} finally {
				latch.countDown();
			}
		};
		Platform.runLater(task);
		try {
			latch.await();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
		}
		return result.get();
	}

	/**
	 * @param millis The milliseconds to sleep.
	 */
	private static void pause(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
		}
	}
}
