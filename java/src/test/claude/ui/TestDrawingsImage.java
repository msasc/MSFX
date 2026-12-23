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

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.training.ModelCatalog;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.chart.ChartView;
import msfx.lib.ui.chart.TimeAxisMode;
import msfx.lib.ui.chart.forecast.ForecastModels;
import msfx.lib.util.Images;

/**
 * Places the drawings on a chart of the local msfx database, out of the
 * screen, as a user does, from the menu of the chart and with the mouse, and
 * saves an image of each step to look at it: every kind of drawing; the hand
 * over a drawing, a drawing selected, moved whole, another resized by a handle,
 * a handle that keeps its bar, Del removing the selected one, a rule selected
 * and Esc clearing the selection; the properties of a drawing by a
 * double-click, a price typed with a decimal comma, a price that is not a
 * number, and a vertical line hidden; one being dragged into place, fainter; Esc
 * ending a tool before placing; a drawing in
 * the space after the last bar; a drawing over a forecast; and the dialog of
 * the objects of the chart with the drawings listed. The class path holds the
 * root of the training data with a model of EURUSD H01 of the test server, for
 * the forecast. Launched from the module path of JavaFX, with the file of the
 * image as argument: each step adds its name to it.
 *
 * @author Miquel Sas
 */
public class TestDrawingsImage extends Application {

	/**
	 * The engine of the database.
	 */
	private DBEngine db;
	/**
	 * The file of the images.
	 */
	private String path;
	/**
	 * The view of the chart.
	 */
	private ChartView view;
	/**
	 * The main window.
	 */
	private Stage stage;

	/**
	 * Opens the chart out of the screen and goes through the steps.
	 *
	 * @param primary The window, given by JavaFX.
	 */
	@Override
	public void start(Stage primary) {
		stage = primary;
		Session session = new Session(Session.MASTER);
		Session.register(session);
		path = getParameters().getRaw().get(0);
		db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		QuotesBarSource source;
		try {
			source = new QuotesBarSource(db, "TD", "EURUSD", "H01");
		} catch (SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		ModelCatalog catalog = new ModelCatalog();
		ForecastModels models = catalog.forSeries("TD", "EURUSD", "H01");
		Desktop desktop = new Desktop(stage, 1200, 700);
		view = new ChartView(desktop, "TD EURUSD H01", source, TimeAxisMode.BAR_SLOTS, models);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		List<PauseTransition> steps = new ArrayList<>();
		steps.add(step(1500, () -> drawAll()));
		steps.add(step(800, () -> {
			save(view.getContent(), "all");
			hover(0.5, 0.2);
			hover(0.5, 0.5);
			press(0.5, 0.2);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "selected");
			dragTo(0.5, 0.26);
			release(0.5, 0.26);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "moved");
			press(0.7, 0.3);
			dragTo(0.78, 0.12);
			release(0.78, 0.12);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "resized");
			press(0.22, 0.3);
			dragTo(0.3, 0.18);
			release(0.3, 0.18);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "locked");
			delete();
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "deleted");
			press(0.8, 0.45);
			release(0.8, 0.45);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "rule-selected");
			escape();
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "deselected");
			doubleClick(0.5, 0.26);
		}));
		steps.add(step(800, () -> {
			DialogPane dialog = findDialog();
			save(dialog, "properties");
			TextField price = (TextField) dialog.lookup(".text-field");
			price.setText("1,0890");
			Button ok = (Button) dialog.lookupButton(ButtonType.OK);
			Runnable accept = () -> ok.fire();
			Platform.runLater(accept);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "properties-applied");
			doubleClick(0.05, 0.9);
		}));
		steps.add(step(800, () -> {
			DialogPane dialog = findDialog();
			TextField price = (TextField) dialog.lookup(".text-field");
			price.setText("abc");
			Button ok = (Button) dialog.lookupButton(ButtonType.OK);
			// Out of the animation: the dialog resized by the problem would run
			// the pulse of the animation again inside it.
			Runnable accept = () -> ok.fire();
			Platform.runLater(accept);
		}));
		steps.add(step(500, () -> {
			DialogPane dialog = findDialog();
			save(dialog, "properties-problem");
			Button cancel = (Button) dialog.lookupButton(ButtonType.CANCEL);
			Runnable giveUp = () -> cancel.fire();
			Platform.runLater(giveUp);
		}));
		steps.add(step(500, () -> doubleClick(0.12, 0.5)));
		steps.add(step(800, () -> {
			DialogPane dialog = findDialog();
			save(dialog, "properties-vertical");
			CheckBox shown = (CheckBox) dialog.lookup(".check-box");
			shown.setSelected(false);
			Button ok = (Button) dialog.lookupButton(ButtonType.OK);
			Runnable accept = () -> ok.fire();
			Platform.runLater(accept);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "properties-hidden");
			activate("Drawings", "Trend line");
			press(0.15, 0.85);
			dragTo(0.45, 0.35);
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "preview");
			release(0.45, 0.35);
			activate("Drawings", "Vertical line");
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "tool-active");
			escape();
		}));
		steps.add(step(500, () -> {
			save(view.getContent(), "after-escape");
			pan(0.85, 0.35);
			activate("Drawings", "Horizontal rule");
			press(0.5, 0.5);
			dragTo(0.85, 0.52);
			release(0.85, 0.52);
		}));
		steps.add(step(800, () -> {
			save(view.getContent(), "future");
			openObjects();
		}));
		steps.add(step(1200, () -> {
			DialogPane dialog = findDialog();
			save(dialog, "objects");
			Button close = (Button) dialog.lookupButton(ButtonType.CLOSE);
			Runnable closing = () -> close.fire();
			Platform.runLater(closing);
		}));
		steps.add(step(500, () -> openForecast()));
		steps.add(step(1500, () -> {
			DialogPane dialog = findDialog();
			Button ok = (Button) dialog.lookupButton(ButtonType.OK);
			Runnable accept = () -> ok.fire();
			Platform.runLater(accept);
		}));
		steps.add(step(4000, () -> {
			click(0.3, 0.5);
		}));
		steps.add(step(1500, () -> {
			escape();
			activate("Drawings", "Horizontal line from bar");
			click(0.3, 0.4);
		}));
		steps.add(step(800, () -> {
			save(view.getContent(), "over-forecast");
			db.close();
			Platform.exit();
		}));
		SequentialTransition sequence = new SequentialTransition();
		sequence.getChildren().addAll(steps);
		sequence.play();
	}

	/**
	 * Places one drawing of each kind, each from the menu, at fractions of the
	 * width and the height of the pane.
	 */
	private void drawAll() {
		activate("Drawings", "Vertical line");
		click(0.12, 0.5);
		activate("Drawings", "Horizontal line");
		click(0.5, 0.2);
		activate("Drawings", "Horizontal line from bar");
		click(0.55, 0.45);
		activate("Drawings", "Vertical segment");
		press(0.22, 0.3);
		dragTo(0.225, 0.7);
		release(0.225, 0.7);
		activate("Drawings", "Horizontal segment");
		press(0.3, 0.8);
		dragTo(0.5, 0.83);
		release(0.5, 0.83);
		activate("Drawings", "Trend line");
		press(0.05, 0.9);
		dragTo(0.7, 0.3);
		release(0.7, 0.3);
		activate("Drawings", "Vertical rule");
		press(0.8, 0.25);
		dragTo(0.805, 0.65);
		release(0.805, 0.65);
		activate("Drawings", "Horizontal rule");
		press(0.3, 0.1);
		dragTo(0.6, 0.11);
		release(0.6, 0.11);
		activate("Drawings", "Rectangle");
		press(0.6, 0.6);
		dragTo(0.72, 0.8);
		release(0.72, 0.8);
		hover(0.66, 0.7);
		hover(0.72, 0.7);
	}

	/**
	 * @param millis The pause before the action, in milliseconds.
	 * @param action The action.
	 * @return The step.
	 */
	private static PauseTransition step(double millis, Runnable action) {
		PauseTransition pause = new PauseTransition(javafx.util.Duration.millis(millis));
		EventHandler<ActionEvent> run = event -> action.run();
		pause.setOnFinished(run);
		return pause;
	}

	/**
	 * Opens the menu of the chart and fires an item: one of a sub-menu, or one
	 * of the menu itself if the sub-menu is null.
	 *
	 * @param menuText The text of the sub-menu, or null.
	 * @param itemText The text of the item.
	 */
	private void activate(String menuText, String itemText) {
		MenuItem item = findItem(menuText, itemText);
		item.fire();
	}

	/**
	 * Opens the menu of the chart and finds an item, closing the menu.
	 *
	 * @param menuText The text of the sub-menu, or null.
	 * @param itemText The text of the item.
	 * @return The item.
	 * @throws IllegalStateException If the item is not found.
	 */
	private MenuItem findItem(String menuText, String itemText) {
		Pane pane = pane();
		Point2D center = pane.localToScene(pane.getWidth() / 2, pane.getHeight() / 2);
		ContextMenuEvent request = new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, center.getX(),
				center.getY(), -2000, -2000, false, null);
		Event.fireEvent(pane, request);
		MenuItem found = null;
		List<Window> windows = new ArrayList<>(Window.getWindows());
		for (Window window : windows) {
			if (window instanceof ContextMenu menu) {
				for (MenuItem item : menu.getItems()) {
					if (menuText == null && itemText.equals(item.getText())) {
						found = item;
					}
					if (menuText != null && item instanceof Menu sub && menuText.equals(sub.getText())) {
						for (MenuItem subItem : sub.getItems()) {
							if (itemText.equals(subItem.getText())) {
								found = subItem;
							}
						}
					}
				}
				menu.hide();
			}
		}
		if (found == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("No item ");
			msg.append(itemText);
			throw new IllegalStateException(msg.toString());
		}
		return found;
	}

	/**
	 * Opens the dialog of the objects of the chart, out of the animation: a
	 * modal dialog can not wait in it.
	 */
	private void openObjects() {
		MenuItem item = findItem(null, "Chart objects");
		Runnable open = () -> item.fire();
		Platform.runLater(open);
	}

	/**
	 * Opens the dialog of the forecast, out of the animation.
	 */
	private void openForecast() {
		MenuItem item = findItem("Tools", "Forecast...");
		Runnable open = () -> item.fire();
		Platform.runLater(open);
	}

	/**
	 * @return The pane of the dialog shown over the main window.
	 */
	private DialogPane findDialog() {
		for (Window window : Window.getWindows()) {
			if (window != stage && window.isShowing() && window.getScene().getRoot() instanceof DialogPane pane) {
				return pane;
			}
		}
		throw new IllegalStateException("No dialog shown");
	}

	/**
	 * @return The pane of the chart, the first cell of the grid under the
	 *         toolbar.
	 */
	private Pane pane() {
		BorderPane content = (BorderPane) view.getContent();
		GridPane grid = (GridPane) content.getCenter();
		Pane pane = (Pane) grid.getChildren().get(0);
		return pane;
	}

	/**
	 * Clicks the pane, a press and a release without moving.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void click(double fx, double fy) {
		press(fx, fy);
		release(fx, fy);
	}

	/**
	 * Presses the primary button on the pane.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void press(double fx, double fy) {
		fire(MouseEvent.MOUSE_PRESSED, fx, fy, true);
	}

	/**
	 * Drags the mouse with the primary button down.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void dragTo(double fx, double fy) {
		fire(MouseEvent.MOUSE_DRAGGED, fx, fy, true);
	}

	/**
	 * Releases the primary button.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void release(double fx, double fy) {
		fire(MouseEvent.MOUSE_RELEASED, fx, fy, false);
	}

	/**
	 * Pans the chart with a drag at mid height, no tool active.
	 *
	 * @param from The x coordinate where the drag starts, a fraction of the
	 *             width.
	 * @param to   The x coordinate where it ends.
	 */
	private void pan(double from, double to) {
		press(from, 0.5);
		dragTo(to, 0.5);
		release(to, 0.5);
	}

	/**
	 * Presses Esc on the pane.
	 */
	private void escape() {
		Pane pane = pane();
		KeyEvent event = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
		Event.fireEvent(pane, event);
	}

	/**
	 * Double-clicks the pane, out of the animation: the dialog it opens is
	 * modal and can not wait in it.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void doubleClick(double fx, double fy) {
		Runnable clicks = () -> {
			press(fx, fy);
			release(fx, fy);
			Pane pane = pane();
			Point2D point = pane.localToScene(pane.getWidth() * fx, pane.getHeight() * fy);
			MouseEvent event = new MouseEvent(MouseEvent.MOUSE_CLICKED, point.getX(), point.getY(), 0, 0,
					MouseButton.PRIMARY, 2, false, false, false, false, false, false, false, false, false, true, null);
			Event.fireEvent(pane, event);
		};
		Platform.runLater(clicks);
	}

	/**
	 * Presses Del on the pane.
	 */
	private void delete() {
		Pane pane = pane();
		KeyEvent event = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false);
		Event.fireEvent(pane, event);
	}

	/**
	 * Moves the mouse over the pane, no button down, and prints the cursor.
	 *
	 * @param fx The x coordinate, a fraction of the width of the pane.
	 * @param fy The y coordinate, a fraction of the height of the pane.
	 */
	private void hover(double fx, double fy) {
		fire(MouseEvent.MOUSE_MOVED, fx, fy, false);
		StringBuilder text = new StringBuilder();
		text.append("cursor at ");
		text.append(fx);
		text.append(", ");
		text.append(fy);
		text.append(": ");
		text.append(pane().getCursor());
		System.out.println(text);
	}

	/**
	 * Fires a mouse event of the primary button at a point of the pane.
	 *
	 * @param type The type of the event.
	 * @param fx   The x coordinate, a fraction of the width of the pane.
	 * @param fy   The y coordinate, a fraction of the height of the pane.
	 * @param down Whether the button is down.
	 */
	private void fire(javafx.event.EventType<MouseEvent> type, double fx, double fy, boolean down) {
		Pane pane = pane();
		double x = pane.getWidth() * fx;
		double y = pane.getHeight() * fy;
		Point2D point = pane.localToScene(x, y);
		MouseEvent event = new MouseEvent(type, point.getX(), point.getY(), 0, 0, MouseButton.PRIMARY, 1, false, false,
				false, false, down, false, false, false, false, false, null);
		Event.fireEvent(pane, event);
	}

	/**
	 * Saves the image of a node and prints the hint of the toolbar.
	 *
	 * @param node The node.
	 * @param name The name of the step, added to the file.
	 */
	private void save(Node node, String name) {
		StringBuilder suffix = new StringBuilder();
		suffix.append("-");
		suffix.append(name);
		suffix.append(".png");
		String file = path.replace(".png", suffix.toString());
		try {
			write(node, new File(file));
		} catch (IOException exc) {
			exc.printStackTrace();
		}
		BorderPane content = (BorderPane) view.getContent();
		HBox toolbar = (HBox) content.getTop();
		String hint = "";
		for (Node child : toolbar.getChildren()) {
			if (child instanceof Label label && label.isVisible()) {
				hint = label.getText();
			}
		}
		StringBuilder text = new StringBuilder();
		text.append(name);
		text.append(": hint \"");
		text.append(hint);
		text.append("\"");
		System.out.println(text);
	}

	/**
	 * Writes the image of a node, scaled by the render scale of its window.
	 *
	 * @param node The node.
	 * @param file The file.
	 * @throws IOException If the file can not be written.
	 */
	private static void write(Node node, File file) throws IOException {
		Window owner = node.getScene().getWindow();
		double scaleX = owner.getRenderScaleX();
		double scaleY = owner.getRenderScaleY();
		Transform scale = Transform.scale(scaleX, scaleY);
		SnapshotParameters parameters = new SnapshotParameters();
		parameters.setTransform(scale);
		WritableImage image = node.snapshot(parameters, null);
		int width = (int) image.getWidth();
		int height = (int) image.getHeight();
		int[] argb = new int[width * height];
		PixelReader reader = image.getPixelReader();
		WritablePixelFormat<IntBuffer> format = PixelFormat.getIntArgbInstance();
		reader.getPixels(0, 0, width, height, format, argb, 0, width);
		Images.writePNG(file, width, height, argb);
	}

	/**
	 * Entry point.
	 *
	 * @param args The file of the image.
	 */
	public static void main(String[] args) {
		launch(args);
	}
}
