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
import java.util.Random;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.trade.image.ImageParameters;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.position.TradingParameters;
import msfx.lib.trade.ui.trading.ImageTradingView;
import msfx.lib.trade.ui.trading.PlayerDialog;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Trades out of the screen in the view of a person who trades, over the quotes of
 * EURUSD H01, always from the same bar, with the keys and dragging the orders, and
 * saves an image after each step, to look at them. It prints what the view tells.
 * Takes one argument, the file of the image, whose name gets that of each step. The
 * session is written in the root of the training data of the class path: give it
 * one of its own, to leave nothing in the real one.
 *
 * @author Miquel Sas
 */
public class TestTradingViewImage extends Application {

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
	 * The index of the line of the stop loss over the image.
	 */
	private static final int LOSS = 1;
	/**
	 * The index of the line of the stop profit over the image.
	 */
	private static final int PROFIT = 2;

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
	 * Shows the view out of the screen and trades.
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
		Series series = new Series("TD", "", "EURUSD", "", "H01", "", "");
		PlayerDialog.Choice choice = new PlayerDialog.Choice(series, ImageParameters.PROPOSED);
		Random random = new Random(3);
		ImageTradingView view = new ImageTradingView(desktop, database, choice, parameters, random);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		content = view.getContent();

		steps.add(new Step("reading", 50, () -> { }));
		steps.add(new Step("ready", 5000, () -> { }));
		steps.add(new Step("buy", 400, () -> press(KeyCode.B)));
		steps.add(new Step("sell-instead", 400, () -> press(KeyCode.S)));
		steps.add(new Step("cancel", 400, () -> press(KeyCode.ESCAPE)));
		steps.add(new Step("buy-again", 400, () -> press(KeyCode.B)));
		steps.add(new Step("buy-dragging", 400, () -> {
			mouse(LOSS, MouseEvent.MOUSE_PRESSED, 0);
			mouse(LOSS, MouseEvent.MOUSE_DRAGGED, 30);
		}));
		steps.add(new Step("buy-dragged", 400, () -> mouse(LOSS, MouseEvent.MOUSE_RELEASED, 0)));
		steps.add(new Step("accepted", 400, () -> press(KeyCode.ENTER)));
		steps.add(new Step("forward", 400, () -> {
			for (int i = 0; i < 10; i++) {
				press(KeyCode.RIGHT);
			}
		}));
		steps.add(new Step("loss-away", 400, () -> {
			mouse(LOSS, MouseEvent.MOUSE_PRESSED, 0);
			mouse(LOSS, MouseEvent.MOUSE_DRAGGED, 60);
			mouse(LOSS, MouseEvent.MOUSE_RELEASED, 0);
		}));
		steps.add(new Step("moved", 400, () -> {
			mouse(LOSS, MouseEvent.MOUSE_PRESSED, 0);
			mouse(LOSS, MouseEvent.MOUSE_DRAGGED, -20);
			mouse(LOSS, MouseEvent.MOUSE_RELEASED, 0);
			mouse(PROFIT, MouseEvent.MOUSE_PRESSED, 0);
			mouse(PROFIT, MouseEvent.MOUSE_DRAGGED, -25);
			mouse(PROFIT, MouseEvent.MOUSE_RELEASED, 0);
		}));
		steps.add(new Step("moved-accepted", 400, () -> press(KeyCode.ENTER)));
		steps.add(new Step("until-an-order", 8000, () -> {
			delay().setValue(1);
			press(KeyCode.SPACE);
		}));
		steps.add(new Step("short", 400, () -> {
			press(KeyCode.S);
			press(KeyCode.ENTER);
		}));
		steps.add(new Step("closing", 400, () -> {
			press(KeyCode.RIGHT);
			press(KeyCode.C);
		}));
		steps.add(new Step("closed", 400, () -> press(KeyCode.ENTER)));
		steps.add(new Step("long-left-open", 400, () -> {
			press(KeyCode.B);
			press(KeyCode.ENTER);
			press(KeyCode.RIGHT);
		}));
		steps.add(new Step("end", 400, () -> button("End session").fire()));
		steps.add(new Step("after-the-end", 400, () -> {
			press(KeyCode.RIGHT);
			press(KeyCode.C);
			mouse(LOSS, MouseEvent.MOUSE_PRESSED, 0);
			mouse(LOSS, MouseEvent.MOUSE_DRAGGED, -30);
			mouse(LOSS, MouseEvent.MOUSE_RELEASED, 0);
		}));
		runNext();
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
			if (content.getScene() != null) {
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
			}
			runNext();
		};
		wait.setOnFinished(look);
		wait.play();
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
	 * Does something with the mouse over the line of an order.
	 *
	 * @param index The index of the line.
	 * @param type  What it does.
	 * @param move  The distance from the line, in pixels, down.
	 */
	private void mouse(int index, EventType<MouseEvent> type, double move) {
		BorderPane layout = (BorderPane) content;
		HBox imagePane = (HBox) layout.getCenter();
		StackPane area = (StackPane) imagePane.getChildren().get(0);
		Pane overlay = (Pane) area.getChildren().get(1);
		Group line = (Group) overlay.getChildren().get(index);
		Rectangle grip = (Rectangle) line.getChildren().getLast();
		double y = grip.getY() + grip.getHeight() / 2 + move;
		PickResult pick = new PickResult(grip, 300, y);
		MouseEvent event = new MouseEvent(type, 300, y, 300, y, MouseButton.PRIMARY, 1, false, false, false, false, true,
				false, false, false, false, false, pick);
		grip.fireEvent(event);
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
