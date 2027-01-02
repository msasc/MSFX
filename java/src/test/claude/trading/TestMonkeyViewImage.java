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
import javafx.scene.control.ComboBox;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.position.TradingParameters;
import msfx.lib.trade.ui.trading.MonkeyDialog;
import msfx.lib.trade.ui.trading.MonkeyView;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Lets the monkey trade out of the screen, over the quotes of EURUSD H01, always
 * the same one: fills its dialog, plays some bars, until a trade ends, and all
 * that are left, and saves an image after each step, to look at them. It prints
 * what the view tells. Takes one argument, the file of the image, whose name gets
 * that of each step. The session is written in the root of the training data of
 * the class path: give it one of its own, to leave nothing in the real one.
 *
 * @author Miquel Sas
 */
public class TestMonkeyViewImage extends Application {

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
	 * Fills the dialog, shows the view out of the screen and lets the monkey trade.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 1200, 600);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();
		path = getParameters().getRaw().get(0);

		TradeDatabase database;
		TradingParameters parameters;
		try {
			database = TradeFixture.connect();
			List<TradingParameters> all = TradingParameters.readAll(database);
			parameters = TradingParameters.find(all, "TD", "EURUSD");
		} catch (SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		// The dialog waits for its answer: what fills it runs meanwhile.
		PauseTransition fill = new PauseTransition(javafx.util.Duration.millis(1000));
		EventHandler<ActionEvent> filled = event -> fillDialog(stage);
		fill.setOnFinished(filled);
		fill.play();
		Series series = new Series("TD", "", "EURUSD", "", "H01", "", "");
		MonkeyDialog.Choice choice = MonkeyDialog.ask(stage, List.of(series), null);
		System.out.println(choice);

		MonkeyView view = new MonkeyView(desktop, database, choice, parameters);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		content = view.getContent();

		steps.add(new Step("ready", 5000, () -> { }));
		steps.add(new Step("entered", 400, () -> press(KeyCode.RIGHT)));
		steps.add(new Step("holding", 400, () -> {
			for (int i = 0; i < 10; i++) {
				press(KeyCode.RIGHT);
			}
		}));
		steps.add(new Step("trade-ended", 400, () -> {
			for (int i = 0; i < 1000 && !isOut(); i++) {
				press(KeyCode.RIGHT);
			}
		}));
		steps.add(new Step("playing", 6000, () -> {
			delay().setValue(10);
			press(KeyCode.SPACE);
		}));
		steps.add(new Step("run-to-the-end", 1000, () -> button("Run to the end").fire()));
		steps.add(new Step("after-the-end", 400, () -> press(KeyCode.RIGHT)));
		runNext();
	}

	/**
	 * Fills the dialog: first with a seed that is not one and a negative wait, then
	 * well.
	 *
	 * @param stage The window of the desktop.
	 */
	private void fillDialog(Stage stage) {
		for (Window window : List.copyOf(Window.getWindows())) {
			if (window == stage || !(window.getScene().getRoot() instanceof DialogPane pane)) {
				continue;
			}
			window.setX(-3000);
			saveNode(pane, "dialog");
			List<Node> fields = new ArrayList<>(pane.getContent().lookupAll(".text-field"));
			fields.removeIf(node -> node.getParent() instanceof ComboBox);
			TextField profit = (TextField) fields.get(6);
			TextField wait = (TextField) fields.get(7);
			TextField seed = (TextField) fields.get(8);
			Button ok = (Button) pane.lookupButton(ButtonType.OK);
			seed.setText("none");
			ok.fire();
			saveNode(pane, "dialog-problem");
			wait.setText("-1");
			ok.fire();
			saveNode(pane, "dialog-wait");
			// The averages in the other order: the images and the trades are the same.
			String[] averages = { "377", "1", "89", "55" };
			for (int i = 0; i < averages.length; i++) {
				((TextField) fields.get(i)).setText(averages[i]);
			}
			profit.setText("4,0");
			wait.setText("2,0");
			seed.setText("7");
			ok.fire();
		}
	}

	/**
	 * Runs the next step, waits, prints what the view tells and saves the image; at
	 * the end, ends.
	 */
	private void runNext() {
		Step step = steps.poll();
		if (step == null) {
			Platform.exit();
			return;
		}
		try {
			step.action().run();
		} catch (RuntimeException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		PauseTransition wait = new PauseTransition(javafx.util.Duration.millis(step.millis()));
		EventHandler<ActionEvent> look = event -> {
			BorderPane layout = (BorderPane) content;
			VBox top = (VBox) layout.getTop();
			StringBuilder text = new StringBuilder();
			text.append(step.name());
			text.append(":");
			HBox controls = (HBox) top.getChildren().get(0);
			HBox progress = (HBox) controls.getChildren().getLast();
			Label percent = (Label) progress.getChildren().getLast();
			text.append(" ");
			text.append(percent.getText());
			text.append(" |");
			for (Node node : top.getChildren().get(1).lookupAll(".label")) {
				Label label = (Label) node;
				text.append(" ");
				text.append(label.getText());
			}
			System.out.println(text);
			saveNode(content, step.name());
			runNext();
		};
		wait.setOnFinished(look);
		wait.play();
	}

	/**
	 * @return Whether the monkey is out, the first thing the row of the results tells.
	 */
	private boolean isOut() {
		BorderPane layout = (BorderPane) content;
		VBox top = (VBox) layout.getTop();
		HBox practiceBar = (HBox) top.getChildren().get(1);
		Label side = (Label) practiceBar.getChildren().get(0);
		boolean out = "Out".equals(side.getText());
		return out;
	}

	/**
	 * Presses a key.
	 *
	 * @param code The key.
	 */
	private void press(KeyCode code) {
		KeyEvent event = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
		content.fireEvent(event);
	}

	/**
	 * @param text The text of a button.
	 * @return The button.
	 */
	private Button button(String text) {
		List<Node> buttons = new ArrayList<>(content.lookupAll(".button"));
		for (Node node : buttons) {
			Button button = (Button) node;
			if (text.equals(button.getText())) {
				return button;
			}
		}
		throw new IllegalStateException(text);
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
