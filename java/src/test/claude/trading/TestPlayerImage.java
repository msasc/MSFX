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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.image.ImageParameters;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.market.SeriesReader;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.ui.trading.ImagePlayerView;
import msfx.lib.trade.ui.trading.PlayerDialog;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Plays the images that the trading agent sees in the player of TRX, out of the
 * screen, as a user does, and saves an image of each step to look at it. The
 * quotes are those of the local msfx database.
 * <p>
 * The dialog, with bars back that are not valid and then those proposed; the
 * first image; a date; two steps forward and one back; three seconds playing at
 * the shortest delay; a date badly written; the end of the slider, where playing
 * pauses by itself; only the averages; and all again in a larger window. The time shown after each step is
 * printed. Launched from the module path of JavaFX, with the file of the image as
 * argument: each step adds its name to it.
 *
 * @author Miquel Sas
 */
public class TestPlayerImage extends Application {

	/**
	 * A step and the time to wait after it.
	 *
	 * @param name   Its name, that of its image.
	 * @param millis The time before looking at the outcome, in milliseconds.
	 * @param action What it does.
	 */
	private record Step(String name, int millis, Runnable action) {
	}

	/**
	 * The file of the images.
	 */
	private String path;
	/**
	 * The steps left.
	 */
	private final Deque<Step> steps = new ArrayDeque<>();
	/**
	 * The content of the view.
	 */
	private Node content;

	/**
	 * Shows the dialog and then the player out of the screen.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 1000, 500);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();
		path = getParameters().getRaw().get(0);

		TradeDatabase database;
		List<Series> all;
		try {
			database = TradeFixture.connect();
			SeriesReader reader = new SeriesReader(database);
			all = reader.readSeries();
		} catch (SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		PauseTransition shown = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> fill = event -> fillDialog(stage);
		shown.setOnFinished(fill);
		shown.play();
		PlayerDialog.Choice choice = PlayerDialog.ask(stage, TradeTexts.Player.TITLE, all, find(all));
		System.out.println(choice);

		ImagePlayerView view = new ImagePlayerView(desktop, database, choice);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		content = view.getContent();

		steps.add(new Step("reading", 50, () -> { }));
		steps.add(new Step("first", 5000, () -> { }));
		steps.add(new Step("date", 1000, () -> goTo("2012-03-05 14:00")));
		steps.add(new Step("steps", 500, () -> {
			button(2).fire();
			button(2).fire();
			button(0).fire();
		}));
		steps.add(new Step("playing", 3000, () -> {
			delay().setValue(10);
			button(1).fire();
		}));
		steps.add(new Step("wrong-date", 500, () -> goTo("5 March")));
		steps.add(new Step("end", 1500, () -> {
			Slider slider = (Slider) content.lookup(".slider");
			slider.setValue(slider.getMax() - 3);
			button(1).fire();
		}));
		steps.add(new Step("averages", 500, () -> {
			for (int sheet : new int[] { 0, 1, 4 }) {
				List<Node> boxes = new ArrayList<>(content.lookupAll(".check-box"));
				((CheckBox) boxes.get(sheet)).fire();
			}
		}));
		steps.add(new Step("larger", 1000, () -> {
			for (int sheet : new int[] { 0, 1, 4 }) {
				List<Node> boxes = new ArrayList<>(content.lookupAll(".check-box"));
				((CheckBox) boxes.get(sheet)).fire();
			}
			stage.setWidth(1300);
			stage.setHeight(800);
		}));
		runNext();
	}

	/**
	 * Runs the next step, waits, prints the time shown and saves the image; at the
	 * end, ends.
	 */
	private void runNext() {
		Step step = steps.poll();
		if (step == null) {
			Platform.exit();
			return;
		}
		step.action().run();
		PauseTransition wait = new PauseTransition(javafx.util.Duration.millis(step.millis()));
		EventHandler<ActionEvent> look = event -> {
			if (content.getScene() != null) {
				StringBuilder text = new StringBuilder();
				text.append(step.name());
				text.append(": ");
				text.append(status());
				System.out.println(text);
				saveNode(content, step.name());
			}
			runNext();
		};
		wait.setOnFinished(look);
		wait.play();
	}

	/**
	 * Accepts the dialog, first with fewer bars back than the longest period.
	 *
	 * @param stage The main window.
	 */
	private void fillDialog(Stage stage) {
		DialogPane pane = findDialog(stage);
		saveNode(pane, "dialog");
		List<Node> fields = new ArrayList<>(pane.lookupAll(".text-field"));
		TextField bars = (TextField) fields.get(4);
		Button ok = (Button) pane.lookupButton(ButtonType.OK);
		String proposed = bars.getText();
		bars.setText("300");
		ok.fire();
		saveNode(pane, "dialog-problem");
		bars.setText(proposed);
		ok.fire();
	}

	/**
	 * Writes a date and accepts it.
	 *
	 * @param date The date.
	 */
	private void goTo(String date) {
		TextField field = (TextField) content.lookup(".text-field");
		field.setText(date);
		field.fireEvent(new ActionEvent());
	}

	/**
	 * @param index 0 back, 1 play or pause, 2 forward.
	 * @return The button.
	 */
	private Button button(int index) {
		List<Node> buttons = new ArrayList<>(content.lookupAll(".button"));
		Button button = (Button) buttons.get(index);
		return button;
	}

	/**
	 * @return The combo box of the delay.
	 */
	@SuppressWarnings("unchecked")
	private ComboBox<Integer> delay() {
		ComboBox<Integer> delay = (ComboBox<Integer>) content.lookup(".combo-box");
		return delay;
	}

	/**
	 * @return The time shown, or the message in its place: the last label of the
	 *         first bar.
	 */
	private String status() {
		BorderPane layout = (BorderPane) content;
		VBox top = (VBox) layout.getTop();
		HBox controls = (HBox) top.getChildren().get(0);
		Label label = (Label) controls.getChildren().get(3);
		String text = label.getText();
		return text;
	}

	/**
	 * @param all The series with quotes.
	 * @return The choice proposed for EURUSD H01.
	 */
	private static PlayerDialog.Choice find(List<Series> all) {
		for (Series one : all) {
			if (one.instrumentId().equals("EURUSD") && one.timeFrameId().equals("H01")) {
				PlayerDialog.Choice choice = new PlayerDialog.Choice(one, ImageParameters.PROPOSED);
				return choice;
			}
		}
		throw new IllegalStateException("No quotes of EURUSD H01");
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
