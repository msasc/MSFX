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
package test.claude.app;

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.app.trx.TRXApp;
import msfx.app.trx.TRXTexts;
import msfx.lib.app.Text;
import msfx.lib.ui.Action;
import msfx.lib.ui.menu.MenuOption;
import msfx.lib.util.Images;

/**
 * Starts TRX out of the screen, with its connection file, and launches the
 * options of its menu that open a dialog, each closed without accepting it. It
 * saves an image of the desktop and of each dialog, to look at them, and prints a
 * failure if an option opens none or reports an exception. Takes one argument, the
 * file of the image, whose name gets that of each option.
 *
 * @author Miquel Sas
 */
public class TestTRXImage extends Application {

	/**
	 * The time a dialog has to open, in milliseconds; that of the training waits
	 * for Python.
	 */
	private static final int WAIT = 2500;

	/**
	 * The file of the images.
	 */
	private String path;
	/**
	 * The main window.
	 */
	private Stage frame;
	/**
	 * The application.
	 */
	private TRXApp app;
	/**
	 * The options left.
	 */
	private final Deque<Text> options = new ArrayDeque<>();

	/**
	 * Starts the application and launches the first option.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		path = getParameters().getRaw().get(0);
		frame = stage;
		stage.setX(-3000);
		stage.setY(-3000);
		app = new TRXApp();
		app.start(stage);
		options.addAll(List.of(TRXTexts.Menu.SAMPLE_CHART, TRXTexts.Menu.GENERATE_FORECAST, TRXTexts.Menu.PLAY_IMAGES,
				TRXTexts.Menu.TRADE_IMAGES, TRXTexts.Menu.MONKEY, TRXTexts.Menu.TRAIN_MODEL));
		EventHandler<ActionEvent> ready = event -> {
			save("desktop", stage);
			Platform.runLater(() -> runNext());
		};
		runLater(ready);
	}

	/**
	 * Closes the session of the application.
	 */
	@Override
	public void stop() {
		app.stop();
	}

	/**
	 * Launches the next option. Its dialog waits for an answer: what looks at it and
	 * closes it runs meanwhile.
	 */
	private void runNext() {
		if (options.isEmpty()) {
			Platform.exit();
			return;
		}
		Text option = options.remove();
		TreeView<?> tree = (TreeView<?>) frame.getScene().lookup(".tree-view");
		Action action = find(tree.getRoot(), option);
		EventHandler<ActionEvent> look = event -> {
			closeDialog(option);
			Platform.runLater(() -> runNext());
		};
		runLater(look);
		action.execute();
	}

	/**
	 * Saves the image of the dialog open and closes it.
	 *
	 * @param option The option that opened it.
	 */
	private void closeDialog(Text option) {
		String name = option.key().substring(option.key().lastIndexOf('.') + 1);
		boolean opened = false;
		for (Window window : List.copyOf(Window.getWindows())) {
			if (window instanceof Stage dialog && dialog != frame) {
				// The dialog of an exception has the title of the main window.
				boolean failed = dialog.getTitle().equals(frame.getTitle());
				StringBuilder line = new StringBuilder();
				line.append(failed ? "FAIL, an exception: " : "");
				line.append(name);
				line.append(": ");
				line.append(dialog.getTitle());
				System.out.println(line);
				save(name, dialog);
				dialog.close();
				opened = true;
			}
		}
		if (!opened) {
			System.out.println("FAIL, no dialog: ".concat(name));
		}
	}

	/**
	 * @param item   An item of the menu.
	 * @param option The text of an option.
	 * @return The action of the option, in the item or below, or null.
	 */
	private static Action find(TreeItem<?> item, Text option) {
		MenuOption menuOption = (MenuOption) item.getValue();
		if (menuOption.getText().equals(option)) {
			return menuOption.getAction();
		}
		for (TreeItem<?> child : item.getChildren()) {
			Action action = find(child, option);
			if (action != null) {
				return action;
			}
		}
		return null;
	}

	/**
	 * @param handler What runs after the wait.
	 */
	private static void runLater(EventHandler<ActionEvent> handler) {
		PauseTransition pause = new PauseTransition(javafx.util.Duration.millis(WAIT));
		pause.setOnFinished(handler);
		pause.play();
	}

	/**
	 * Saves the image of a window.
	 *
	 * @param name   Its name.
	 * @param window The window.
	 */
	private void save(String name, Stage window) {
		Scene scene = window.getScene();
		SnapshotParameters parameters = new SnapshotParameters();
		parameters.setTransform(Transform.scale(1.5, 1.5));
		WritableImage image = scene.getRoot().snapshot(parameters, null);
		StringBuilder suffix = new StringBuilder();
		suffix.append("-");
		suffix.append(name);
		suffix.append(".png");
		File file = new File(path.replace(".png", suffix.toString()));
		try {
			int width = (int) image.getWidth();
			int height = (int) image.getHeight();
			int[] argb = new int[width * height];
			PixelReader reader = image.getPixelReader();
			WritablePixelFormat<IntBuffer> format = PixelFormat.getIntArgbInstance();
			reader.getPixels(0, 0, width, height, format, argb, 0, width);
			Images.writePNG(file, width, height, argb);
		} catch (IOException exc) {
			exc.printStackTrace();
		}
	}

	/**
	 * Runs the test.
	 *
	 * @param args The file of the images.
	 */
	public static void main(String[] args) {
		launch(args);
	}
}
