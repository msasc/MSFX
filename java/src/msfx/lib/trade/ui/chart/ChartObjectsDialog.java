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
package msfx.lib.trade.ui.chart;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Window;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.ui.chart.drawings.Drawing;
import msfx.lib.trade.ui.chart.drawings.DrawingKind;
import msfx.lib.trade.ui.chart.forecast.ForecastLayer;
import msfx.lib.trade.ui.chart.icons.ChartIcons;
import msfx.lib.trade.ui.chart.indicators.IndicatorLayer;
import msfx.lib.trade.ui.chart.series.ChartType;

/**
 * The modal dialog of the objects of a chart, one row each: first the bars of
 * the series, with the icon of the type of chart and the title of the view,
 * then the installed indicators in the order they were installed, with a
 * square in the color of their lines and their names, the forecast, if any,
 * with the name of its model, and the drawings in the order they were placed,
 * with the name of their kind and their points. Every row has an eye that
 * shows or hides its object, the row dimmed while it is hidden; the rows but
 * the bars also have a trash that removes their object from the chart, the
 * row disappearing and the dialog fitting the rows left. The changes apply to
 * the chart at once. Close or Escape closes it.
 *
 * @author Miquel Sas
 */
class ChartObjectsDialog {
	private ChartObjectsDialog() { }

	/**
	 * The size of the icons, in pixels.
	 */
	private static final double ICON_SIZE = 16;
	/**
	 * The side of the square of the color, in pixels.
	 */
	private static final double SWATCH = 10;
	/**
	 * The space between the rows and between the parts of a row, in pixels.
	 */
	private static final double SPACING = 8;
	/**
	 * The smallest width of the rows, in pixels, so a short name does not give a
	 * narrow dialog.
	 */
	private static final double MIN_WIDTH = 240;
	/**
	 * The opacity of the marker and the name of a hidden object.
	 */
	private static final double HIDDEN_OPACITY = 0.45;
	/**
	 * The style of the buttons of the icons, without a background.
	 */
	private static final String ICON_BUTTON = "-fx-background-color: transparent; -fx-padding: 2;";

	/**
	 * Shows the objects of a chart and waits until the dialog is closed.
	 *
	 * @param owner      The window that owns the dialog.
	 * @param pane       The pane of the chart.
	 * @param seriesName The name of the series, the title of the view.
	 */
	static void show(Window owner, ChartPane pane, String seriesName) {
		Session session = Session.getMaster();
		VBox rows = new VBox();
		rows.setSpacing(SPACING);
		rows.setPadding(new Insets(16));
		rows.setMinWidth(MIN_WIDTH);

		String title = session.getString(TradeTexts.Chart.OBJECTS);
		Dialog<ButtonType> dialog = new Dialog<>();
		dialog.initOwner(owner);
		dialog.setTitle(title);
		DialogPane dialogPane = dialog.getDialogPane();
		dialogPane.getButtonTypes().setAll(ButtonType.CLOSE);
		dialogPane.setContent(rows);
		String style = ChartStyle.controlStyle();
		dialogPane.setStyle(style);

		ChartLayer series = pane.getSeriesLayer();
		ChartType type = pane.getChartType();
		Node typeIcon = ChartView.icon(type);
		HBox seriesRow = createRow(pane, series, typeIcon, seriesName);
		// The bars can not be removed: an invisible trash keeps the eyes of all
		// the rows aligned.
		Button noTrash = createTrash();
		noTrash.setVisible(false);
		seriesRow.getChildren().add(noTrash);
		rows.getChildren().add(seriesRow);

		for (IndicatorLayer layer : pane.getIndicators()) {
			Color color = layer.getColor();
			Rectangle swatch = new Rectangle(SWATCH, SWATCH);
			swatch.setFill(color);
			String name = layer.getName();
			HBox row = createRow(pane, layer, swatch, name);
			Button trash = createTrash();
			EventHandler<ActionEvent> removeRow = event -> {
				pane.removeIndicator(layer);
				rows.getChildren().remove(row);
				Scene scene = dialogPane.getScene();
				Window window = scene.getWindow();
				window.sizeToScene();
			};
			trash.setOnAction(removeRow);
			row.getChildren().add(trash);
			rows.getChildren().add(row);
		}

		ForecastLayer forecast = pane.getForecast();
		if (forecast != null) {
			Rectangle swatch = new Rectangle(SWATCH, SWATCH);
			swatch.setFill(ChartStyle.FORECAST);
			String name = forecast.getName();
			HBox row = createRow(pane, forecast, swatch, name);
			Button trash = createTrash();
			EventHandler<ActionEvent> removeRow = event -> {
				pane.removeForecast();
				rows.getChildren().remove(row);
				Scene scene = dialogPane.getScene();
				Window window = scene.getWindow();
				window.sizeToScene();
			};
			trash.setOnAction(removeRow);
			row.getChildren().add(trash);
			rows.getChildren().add(row);
		}

		long period = pane.getPeriod();
		int decimals = pane.getPriceDecimals();
		List<Drawing> drawings = new ArrayList<>(pane.getDrawings());
		for (Drawing drawing : drawings) {
			Rectangle swatch = new Rectangle(SWATCH, SWATCH);
			swatch.setFill(ChartStyle.DRAWING);
			DrawingKind kind = drawing.getKind();
			Text kindText = kind.getName();
			String kindName = session.getString(kindText);
			String points = drawing.describe(period, decimals);
			StringBuilder name = new StringBuilder();
			name.append(kindName);
			name.append(" ");
			name.append(points);
			BooleanSupplier isShown = () -> drawing.isShown();
			Consumer<Boolean> setShown = shown -> pane.setDrawingShown(drawing, shown);
			HBox row = createRow(swatch, name.toString(), isShown, setShown);
			Button trash = createTrash();
			EventHandler<ActionEvent> removeRow = event -> {
				pane.removeDrawing(drawing);
				rows.getChildren().remove(row);
				Scene scene = dialogPane.getScene();
				Window window = scene.getWindow();
				window.sizeToScene();
			};
			trash.setOnAction(removeRow);
			row.getChildren().add(trash);
			rows.getChildren().add(row);
		}
		dialog.showAndWait();
	}

	/**
	 * Creates the row of an object of a layer without its trash (see
	 * {@link #createRow(Node, String, BooleanSupplier, Consumer)}).
	 *
	 * @param pane   The pane of the chart.
	 * @param layer  The layer of the object.
	 * @param marker The marker, the icon of the type of chart or the square of
	 *               the color.
	 * @param name   The name.
	 * @return The row.
	 */
	private static HBox createRow(ChartPane pane, ChartLayer layer, Node marker, String name) {
		BooleanSupplier isShown = () -> layer.isShown();
		Consumer<Boolean> setShown = shown -> pane.setLayerShown(layer, shown);
		HBox row = createRow(marker, name, isShown, setShown);
		return row;
	}

	/**
	 * Creates the row of an object without its trash: its marker, its name and
	 * the eye that shows or hides it, the marker and the name dimmed while it is
	 * hidden.
	 *
	 * @param marker   The marker, the icon of the type of chart or the square of
	 *                 the color.
	 * @param name     The name.
	 * @param isShown  Tells whether the object is shown.
	 * @param setShown Shows or hides the object.
	 * @return The row.
	 */
	private static HBox createRow(Node marker, String name, BooleanSupplier isShown, Consumer<Boolean> setShown) {
		Session session = Session.getMaster();
		StackPane markerBox = new StackPane(marker);
		markerBox.setMinWidth(ICON_SIZE);
		markerBox.setPrefWidth(ICON_SIZE);
		Label label = new Label(name);
		label.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(label, Priority.ALWAYS);

		Button eye = new Button();
		eye.setStyle(ICON_BUTTON);
		Tooltip tooltip = new Tooltip();
		eye.setTooltip(tooltip);
		String hideText = session.getString(TradeTexts.Chart.OBJECTS_HIDE);
		String showText = session.getString(TradeTexts.Chart.OBJECTS_SHOW);
		Runnable update = () -> {
			boolean shown = isShown.getAsBoolean();
			Node icon = ChartIcons.eye(ICON_SIZE, shown);
			eye.setGraphic(icon);
			tooltip.setText(shown ? hideText : showText);
			double opacity = shown ? 1 : HIDDEN_OPACITY;
			markerBox.setOpacity(opacity);
			label.setOpacity(opacity);
		};
		update.run();
		EventHandler<ActionEvent> toggle = event -> {
			boolean shown = isShown.getAsBoolean();
			setShown.accept(!shown);
			update.run();
		};
		eye.setOnAction(toggle);

		HBox row = new HBox(markerBox, label, eye);
		row.setAlignment(Pos.CENTER_LEFT);
		row.setSpacing(SPACING);
		return row;
	}

	/**
	 * @return A new trash button, gray, or a muted red under the mouse, without
	 *         its action.
	 */
	private static Button createTrash() {
		Session session = Session.getMaster();
		Button trash = new Button();
		Node icon = ChartIcons.trash(ICON_SIZE, false);
		trash.setGraphic(icon);
		trash.setStyle(ICON_BUTTON);
		String tooltip = session.getString(TradeTexts.Chart.OBJECTS_REMOVE);
		trash.setTooltip(new Tooltip(tooltip));
		ChangeListener<Boolean> hovered = (observable, wasHover, isHover) -> {
			Node hoverIcon = ChartIcons.trash(ICON_SIZE, isHover);
			trash.setGraphic(hoverIcon);
		};
		trash.hoverProperty().addListener(hovered);
		return trash;
	}
}
