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

import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.app.trx.chart.Series;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.training.DatasetContent;
import msfx.app.trx.training.ForecastDataDialog;
import msfx.lib.app.Session;
import msfx.lib.util.Images;

/**
 * Goes through the dialog of the generation of a dataset of the forecast
 * scheme out of the screen, as a user does, and saves an image of each step to
 * look at it: the values proposed, a period that is not a whole number, a
 * dataset that exists, another instrument with a period too short for the
 * trend spine, and a dataset of prices, without a period, that closes the
 * dialog. The series are
 * made here, two instruments of the test server in M30 and H01; the class
 * path holds a root of training data with the dataset TD-EURUSD-H01-TS377.
 * Launched from the module path of JavaFX, with the file of the image as
 * argument: each step adds its name to it.
 *
 * @author Miquel Sas
 */
public class TestForecastDataDialogImage extends Application {

	/**
	 * The file of the images.
	 */
	private String path;

	/**
	 * Shows the dialog and goes through the steps while it waits.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		path = getParameters().getRaw().get(0);
		stage.setScene(new Scene(new StackPane(), 400, 300));
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		SequentialTransition steps = new SequentialTransition();
		steps.getChildren().add(step(800, () -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "proposed");
			period(pane).setText("abc");
			ok(pane).fire();
		}));
		steps.getChildren().add(step(500, () -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "not-whole");
			period(pane).setText("377");
			ok(pane).fire();
		}));
		steps.getChildren().add(step(500, () -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "exists");
			combo(pane, 1).setValue("SP500");
			period(pane).setText("0");
			ok(pane).fire();
		}));
		steps.getChildren().add(step(500, () -> {
			DialogPane pane = findDialog(stage);
			saveNode(pane, "too-short");
			combo(pane, 3).setValue(DatasetContent.PRICES);
			saveNode(pane, "prices");
			ok(pane).fire();
		}));
		steps.play();
		List<Series> series = new ArrayList<>();
		String minute = CatalogProviderTRX.UNIT_MINUTE;
		String hour = CatalogProviderTRX.UNIT_HOUR;
		series.add(new Series("TD", "Test data", "EURUSD", "Euro against US dollar", "M30", minute, "30 minutes"));
		series.add(new Series("TD", "Test data", "EURUSD", "Euro against US dollar", "H01", hour, "1 hour"));
		series.add(new Series("TD", "Test data", "SP500", "US 500 index", "M30", minute, "30 minutes"));
		series.add(new Series("TD", "Test data", "SP500", "US 500 index", "H01", hour, "1 hour"));
		Series initial = series.get(1);
		ForecastDataDialog.Choice proposed = new ForecastDataDialog.Choice(initial, DatasetContent.TREND_SPINE,
				377);
		ForecastDataDialog.Choice choice = ForecastDataDialog.ask(stage, series, proposed);
		StringBuilder text = new StringBuilder();
		text.append("Choice: ");
		text.append(choice);
		System.out.println(text);
		Platform.exit();
	}

	/**
	 * @param millis The pause before the action, in milliseconds.
	 * @param action The action, run out of the animation, as a press of the
	 *               mouse: the dialog resized by a problem would run the pulse
	 *               of the animation again inside it.
	 * @return The step.
	 */
	private static PauseTransition step(double millis, Runnable action) {
		PauseTransition pause = new PauseTransition(javafx.util.Duration.millis(millis));
		EventHandler<ActionEvent> run = event -> Platform.runLater(action);
		pause.setOnFinished(run);
		return pause;
	}

	/**
	 * @param owner The main window.
	 * @return The pane of the dialog shown over it.
	 */
	private static DialogPane findDialog(Stage owner) {
		for (Window window : Window.getWindows()) {
			if (window != owner && window.isShowing() && window.getScene().getRoot() instanceof DialogPane pane) {
				return pane;
			}
		}
		throw new IllegalStateException("No dialog shown");
	}

	/**
	 * @param pane The pane of the dialog.
	 * @return The field of the period.
	 */
	private static TextField period(DialogPane pane) {
		TextField field = (TextField) pane.lookup(".text-field");
		return field;
	}

	/**
	 * @param <T>   The type of the items.
	 * @param pane  The pane of the dialog.
	 * @param index The index of the combo box: 0 the server, 1 the instrument, 2
	 *              the time frame and 3 the content.
	 * @return The combo box.
	 */
	@SuppressWarnings("unchecked")
	private static <T> ComboBox<T> combo(DialogPane pane, int index) {
		List<Node> combos = new ArrayList<>(pane.lookupAll(".combo-box"));
		ComboBox<T> combo = (ComboBox<T>) combos.get(index);
		return combo;
	}

	/**
	 * @param pane The pane of the dialog.
	 * @return The OK button.
	 */
	private static Button ok(DialogPane pane) {
		Button button = (Button) pane.lookupButton(ButtonType.OK);
		return button;
	}

	/**
	 * Prints the values of the dialog and saves its image.
	 *
	 * @param node The pane of the dialog.
	 * @param name The name of the step, added to the file.
	 */
	private void saveNode(DialogPane node, String name) {
		StringBuilder state = new StringBuilder();
		state.append(name);
		state.append(": ");
		for (int i = 0; i < 4; i++) {
			ComboBox<Object> combo = combo(node, i);
			state.append(combo.getValue());
			state.append(" ");
		}
		state.append(period(node).getText());
		System.out.println(state);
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
