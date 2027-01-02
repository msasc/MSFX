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

package test.claude.training;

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
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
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
import msfx.lib.trade.forecast.ForecastModel;
import msfx.lib.trade.ui.chart.ChartView;
import msfx.lib.trade.ui.chart.TimeAxisMode;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Shows the forecast on a chart of the local msfx database, out of the screen,
 * as a user does, and saves an image of each step to look at it: the dialog of
 * the forecast, chosen from the tools of the menu of the chart; a click on the
 * last bar and a pan into the space after it, where the forecast goes on; a
 * click on a bar of the test period; a click too close to the start, with its
 * hint; and the forecast zoomed out. The class path holds the root of the
 * training data with some model. Launched from the module path of JavaFX, with
 * the file of the image as argument: each step adds its name to it; optional, a
 * part of the name of the model to choose, the newest otherwise, and the
 * instrument and the time frame of the chart, of the test server, EURUSD H01
 * otherwise, of the series of the model or not.
 *
 * @author Miquel Sas
 */
public class TestForecastImage extends Application {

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
	 * A part of the name of the model to choose, or null for the newest.
	 */
	private String modelName;

	/**
	 * Opens the chart out of the screen and goes through the steps.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		List<String> arguments = getParameters().getRaw();
		path = arguments.get(0);
		modelName = arguments.size() > 1 ? arguments.get(1) : null;
		String instrumentId = arguments.size() > 2 ? arguments.get(2) : "EURUSD";
		String timeFrameId = arguments.size() > 3 ? arguments.get(3) : "H01";
		db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		QuotesBarSource source;
		try {
			source = new QuotesBarSource(db, "TD", instrumentId, timeFrameId);
		} catch (SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		ModelCatalog catalog = new ModelCatalog();
		StringBuilder title = new StringBuilder();
		title.append("TD ");
		title.append(instrumentId);
		title.append(" ");
		title.append(timeFrameId);

		Desktop desktop = new Desktop(stage, 1200, 700);
		view = new ChartView(desktop, title.toString(), source, TimeAxisMode.BAR_SLOTS, catalog);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		// The steps on the chart start once the forecast is installed: opening the
		// model the first time blocks for a few seconds, loading ONNX Runtime.
		List<PauseTransition> steps = new ArrayList<>();
		steps.add(step(500, () -> clickAt(pane().getWidth() * 0.98 - 3)));
		steps.add(step(1000, () -> {
			save(view.getContent(), "last-bar");
			drag(pane().getWidth() * 0.8, pane().getWidth() * 0.45);
		}));
		steps.add(step(1000, () -> {
			save(view.getContent(), "future");
			scrollTo(0.93);
		}));
		steps.add(step(1000, () -> clickAt(pane().getWidth() * 0.4)));
		steps.add(step(1000, () -> {
			save(view.getContent(), "test-period");
			scrollTo(0);
		}));
		steps.add(step(1000, () -> clickAt(pane().getWidth() * 0.1)));
		steps.add(step(1000, () -> {
			save(view.getContent(), "too-early");
			scrollTo(1);
			for (int i = 0; i < 60; i++) {
				zoom(-1);
			}
		}));
		steps.add(step(1500, () -> {
			save(view.getContent(), "zoomed-out");
			db.close();
			Platform.exit();
		}));
		SequentialTransition sequence = new SequentialTransition();
		sequence.getChildren().addAll(steps);
		PauseTransition opening = step(1500, () -> openForecast(stage, sequence));
		opening.play();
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
	 * Opens the menu of the chart and chooses Tools, Forecast: the dialog is
	 * saved and accepted with the newest model while it waits; once the forecast
	 * is installed, the next steps start.
	 *
	 * @param stage The main window.
	 * @param next  The next steps.
	 */
	private void openForecast(Stage stage, SequentialTransition next) {
		Pane pane = pane();
		Point2D center = pane.localToScene(pane.getWidth() / 2, pane.getHeight() / 2);
		ContextMenuEvent request = new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, center.getX(),
				center.getY(), -2000, -2000, false, null);
		Event.fireEvent(pane, request);
		MenuItem forecast = null;
		List<Window> windows = new ArrayList<>(Window.getWindows());
		for (Window window : windows) {
			if (window instanceof ContextMenu menu) {
				for (MenuItem item : menu.getItems()) {
					if (item instanceof Menu tools) {
						for (MenuItem tool : tools.getItems()) {
							if (tool.getText().startsWith("Forecast")) {
								forecast = tool;
							}
						}
					}
				}
				menu.hide();
			}
		}
		PauseTransition shown = step(1200, () -> {
			DialogPane dialog = findDialog(stage);
			if (modelName != null) {
				chooseModel(dialog);
			}
			save(dialog, "dialog");
			// Out of the animation, as a press of the mouse.
			Button ok = (Button) dialog.lookupButton(ButtonType.OK);
			Runnable accept = () -> ok.fire();
			Platform.runLater(accept);
		});
		shown.play();
		// Out of the animation of the step: a modal dialog can not wait in it.
		MenuItem item = forecast;
		Runnable choose = () -> {
			item.fire();
			next.play();
		};
		Platform.runLater(choose);
	}

	/**
	 * Chooses in the drop-down of the dialog the first model whose name holds the
	 * part given.
	 *
	 * @param dialog The pane of the dialog of the forecast.
	 */
	private void chooseModel(DialogPane dialog) {
		@SuppressWarnings("unchecked")
		ComboBox<ForecastModel> combo = (ComboBox<ForecastModel>) dialog.lookup(".combo-box");
		for (ForecastModel model : combo.getItems()) {
			if (model.name().contains(modelName)) {
				combo.setValue(model);
				return;
			}
		}
		StringBuilder msg = new StringBuilder();
		msg.append("No model named like ");
		msg.append(modelName);
		throw new IllegalStateException(msg.toString());
	}

	/**
	 * @param stage The main window.
	 * @return The pane of the dialog shown over it.
	 */
	private static DialogPane findDialog(Stage stage) {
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
	 * Clicks the pane, a press and a release without moving, and prints the hint
	 * of the toolbar.
	 *
	 * @param x The x coordinate in the pane.
	 */
	private void clickAt(double x) {
		Pane pane = pane();
		double y = pane.getHeight() / 2;
		Event.fireEvent(pane, mouse(MouseEvent.MOUSE_PRESSED, pane, x, y, true));
		Event.fireEvent(pane, mouse(MouseEvent.MOUSE_RELEASED, pane, x, y, false));
	}

	/**
	 * Drags on the pane, a pan.
	 *
	 * @param from The x coordinate where the drag starts, in the pane.
	 * @param to   The x coordinate where it ends.
	 */
	private void drag(double from, double to) {
		Pane pane = pane();
		double y = pane.getHeight() / 2;
		Event.fireEvent(pane, mouse(MouseEvent.MOUSE_PRESSED, pane, from, y, true));
		Event.fireEvent(pane, mouse(MouseEvent.MOUSE_DRAGGED, pane, to, y, true));
		Event.fireEvent(pane, mouse(MouseEvent.MOUSE_RELEASED, pane, to, y, false));
	}

	/**
	 * Zooms one notch of the wheel at the middle of the pane.
	 *
	 * @param notch One to zoom in, minus one to zoom out.
	 */
	private void zoom(int notch) {
		Pane pane = pane();
		Point2D point = pane.localToScene(pane.getWidth() / 2, pane.getHeight() / 2);
		ScrollEvent event = new ScrollEvent(ScrollEvent.SCROLL, point.getX(), point.getY(), 0, 0, false, false, false,
				false, false, false, 0, 40 * notch, 0, 40 * notch, ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
				ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
		Event.fireEvent(pane, event);
	}

	/**
	 * Moves the scroll bar of the toolbar.
	 *
	 * @param position The position, from 0, the start of the series, to 1.
	 */
	private void scrollTo(double position) {
		BorderPane content = (BorderPane) view.getContent();
		HBox toolbar = (HBox) content.getTop();
		for (Node node : toolbar.getChildren()) {
			if (node instanceof ScrollBar scroll) {
				scroll.setValue(position);
			}
		}
	}

	/**
	 * Creates a mouse event of the primary button at a point of the pane.
	 *
	 * @param type The type of the event.
	 * @param pane The pane.
	 * @param x    The x coordinate in the pane.
	 * @param y    The y coordinate in the pane.
	 * @param down Whether the button is down.
	 * @return The event, in the coordinates of the scene.
	 */
	private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, Pane pane, double x, double y,
			boolean down) {
		Point2D point = pane.localToScene(x, y);
		MouseEvent event = new MouseEvent(type, point.getX(), point.getY(), 0, 0, MouseButton.PRIMARY, 1, false, false,
				false, false, down, false, false, false, false, false, null);
		return event;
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
