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
import java.util.List;

import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;
import msfx.lib.util.Images;

/**
 * Renders the view of an execution in a window out of the screen, in the docks
 * of a desktop as in TRXApp, and saves an image of each state to look at it:
 * ready, running, stopped, and a second execution, indeterminate, that fails.
 * The buttons are pressed as a user does, and the state of the buttons and the
 * console is printed at each step. While the second one runs, its console is
 * scrolled up, where it must stay, and then back to the end, which it must
 * follow again. Launched from the module path of JavaFX,
 * with the file of the image as argument: each state adds its name to it.
 *
 * @author Miquel Sas
 */
public class TestExecutionImage extends Application {

	/**
	 * A task of steps that writes a line per step, and optionally fails.
	 */
	private static final class StepsTask extends Task {
		/**
		 * The number of steps.
		 */
		private final int steps;
		/**
		 * The step at which the task fails, or -1 not to fail.
		 */
		private final int failAt;

		/**
		 * Creates the task.
		 *
		 * @param indeterminate True if the task does not count its steps.
		 * @param steps         The number of steps, of 30 ms each.
		 * @param failAt        The step at which the task fails, or -1.
		 */
		private StepsTask(boolean indeterminate, int steps, int failAt) {
			super(indeterminate);
			this.steps = steps;
			this.failAt = failAt;
		}

		/**
		 * @return The number of steps.
		 */
		@Override
		protected long calculateTotalWork() throws Exception {
			return steps;
		}

		/**
		 * Works in steps, writing each one, stopping on a cancel request or failing
		 * at its step.
		 */
		@Override
		public void execute() throws Exception {
			for (int step = 1; step <= steps; step++) {
				if (shouldCancel()) {
					notifyConsole("Stopped by the user");
					setCancelled();
					return;
				}
				if (step == failAt) {
					throw new IllegalStateException("Failed on purpose");
				}
				Thread.sleep(30);
				StringBuilder line = new StringBuilder();
				line.append("Step ");
				line.append(String.format("%4d", step));
				line.append(" of ");
				line.append(steps);
				line.append("   loss ");
				line.append(String.format("%.5f", 1.0 / step));
				notifyConsole(line.toString());
				StringBuilder message = new StringBuilder();
				message.append("Step ");
				message.append(step);
				message.append(", a long message that describes in detail the work being done,");
				message.append(" as a real process does with the names of its files or tables");
				notifyMessage(message.toString());
				if (!isIndeterminate()) {
					notifyStep();
				}
			}
		}
	}

	/**
	 * The pool of the executions.
	 */
	private final TaskPool pool = new TaskPool("TEST-VIEW", 2);

	/**
	 * Shows the view out of the screen and goes through its states.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 900, 520);
		DockManager docks = desktop.getDocks();
		ExecutionView first = createView(desktop, "Determinate task", false, 100, -1);
		docks.addView(first);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		String path = getParameters().getRaw().get(0);
		ExecutionView[] second = new ExecutionView[1];

		PauseTransition ready = new PauseTransition(javafx.util.Duration.millis(800));
		EventHandler<ActionEvent> pressStart = event -> {
			save(first, path, "ready");
			button(first, 1).fire();
		};
		ready.setOnFinished(pressStart);
		PauseTransition running = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> pressStop = event -> {
			save(first, path, "running");
			button(first, 2).fire();
		};
		running.setOnFinished(pressStop);
		PauseTransition stopped = new PauseTransition(javafx.util.Duration.millis(800));
		EventHandler<ActionEvent> pressClose = event -> {
			save(first, path, "stopped");
			button(first, 3).fire();
			ExecutionView failing = createView(desktop, "Indeterminate task that fails", true, 100, 70);
			docks.addView(failing);
			second[0] = failing;
			button(failing, 1).fire();
		};
		stopped.setOnFinished(pressClose);
		PauseTransition following = new PauseTransition(javafx.util.Duration.millis(1200));
		EventHandler<ActionEvent> scrollUp = event -> {
			ListView<?> console = console(second[0]);
			console.scrollTo(0);
		};
		following.setOnFinished(scrollUp);
		PauseTransition scrolledUp = new PauseTransition(javafx.util.Duration.millis(700));
		EventHandler<ActionEvent> scrollDown = event -> {
			ListView<?> console = console(second[0]);
			int firstShown = firstVisible(console);
			StringBuilder text = new StringBuilder();
			text.append("Scrolled up while running, first line shown ");
			text.append(firstShown);
			text.append(" of ");
			text.append(console.getItems().size());
			System.out.println(text);
			int last = console.getItems().size() - 1;
			console.scrollTo(last);
		};
		scrolledUp.setOnFinished(scrollDown);
		PauseTransition failed = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> end = event -> {
			save(second[0], path, "failed");
			Node closed = first.getContent();
			StringBuilder text = new StringBuilder();
			text.append("First view closed: ");
			text.append(closed.getScene() == null);
			System.out.println(text);
			pool.shutdown();
			Platform.exit();
		};
		failed.setOnFinished(end);
		SequentialTransition steps = new SequentialTransition(ready, running, stopped, following, scrolledUp, failed);
		steps.play();
	}

	/**
	 * Creates the view of an execution of a single task.
	 *
	 * @param desktop       The desktop.
	 * @param title         The title of the execution.
	 * @param indeterminate True if the task does not count its steps.
	 * @param steps         The number of steps.
	 * @param failAt        The step at which the task fails, or -1.
	 * @return The view.
	 */
	private ExecutionView createView(Desktop desktop, String title, boolean indeterminate, int steps, int failAt) {
		Task task = new StepsTask(indeterminate, steps, failAt);
		TaskGroup group = new TaskGroup("TEST_VIEW", title, List.of(task));
		ExecutionView view = new ExecutionView(desktop, pool, group);
		return view;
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
	 * @param view The view.
	 * @return The console of the view.
	 */
	private static ListView<?> console(ExecutionView view) {
		BorderPane content = (BorderPane) view.getContent();
		ListView<?> console = (ListView<?>) content.getCenter();
		return console;
	}

	/**
	 * @param console The console.
	 * @return The index of the first line shown, -1 if none.
	 */
	private static int firstVisible(ListView<?> console) {
		VirtualFlow<?> flow = (VirtualFlow<?>) console.lookup(".virtual-flow");
		IndexedCell<?> cell = flow.getFirstVisibleCell();
		if (cell == null) {
			return -1;
		}
		return cell.getIndex();
	}

	/**
	 * Saves the image of a view and prints the state of its buttons and console.
	 *
	 * @param view  The view.
	 * @param path  The file of the image, to which the state adds its name.
	 * @param state The name of the state.
	 */
	private static void save(ExecutionView view, String path, String state) {
		StringBuilder suffix = new StringBuilder();
		suffix.append("-");
		suffix.append(state);
		suffix.append(".png");
		String file = path.replace(".png", suffix.toString());
		try {
			write(view.getContent(), new File(file));
		} catch (IOException exc) {
			exc.printStackTrace();
		}
		ListView<?> console = console(view);
		StringBuilder text = new StringBuilder();
		text.append(state);
		text.append(": start ");
		text.append(enabled(button(view, 1)));
		text.append(", stop ");
		text.append(enabled(button(view, 2)));
		text.append(", close ");
		text.append(enabled(button(view, 3)));
		text.append(", console lines ");
		text.append(console.getItems().size());
		text.append(", first shown ");
		text.append(firstVisible(console));
		System.out.println(text);
	}

	/**
	 * @param button A button.
	 * @return "on" if the button is enabled, "off" otherwise.
	 */
	private static String enabled(Button button) {
		return button.isDisabled() ? "off" : "on";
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
