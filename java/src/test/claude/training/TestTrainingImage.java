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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
import msfx.app.trx.TRXTexts;
import msfx.app.trx.training.PythonLauncher;
import msfx.app.trx.training.TaskTrainModel;
import msfx.app.trx.training.TrainingAverage;
import msfx.app.trx.training.TrainingDialog;
import msfx.lib.app.Session;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;
import msfx.lib.util.Images;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * Trains from the views of TRX, out of the screen, as a user does, and saves an
 * image of each step to look at it. The class path holds the Python module and
 * a root of training data with a dataset, of any scheme.
 * <ol>
 * <li>The dialog of the run of the first dataset, of prices, with the average
 * and the settings proposed; another period, which the bars back follow; too
 * few bars back for the average, and the problem the validation tells; the
 * period proposed again, with its bars back, and OK.</li>
 * <li>Three runs of the average and the settings validated, with the seeds 0, 1
 * and 2, in a pool of two: the first runs to its end, the second is stopped
 * after some seconds, the third waits for a free place and is stopped while it
 * waits.</li>
 * </ol>
 * The outcome of each run and the files of its folder are printed. Launched
 * from the module path of JavaFX, with the file of the image as argument: each
 * step adds its name to it.
 *
 * @author Miquel Sas
 */
public class TestTrainingImage extends Application {

	/**
	 * The pool of the runs, two at a time as in TRX.
	 */
	private final TaskPool pool = new TaskPool("TEST-TRAINING", 2);
	/**
	 * The file of the images.
	 */
	private String path;
	/**
	 * The views of the runs.
	 */
	private final List<ExecutionView> views = new ArrayList<>();
	/**
	 * The tasks of the runs.
	 */
	private final List<TaskTrainModel> tasks = new ArrayList<>();

	/**
	 * Shows the dialog and then the runs out of the screen.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 1000, 560);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();
		path = getParameters().getRaw().get(0);

		PythonLauncher launcher;
		List<TrainingDialog.Dataset> datasets;
		try {
			launcher = new PythonLauncher();
			JSONArray listed = launcher.readDatasets();
			datasets = TrainingDialog.readDatasets(listed);
		} catch (IOException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		for (TrainingDialog.Dataset dataset : datasets) {
			StringBuilder text = new StringBuilder();
			text.append("Dataset ");
			text.append(dataset.name());
			text.append(" (");
			text.append(dataset.kind());
			text.append("), scheme ");
			text.append(dataset.scheme());
			text.append(", settings ");
			text.append(dataset.settings().size());
			System.out.println(text);
		}

		// The steps in the dialog run while it waits, in its own loop.
		String[] period = new String[1];
		PauseTransition shown = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> tooShort = event -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "dialog");
			TextField periodField = field(pane, 0);
			TextField barsBack = field(pane, 2);
			period[0] = periodField.getText();
			periodField.setText("89");
			saveNode(pane, "dialog-period");
			barsBack.setText("3");
			Button ok = (Button) pane.lookupButton(ButtonType.OK);
			ok.fire();
		};
		shown.setOnFinished(tooShort);
		PauseTransition validated = new PauseTransition(javafx.util.Duration.millis(8000));
		EventHandler<ActionEvent> restore = event -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "dialog-problem");
			TextField periodField = field(pane, 0);
			periodField.setText(period[0]);
			Button ok = (Button) pane.lookupButton(ButtonType.OK);
			ok.fire();
		};
		validated.setOnFinished(restore);
		javafx.animation.SequentialTransition dialogSteps = new javafx.animation.SequentialTransition(shown,
				validated);
		dialogSteps.play();
		TrainingDialog.Choice choice = TrainingDialog.ask(stage, launcher, datasets, null);
		if (choice == null) {
			System.out.println("The dialog gave no run");
			Platform.exit();
			return;
		}
		StringBuilder chosen = new StringBuilder();
		chosen.append("Run prepared: ");
		chosen.append(choice.dataset().name());
		TrainingAverage average = choice.average();
		JSONObject averageJSON = (average != null ? average.toJSON() : null);
		chosen.append(", average ");
		chosen.append(average);
		chosen.append(", work ");
		chosen.append(choice.work());
		chosen.append(", settings ");
		chosen.append(choice.settings());
		System.out.println(chosen);

		DockManager docks = desktop.getDocks();
		String waiting = session.getString(TRXTexts.Training.RUN_WAITING);
		for (int seed = 0; seed < 3; seed++) {
			JSONObject settings = JSONObject.parse(choice.settings().toString());
			settings.put("seed", seed);
			TrainingDialog.Dataset dataset = choice.dataset();
			TaskTrainModel task = new TaskTrainModel(launcher, dataset.kind(), dataset.name(), averageJSON,
					settings, choice.work());
			StringBuilder title = new StringBuilder();
			title.append("Training seed ");
			title.append(seed);
			List<Task> group = List.of(task);
			TaskGroup taskGroup = new TaskGroup("TEST_TRAINING", title.toString(), group);
			taskGroup.setCountingMessage(waiting);
			ExecutionView view = new ExecutionView(desktop, pool, taskGroup);
			docks.addView(view);
			tasks.add(task);
			views.add(view);
		}
		for (ExecutionView view : views) {
			button(view, 1).fire();
		}

		PauseTransition running = new PauseTransition(javafx.util.Duration.millis(12000));
		EventHandler<ActionEvent> stopSome = event -> {
			saveView(views.get(2), "waiting");
			button(views.get(2), 2).fire();
			saveView(views.get(1), "running");
			button(views.get(1), 2).fire();
			followToEnd();
		};
		running.setOnFinished(stopSome);
		running.play();
	}

	/**
	 * Checks every second whether the runs have ended, and then saves their
	 * images, prints their outcome and ends.
	 */
	private void followToEnd() {
		Timeline timeline = new Timeline();
		EventHandler<ActionEvent> check = event -> {
			boolean ended = true;
			for (Task task : tasks) {
				if (!task.hasTerminated()) {
					ended = false;
				}
			}
			if (!ended) {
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
	 * Saves the images of the runs ended, prints their outcome and the files of
	 * their folders, and ends.
	 */
	private void report() {
		saveView(views.get(0), "ended");
		saveView(views.get(1), "stopped");
		for (int i = 0; i < tasks.size(); i++) {
			TaskTrainModel task = tasks.get(i);
			StringBuilder text = new StringBuilder();
			text.append("Run ");
			text.append(i);
			text.append(": ");
			if (task.hasSucceeded()) {
				text.append("SUCCEEDED");
			} else if (task.wasCancelled()) {
				text.append("CANCELLED");
			} else {
				text.append("FAILED ");
				text.append(task.getException());
			}
			text.append(", folder ");
			String folder = task.getRunFolder();
			text.append(folder);
			if (folder != null) {
				String[] files = new File(folder).list();
				text.append(", files ");
				text.append(files == null ? "none" : Set.of(files).toString());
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
	 * @param pane  The pane of the dialog.
	 * @param index The index of the field: for a dataset of prices 0 the period,
	 *              1 the smoothing and 2 the bars back.
	 * @return The field.
	 */
	private static TextField field(DialogPane pane, int index) {
		List<Node> fields = new ArrayList<>(pane.lookupAll(".text-field"));
		TextField field = (TextField) fields.get(index);
		return field;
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
