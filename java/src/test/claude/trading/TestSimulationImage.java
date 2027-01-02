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
package test.claude.trading;

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.app.trx.trading.PriceDataset;
import msfx.app.trx.trading.SimulationDialog;
import msfx.app.trx.trading.TaskSimulateRules;
import msfx.app.trx.trading.TradingParameters;
import msfx.app.trx.training.PythonLauncher;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;
import msfx.lib.util.Images;
import msfx.lib.util.json.JSONArray;

/**
 * Simulates the trading rules from the views of TRX, out of the screen, as a
 * user does, and saves an image of each step to look at it. The class path holds
 * the Python module and the root of the training data; the trading parameters
 * come from the local msfx database (see {@link RunTradingParameters}).
 * <ol>
 * <li>The dialog as it opens; a dataset whose instrument has no costs; a stop
 * loss that is not valid, and its problem; the values proposed again, and
 * OK.</li>
 * <li>Two simulations, one after the other in a pool of one: the first is stopped
 * after some seconds, the second runs to its end.</li>
 * </ol>
 * The outcome of each one and the files of its folder are printed. Launched from
 * the module path of JavaFX, with the file of the image as argument: each step
 * adds its name to it. With "dialog" as the second argument it ends after the
 * dialog, with a dataset and costs written here: it needs neither the database
 * nor Python, and leaves no runs.
 *
 * @author Miquel Sas
 */
public class TestSimulationImage extends Application {

	/**
	 * A dataset whose instrument has no costs, added to those listed.
	 */
	private static final PriceDataset WITHOUT_COSTS = new PriceDataset("TD-NOCOSTS-H01",
			"NOCOSTS H01 of TD, 1,000 bars", "TD", "NOCOSTS");

	/**
	 * A dataset whose instrument has costs, for the dialog alone.
	 */
	private static final PriceDataset WITH_COSTS = new PriceDataset("TD-EURUSD-H01", "EURUSD H01 of TD, 147,487 bars",
			"TD", "EURUSD");
	/**
	 * Its costs.
	 */
	private static final TradingParameters COSTS = new TradingParameters("TD", "EURUSD", 0.5, 0.5, 0.5, 0.5, 0.35,
			0.0001);

	/**
	 * The pool of the simulations, one at a time as in TRX.
	 */
	private final TaskPool pool = new TaskPool("TEST-SIMULATION", 1);
	/**
	 * The file of the images.
	 */
	private String path;
	/**
	 * The tasks of the simulations.
	 */
	private TaskSimulateRules[] tasks;
	/**
	 * The views of the simulations.
	 */
	private ExecutionView[] views;

	/**
	 * Shows the dialog and then the simulations out of the screen.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 1000, 640);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();
		List<String> arguments = getParameters().getRaw();
		path = arguments.get(0);
		if (arguments.size() > 1 && arguments.get(1).equals("dialog")) {
			List<PriceDataset> shownDatasets = List.of(WITH_COSTS, WITHOUT_COSTS);
			SimulationDialog.Choice chosen = askWithSteps(stage, shownDatasets, List.of(COSTS));
			System.out.println(chosen);
			pool.shutdown();
			Platform.exit();
			return;
		}

		PythonLauncher launcher;
		List<PriceDataset> datasets;
		List<TradingParameters> parameters;
		try {
			DBEngine db = RunTradingParameters.createEngine();
			parameters = TradingParameters.readAll(db);
			db.close();
			launcher = new PythonLauncher();
			JSONArray listed = launcher.readDatasets();
			datasets = PriceDataset.readAll(listed);
		} catch (IOException | SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		datasets.add(WITHOUT_COSTS);

		SimulationDialog.Choice choice = askWithSteps(stage, datasets, parameters);
		System.out.println(choice);
		if (choice == null) {
			Platform.exit();
			return;
		}

		DockManager docks = desktop.getDocks();
		tasks = new TaskSimulateRules[2];
		views = new ExecutionView[2];
		for (int i = 0; i < 2; i++) {
			tasks[i] = new TaskSimulateRules(launcher, choice);
			StringBuilder title = new StringBuilder();
			title.append("Simulation ");
			title.append(i);
			List<Task> group = List.of(tasks[i]);
			TaskGroup taskGroup = new TaskGroup("TEST_SIMULATION", title.toString(), group);
			views[i] = new ExecutionView(desktop, pool, taskGroup);
			docks.addView(views[i]);
		}
		button(views[0], 1).fire();
		button(views[1], 1).fire();
		PauseTransition running = new PauseTransition(javafx.util.Duration.millis(5000));
		EventHandler<ActionEvent> stopFirst = event -> {
			saveView(views[0], "running");
			button(views[0], 2).fire();
			followToEnd();
		};
		running.setOnFinished(stopFirst);
		running.play();
	}

	/**
	 * Shows the dialog and goes through its steps, which run while it waits, in its
	 * own loop.
	 *
	 * @param stage      The main window.
	 * @param datasets   The datasets.
	 * @param parameters The costs.
	 * @return The simulation chosen, or null.
	 */
	private SimulationDialog.Choice askWithSteps(Stage stage, List<PriceDataset> datasets,
			List<TradingParameters> parameters) {
		PauseTransition shown = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> steps = event -> runDialogSteps(stage);
		shown.setOnFinished(steps);
		shown.play();
		SimulationDialog.Choice choice = SimulationDialog.ask(stage, datasets, parameters, null);
		return choice;
	}

	/**
	 * Goes through the steps of the dialog, saving an image of each one, and
	 * accepts it.
	 *
	 * @param stage The main window.
	 */
	private void runDialogSteps(Stage stage) {
		DialogPane pane = findDialog(stage);
		saveNode(pane, "dialog");
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		@SuppressWarnings("unchecked")
		ComboBox<PriceDataset> combo = (ComboBox<PriceDataset>) pane.lookup(".combo-box");
		PriceDataset first = combo.getValue();
		combo.setValue(WITHOUT_COSTS);
		saveNode(pane, "dialog-no-costs");
		System.out.println("OK disabled without costs: ".concat(String.valueOf(ok.isDisabled())));
		combo.setValue(first);
		TextField stopLoss = (TextField) pane.lookupAll(".text-field").iterator().next();
		String proposed = stopLoss.getText();
		stopLoss.setText("0");
		ok.fire();
		saveNode(pane, "dialog-problem");
		stopLoss.setText(proposed);
		ok.fire();
	}

	/**
	 * Checks every second whether the simulations have ended, and then saves
	 * their images, prints their outcome and ends.
	 */
	private void followToEnd() {
		Timeline timeline = new Timeline();
		EventHandler<ActionEvent> check = event -> {
			if (!tasks[0].hasTerminated() || !tasks[1].hasTerminated()) {
				return;
			}
			timeline.stop();
			PauseTransition settle = new PauseTransition(javafx.util.Duration.millis(800));
			EventHandler<ActionEvent> end = settled -> report();
			settle.setOnFinished(end);
			settle.play();
		};
		KeyFrame frame = new KeyFrame(javafx.util.Duration.seconds(1), check);
		timeline.getKeyFrames().add(frame);
		timeline.setCycleCount(Timeline.INDEFINITE);
		timeline.play();
	}

	/**
	 * Saves the images of the simulations ended, prints their outcome and the
	 * files of their folders, and ends.
	 */
	private void report() {
		saveView(views[0], "stopped");
		saveView(views[1], "ended");
		for (TaskSimulateRules task : tasks) {
			StringBuilder text = new StringBuilder();
			if (task.hasSucceeded()) {
				text.append("SUCCEEDED");
			} else if (task.wasCancelled()) {
				text.append("CANCELLED");
			} else {
				text.append("FAILED ");
				text.append(task.getException());
			}
			String folder = task.getRunFolder();
			text.append(", folder ");
			text.append(folder);
			if (folder != null) {
				String[] files = new File(folder).list();
				text.append(", files ");
				text.append(Arrays.toString(files));
			}
			System.out.println(text);
		}
		pool.shutdown();
		Platform.exit();
	}

	/**
	 * @param owner The main window.
	 * @return The pane of the dialog shown over it.
	 */
	private static DialogPane findDialog(Stage owner) {
		for (Window window : Window.getWindows()) {
			if (window != owner && window.isShowing()) {
				DialogPane pane = (DialogPane) window.getScene().getRoot();
				return pane;
			}
		}
		throw new IllegalStateException("No dialog shown");
	}

	/**
	 * Returns a button of the bar of a view: 1 Start, 2 Stop, 3 Close.
	 *
	 * @param view  The view.
	 * @param index The index in the bar, after the space.
	 * @return The button.
	 */
	private static Button button(ExecutionView view, int index) {
		BorderPane content = (BorderPane) view.getContent();
		HBox bar = (HBox) content.getBottom();
		Button button = (Button) bar.getChildren().get(index);
		return button;
	}

	/**
	 * Saves the image of a view, first selected in its dock so that it is laid
	 * out and shown.
	 *
	 * @param view The view.
	 * @param name The name of the step.
	 */
	private void saveView(ExecutionView view, String name) {
		Node content = view.getContent();
		Node parent = content.getParent();
		while (parent != null && !(parent instanceof TabPane)) {
			parent = parent.getParent();
		}
		if (parent instanceof TabPane tabs) {
			for (Tab tab : tabs.getTabs()) {
				if (tab.getContent() == content) {
					tabs.getSelectionModel().select(tab);
				}
			}
			tabs.applyCss();
			tabs.layout();
		}
		saveNode(content, name);
	}

	/**
	 * Saves the image of a node.
	 *
	 * @param node The node.
	 * @param name The name of the step, added to the file.
	 */
	private void saveNode(Node node, String name) {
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
