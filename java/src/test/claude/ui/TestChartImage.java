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
import java.lang.reflect.Method;
import java.nio.IntBuffer;
import java.time.Duration;
import java.util.Random;
import java.util.stream.LongStream;

import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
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
import msfx.lib.app.Session;
import msfx.lib.md.Record;
import msfx.lib.md.Value;
import msfx.lib.trade.forecast.ForecastModels;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.market.BarSource;
import msfx.lib.trade.market.Bars;
import msfx.lib.trade.market.Slots;
import msfx.lib.trade.ui.chart.ChartView;
import msfx.lib.trade.ui.chart.TimeAxisMode;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Renders a chart of hourly bars made in the test, a random walk with the
 * weekends empty, in a window out of the screen, and saves images to look at
 * them: the chart and its axes as the menu of the chart does, in the file
 * given; and, with "-ruler" added to its name, the whole view, the toolbar
 * included, with the ruler active and a measure dragged. The view is in the
 * docks of a desktop, as in TRXApp, where the focus stays on the tab pane; the
 * ruler is chosen in the menu of the chart, the drag is made of mouse events
 * fired on the pane, and Esc is sent to the node with the focus, as JavaFX
 * does. The state of the ruler is printed before and after Esc. Launched from
 * the module path of JavaFX, with the file of the image as argument.
 *
 * @author Miquel Sas
 */
public class TestChartImage extends Application {

	/**
	 * One hour, in milliseconds.
	 */
	private static final long HOUR = 60L * 60 * 1000;
	/**
	 * The number of slots of the series, ten weeks.
	 */
	private static final int SLOTS = 10 * 7 * 24;

	/**
	 * A random walk of hourly bars from slot 0, the weekends empty.
	 */
	private static class WalkSource implements BarSource {
		/**
		 * The open, high, low and close of each slot, NaN when empty.
		 */
		private final double[][] prices = new double[SLOTS][];

		/**
		 * Creates the walk, always the same.
		 */
		WalkSource() {
			Random random = new Random(1);
			double price = 1.1;
			for (int slot = 0; slot < SLOTS; slot++) {
				if (slot % (7 * 24) >= 5 * 24) {
					continue;
				}
				double open = price;
				double close = open * (1 + 0.002 * random.nextGaussian());
				double high = Math.max(open, close) * (1 + 0.001 * random.nextDouble());
				double low = Math.min(open, close) * (1 - 0.001 * random.nextDouble());
				prices[slot] = new double[] { open, high, low, close };
				price = close;
			}
		}

		/**
		 * @return One hour.
		 */
		@Override
		public Duration getPeriod() {
			return Duration.ofHours(1);
		}

		/**
		 * @return Five decimals.
		 */
		@Override
		public int getPriceDecimals() {
			return 5;
		}

		/**
		 * @return The start of slot 0.
		 */
		@Override
		public long getFirstTime() {
			return Slots.timeOf(0, HOUR);
		}

		/**
		 * @return The start of the last slot with a bar.
		 */
		@Override
		public long getLastTime() {
			long last = SLOTS - 1;
			while (prices[(int) last] == null) {
				last--;
			}
			return Slots.timeOf(last, HOUR);
		}

		/**
		 * @return The start times of the slots with a bar.
		 */
		@Override
		public long[] readTimes() {
			LongStream.Builder times = LongStream.builder();
			for (int slot = 0; slot < SLOTS; slot++) {
				if (prices[slot] != null) {
					times.add(Slots.timeOf(slot, HOUR));
				}
			}
			LongStream stream = times.build();
			long[] array = stream.toArray();
			return array;
		}

		/**
		 * Sets the bars of the range in the slots with a bar.
		 *
		 * @param bars The bars, empty, that give the range.
		 */
		@Override
		public void readBars(Bars bars) {
			long first = bars.getFirstSlot();
			for (int i = 0; i < bars.size(); i++) {
				long slot = first + i;
				if (slot < 0 || slot >= SLOTS || prices[(int) slot] == null) {
					continue;
				}
				double[] bar = prices[(int) slot];
				bars.set(Slots.timeOf(slot, HOUR), bar[0], bar[1], bar[2], bar[3]);
			}
		}
	}

	/**
	 * Shows the chart out of the screen and saves its image once it is drawn.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		Desktop desktop = new Desktop(stage, 1000, 600);
		ChartView view = new ChartView(desktop, "TEST WALK H01", new WalkSource(), TimeAxisMode.BAR_SLOTS,
				ForecastModels.none());
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		String path = getParameters().getRaw().get(0);
		String rulerPath = path.replace(".png", "-ruler.png");
		BorderPane content = (BorderPane) view.getContent();
		HBox toolbar = (HBox) content.getTop();
		Node hint = toolbar.getChildren().get(3);
		GridPane grid = (GridPane) content.getCenter();
		Node pane = grid.getChildren().get(0);
		PauseTransition wait = new PauseTransition(javafx.util.Duration.millis(1000));
		EventHandler<ActionEvent> install = event -> {
			try {
				write(grid, new File(path));
				Record spine = new Record(IndicatorKind.TREND_SPINE.getParameters(),
						new Value[] { new Value(34), new Value(true), new Value(2.0) });
				installIndicator(pane, IndicatorKind.TREND_SPINE, spine);
				Record average = new Record(IndicatorKind.SMA.getParameters(),
						new Value[] { new Value(20), new Value(1), new Value(false), new Value(2.0) });
				installIndicator(pane, IndicatorKind.SMA, average);
			} catch (IOException | ReflectiveOperationException exc) {
				exc.printStackTrace();
			}
		};
		wait.setOnFinished(install);
		PauseTransition drawn = new PauseTransition(javafx.util.Duration.millis(500));
		EventHandler<ActionEvent> measure = event -> {
			chooseRuler(pane);
			fire(pane, MouseEvent.MOUSE_PRESSED, 380, 330);
			fire(pane, MouseEvent.MOUSE_DRAGGED, 600, 200);
			fire(pane, MouseEvent.MOUSE_DRAGGED, 900, 140);
		};
		drawn.setOnFinished(measure);
		PauseTransition settle = new PauseTransition(javafx.util.Duration.millis(300));
		EventHandler<ActionEvent> escape = event -> {
			try {
				write(content, new File(rulerPath));
			} catch (IOException exc) {
				exc.printStackTrace();
			}
			report("Ruler chosen and dragged", pane, hint);
			Node owner = pane.getScene().getFocusOwner();
			KeyEvent key = new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false);
			if (owner != null) {
				Event.fireEvent(owner, key);
			}
		};
		settle.setOnFinished(escape);
		PauseTransition after = new PauseTransition(javafx.util.Duration.millis(300));
		EventHandler<ActionEvent> end = event -> {
			report("After Esc", pane, hint);
			Platform.exit();
		};
		after.setOnFinished(end);
		SequentialTransition steps = new SequentialTransition(wait, drawn, settle, after);
		steps.play();
	}

	/**
	 * Installs an indicator on the pane, through its package-private method,
	 * since the menu asks for the parameters in a modal dialog.
	 *
	 * @param pane   The pane of the chart.
	 * @param kind   The kind of indicator.
	 * @param values The values of its parameters.
	 * @throws ReflectiveOperationException If the method can not be called.
	 */
	private static void installIndicator(Node pane, IndicatorKind kind, Record values)
			throws ReflectiveOperationException {
		Method install = pane.getClass().getDeclaredMethod("installIndicator", IndicatorKind.class, Record.class);
		install.setAccessible(true);
		install.invoke(pane, kind, values);
	}

	/**
	 * Chooses the ruler as a user does: opens the menu of the chart over the
	 * pane, and fires the ruler in its tools, the second item.
	 *
	 * @param pane The pane of the chart.
	 */
	private static void chooseRuler(Node pane) {
		Point2D screen = pane.localToScreen(300, 300);
		ContextMenuEvent request = new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED, 300, 300,
				screen.getX(), screen.getY(), false, null);
		Event.fireEvent(pane, request);
		for (Window window : Window.getWindows()) {
			if (window instanceof ContextMenu menu) {
				Menu tools = (Menu) menu.getItems().get(1);
				MenuItem ruler = tools.getItems().get(0);
				ruler.fire();
				menu.hide();
				return;
			}
		}
		System.out.println("The menu of the chart was not shown");
	}

	/**
	 * Prints the state of the ruler: the node with the focus, whether the hint
	 * shows, and whether the measure shows, its line being the first node of
	 * the pane after the layers and the lines of the mouse.
	 *
	 * @param moment The moment.
	 * @param pane   The pane of the chart.
	 * @param hint   The hint of the ruler.
	 */
	private static void report(String moment, Node pane, Node hint) {
		Node owner = pane.getScene().getFocusOwner();
		boolean measureShown = false;
		for (Node child : ((Pane) pane).getChildrenUnmodifiable()) {
			if (child instanceof javafx.scene.shape.Circle && child.isVisible()) {
				measureShown = true;
			}
		}
		StringBuilder text = new StringBuilder();
		text.append(moment);
		text.append(": focus on ");
		text.append(owner == null ? "nothing" : owner.getClass().getSimpleName());
		text.append(", hint shown ");
		text.append(hint.isVisible());
		text.append(", measure shown ");
		text.append(measureShown);
		System.out.println(text);
	}

	/**
	 * Fires a mouse event of the primary button on a node.
	 *
	 * @param node The node.
	 * @param type The type of event.
	 * @param x    The x coordinate, in the node.
	 * @param y    The y coordinate, in the node.
	 */
	private static void fire(Node node, EventType<MouseEvent> type, double x, double y) {
		// The event is given in the coordinates of the scene, and the node gets
		// them in its own.
		Point2D scene = node.localToScene(x, y);
		MouseEvent event = new MouseEvent(type, scene.getX(), scene.getY(), 0, 0, MouseButton.PRIMARY, 1, false,
				false, false, false, true, false, false, false, false, false, null);
		Event.fireEvent(node, event);
	}

	/**
	 * Writes the image of a node as the menu of the chart does: scaled by the
	 * render scale of its window.
	 *
	 * @param chart The node.
	 * @param file  The file.
	 * @throws IOException If the file can not be written.
	 */
	private static void write(Node chart, File file) throws IOException {
		Window owner = chart.getScene().getWindow();
		double scaleX = owner.getRenderScaleX();
		double scaleY = owner.getRenderScaleY();
		Transform scale = Transform.scale(scaleX, scaleY);
		SnapshotParameters parameters = new SnapshotParameters();
		parameters.setTransform(scale);
		WritableImage image = chart.snapshot(parameters, null);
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
