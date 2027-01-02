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
import java.sql.SQLException;
import java.util.List;

import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.md.Record;
import msfx.lib.md.Value;
import msfx.lib.trade.forecast.ForecastModels;
import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.ui.chart.ChartView;
import msfx.lib.trade.ui.chart.TimeAxisMode;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.util.Images;

/**
 * Renders a chart of EURUSD H01 of the test server, from the local msfx
 * database, out of the screen, with moving averages installed in the order
 * given, and saves an image of the view to compare how they fit the bars.
 * Launched from the module path of JavaFX, with the file of the image and the
 * averages as arguments, each as its kind, period and smoothing, like
 * WMA:377:13, and for the shifted average its shift period and its factor too,
 * like SHIFTED_WMA:377:1:89:0.5, or before them the period and the smoothing of
 * its fast average, like SMOOTH_SHIFTED_WMA:377:1:89:55:89:1.0.
 *
 * @author Miquel Sas
 */
public class TestAveragesImage extends Application {

	/**
	 * Opens the chart out of the screen, installs the averages and saves the
	 * image once they are drawn.
	 *
	 * @param stage The window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		List<String> arguments = getParameters().getRaw();
		String path = arguments.get(0);
		List<String> averages = arguments.subList(1, arguments.size());
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		QuotesBarSource source;
		try {
			source = new QuotesBarSource(db, "TD", "EURUSD", "H01");
		} catch (SQLException exc) {
			exc.printStackTrace();
			Platform.exit();
			return;
		}
		Desktop desktop = new Desktop(stage, 1400, 800);
		ChartView view = new ChartView(desktop, "TD EURUSD H01", source, TimeAxisMode.BAR_SLOTS,
				ForecastModels.none());
		DockManager docks = desktop.getDocks();
		docks.addView(view);
		stage.setX(-3000);
		stage.setY(-3000);
		stage.show();

		BorderPane content = (BorderPane) view.getContent();
		GridPane grid = (GridPane) content.getCenter();
		Node pane = grid.getChildren().get(0);
		PauseTransition wait = new PauseTransition(javafx.util.Duration.millis(1500));
		EventHandler<ActionEvent> install = event -> {
			try {
				for (String average : averages) {
					String[] parts = average.split(":");
					IndicatorKind kind = IndicatorKind.valueOf(parts[0]);
					int period = Integer.parseInt(parts[1]);
					int smoothing = Integer.parseInt(parts[2]);
					Value[] values = { new Value(period), new Value(smoothing), new Value(false), new Value(2.0) };
					if (kind == IndicatorKind.SHIFTED_WMA) {
						int shiftPeriod = Integer.parseInt(parts[3]);
						double factor = Double.parseDouble(parts[4]);
						values[2] = new Value(shiftPeriod);
						values[3] = new Value(factor);
					}
					if (kind == IndicatorKind.SMOOTH_SHIFTED_WMA) {
						int fastPeriod = Integer.parseInt(parts[3]);
						int fastSmoothing = Integer.parseInt(parts[4]);
						int shiftPeriod = Integer.parseInt(parts[5]);
						double factor = Double.parseDouble(parts[6]);
						values = new Value[] { new Value(period), new Value(smoothing), new Value(fastPeriod),
								new Value(fastSmoothing), new Value(shiftPeriod), new Value(factor) };
					}
					Record parameters = new Record(kind.getParameters(), values);
					installIndicator(pane, kind, parameters);
				}
			} catch (ReflectiveOperationException exc) {
				exc.printStackTrace();
			}
		};
		wait.setOnFinished(install);
		PauseTransition drawn = new PauseTransition(javafx.util.Duration.millis(1000));
		EventHandler<ActionEvent> save = event -> {
			try {
				write(content, new File(path));
			} catch (IOException exc) {
				exc.printStackTrace();
			}
			Platform.exit();
		};
		drawn.setOnFinished(save);
		SequentialTransition steps = new SequentialTransition(wait, drawn);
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
	 * Writes the image of a node as the menu of the chart does: scaled by the
	 * render scale of its window.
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
	 * @param args The file of the image and the averages, like WMA:377:13.
	 */
	public static void main(String[] args) {
		launch(args);
	}
}
