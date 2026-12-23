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
package msfx.lib.ui.chart;

import java.io.File;
import java.io.IOException;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.image.WritablePixelFormat;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.RowConstraints;
import javafx.scene.transform.Transform;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Callback;
import msfx.lib.app.LibTexts;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.md.Record;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.View;
import msfx.lib.ui.chart.drawings.DrawingKind;
import msfx.lib.ui.chart.forecast.ForecastDialog;
import msfx.lib.ui.chart.forecast.ForecastModel;
import msfx.lib.ui.chart.forecast.ForecastModels;
import msfx.lib.ui.chart.forecast.Forecaster;
import msfx.lib.ui.chart.icons.ChartIcons;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.ui.chart.indicators.ParameterDialog;
import msfx.lib.ui.chart.series.ChartType;
import msfx.lib.util.Images;

/**
 * The view of a chart, placed in the docks. First stage, a skeleton: a toolbar
 * on top, with the type of chart, the price scale, the scroll bar of the
 * position and the information of a bar, and under it a single pane
 * with the bars of one series, its price axis at the right and its time axis
 * under it, the corner under the price axis empty.
 *
 * @author Miquel Sas
 */
public class ChartView extends View {

	/**
	 * The size of the icons of the toolbar, in pixels.
	 */
	private static final double ICON_SIZE = 16;
	/**
	 * The space between the controls of the toolbar, in pixels.
	 */
	private static final double TOOLBAR_SPACING = 4;
	/**
	 * The smallest width of the scroll bar, in pixels, so it never disappears.
	 */
	private static final double MIN_SCROLL_WIDTH = 80;
	/**
	 * The space at each side of the hint of the ruler, besides the spacing of
	 * the toolbar, so it does not run into the information of the bar.
	 */
	private static final double HINT_MARGIN = 8;

	/**
	 * Keeps the scroll bar and the chart in step: the scroll bar follows the
	 * chart after each redraw, its thumb the share of the series visible and
	 * its value the position; moving the scroll bar moves the chart. A flag
	 * keeps the update from the chart from moving the chart back.
	 */
	private static class ScrollSync {
		/**
		 * The scroll bar, from 0 to 1.
		 */
		private final ScrollBar scroll;
		/**
		 * The pane.
		 */
		private final ChartPane pane;
		/**
		 * Whether the scroll bar is being updated from the chart.
		 */
		private boolean following = false;

		/**
		 * @param scroll The scroll bar, from 0 to 1.
		 * @param pane   The pane.
		 */
		ScrollSync(ScrollBar scroll, ChartPane pane) {
			this.scroll = scroll;
			this.pane = pane;
		}

		/**
		 * Updates the scroll bar from the chart: the thumb is the share visible,
		 * a click on the track moves a page and an arrow a tenth of a page.
		 */
		void follow() {
			double fraction = pane.getVisibleFraction();
			double position = pane.getPosition();
			// A page in units of the position: the visible part over the part
			// that can move, the whole range when everything is visible.
			double page = fraction < 1 ? fraction / (1 - fraction) : 1;
			following = true;
			scroll.setVisibleAmount(fraction);
			scroll.setBlockIncrement(page);
			scroll.setUnitIncrement(page / 10);
			scroll.setValue(position);
			following = false;
		}

		/**
		 * Moves the chart when the scroll bar moves, unless it is following the
		 * chart.
		 *
		 * @param position The position of the scroll bar, from 0 to 1.
		 */
		void moved(double position) {
			if (following) {
				return;
			}
			pane.setPosition(position);
		}
	}

	/**
	 * A cell of the drop-down of the type of chart: the icon of the type, with
	 * its name as a tooltip.
	 */
	private static class TypeCell extends ListCell<ChartType> {
		/**
		 * Creates the cell.
		 */
		TypeCell() {
		}

		/**
		 * Shows the icon of the type, or nothing in an empty cell.
		 *
		 * @param type  The type.
		 * @param empty Whether the cell is empty.
		 */
		@Override
		protected void updateItem(ChartType type, boolean empty) {
			super.updateItem(type, empty);
			setText(null);
			if (empty || type == null) {
				setGraphic(null);
				setTooltip(null);
				return;
			}
			Node icon = icon(type);
			String text = text(type);
			setGraphic(icon);
			setTooltip(new Tooltip(text));
		}
	}

	/**
	 * Creates the view of the bars of a series.
	 *
	 * @param desktop The desktop, to report the exceptions of the chart.
	 * @param title   The title.
	 * @param source  The source of the bars.
	 * @param mode    The slots of the time axis, all or only those with a bar.
	 * @param models  The models that forecast the series, given by the
	 *                application, or {@link ForecastModels#none()}.
	 */
	public ChartView(Desktop desktop, String title, BarSource source, TimeAxisMode mode, ForecastModels models) {
		super(title, layout(desktop, new ChartPane(desktop, source, mode), title, models));
	}

	/**
	 * Lays out the toolbar on top and, under it, the pane in a grid of two by
	 * two: the pane and its price axis, the time axis and an empty corner below.
	 * The pane takes the space left by the axes, and opens the menu of the chart
	 * with the secondary button.
	 *
	 * @param desktop The desktop, to report the exceptions of the menu.
	 * @param pane    The pane.
	 * @param title   The title of the view, the name of the series.
	 * @param models  The models that forecast the series.
	 * @return The layout, the content of the view.
	 */
	private static BorderPane layout(Desktop desktop, ChartPane pane, String title, ForecastModels models) {
		PriceAxis priceAxis = pane.getPriceAxis();
		TimeAxis timeAxis = pane.getTimeAxis();
		Pane corner = new Pane();
		corner.setBackground(ChartStyle.background());
		GridPane grid = new GridPane();
		grid.add(pane, 0, 0);
		grid.add(priceAxis, 1, 0);
		grid.add(timeAxis, 0, 1);
		grid.add(corner, 1, 1);
		ColumnConstraints chartColumn = new ColumnConstraints();
		chartColumn.setHgrow(Priority.ALWAYS);
		ColumnConstraints axisColumn = new ColumnConstraints();
		RowConstraints chartRow = new RowConstraints();
		chartRow.setVgrow(Priority.ALWAYS);
		RowConstraints axisRow = new RowConstraints();
		grid.getColumnConstraints().addAll(chartColumn, axisColumn);
		grid.getRowConstraints().addAll(chartRow, axisRow);

		ContextMenu menu = createMenu(desktop, pane, grid, title, models);
		EventHandler<ContextMenuEvent> menuRequested = event -> {
			menu.show(pane, event.getScreenX(), event.getScreenY());
			event.consume();
		};
		pane.setOnContextMenuRequested(menuRequested);

		HBox toolbar = createToolBar(pane);
		BorderPane layout = new BorderPane();
		layout.setTop(toolbar);
		layout.setCenter(grid);
		return layout;
	}

	/**
	 * Creates the toolbar, a row of controls on a shade of the background of
	 * the chart: the drop-down of the type of chart, bars by default; the button
	 * that switches the price scale between logarithmic and linear, showing the
	 * current one; the scroll bar that pans the chart, taking the rest of the
	 * width; the hint of the ruler, only while it is active; and at the right
	 * the information of the bar under the mouse, or of the last one shown, its
	 * time and its prices. A row and not a JavaFX tool bar, which does not let a
	 * control grow into the free space. The hint is the one of the tool active,
	 * the ruler or the forecast.
	 *
	 * @param pane The pane that the controls change.
	 * @return The toolbar.
	 */
	private static HBox createToolBar(ChartPane pane) {
		Session session = Session.getMaster();
		ComboBox<ChartType> types = new ComboBox<>();
		types.getItems().setAll(ChartType.values());
		types.setValue(ChartType.BAR);
		Callback<ListView<ChartType>, ListCell<ChartType>> cellFactory = list -> new TypeCell();
		types.setCellFactory(cellFactory);
		types.setButtonCell(new TypeCell());
		String tooltip = session.getString(LibTexts.Chart.TYPE);
		types.setTooltip(new Tooltip(tooltip));
		ChangeListener<ChartType> typeChanged = (observable, oldType, newType) -> pane.setChartType(newType);
		types.valueProperty().addListener(typeChanged);

		Button scale = new Button();
		scale.setFont(ChartStyle.FONT);
		String scaleTooltip = session.getString(LibTexts.Chart.SCALE);
		scale.setTooltip(new Tooltip(scaleTooltip));
		PriceScale.Type initialType = pane.getScaleType();
		String initialText = scaleText(initialType);
		scale.setText(initialText);
		EventHandler<ActionEvent> toggleScale = event -> {
			PriceScale.Type current = pane.getScaleType();
			PriceScale.Type next = switch (current) {
				case LOGARITHMIC:
					yield PriceScale.Type.LINEAR;
				case LINEAR:
					yield PriceScale.Type.LOGARITHMIC;
			};
			pane.setScaleType(next);
			String text = scaleText(next);
			scale.setText(text);
		};
		scale.setOnAction(toggleScale);

		ScrollBar scroll = new ScrollBar();
		scroll.setOrientation(Orientation.HORIZONTAL);
		scroll.setMin(0);
		scroll.setMax(1);
		scroll.setMinWidth(MIN_SCROLL_WIDTH);
		scroll.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(scroll, Priority.ALWAYS);
		String thumbSheet = thumbStyleSheet();
		scroll.getStylesheets().add(thumbSheet);
		String scrollTooltip = session.getString(LibTexts.Chart.SCROLL);
		scroll.setTooltip(new Tooltip(scrollTooltip));
		ScrollSync sync = new ScrollSync(scroll, pane);
		ChangeListener<Number> scrolled = (observable, oldValue, newValue) -> sync.moved(newValue.doubleValue());
		scroll.valueProperty().addListener(scrolled);
		Runnable followChart = () -> sync.follow();
		pane.setOnRedraw(followChart);

		Label toolHint = pane.getToolHint();
		Insets hintMargin = new Insets(0, HINT_MARGIN, 0, HINT_MARGIN);
		HBox.setMargin(toolHint, hintMargin);
		BarInfo barInfo = pane.getBarInfo();
		HBox toolbar = new HBox(types, scale, scroll, toolHint, barInfo);
		toolbar.setAlignment(Pos.CENTER_LEFT);
		toolbar.setSpacing(TOOLBAR_SPACING);
		String style = ChartStyle.controlStyle();
		toolbar.setStyle(style);
		return toolbar;
	}

	/**
	 * Creates the menu of the chart, opened with the secondary button over the
	 * pane, so the objects that can be installed take no space from the chart:
	 * for now the indicators, one item per kind, which asks for the parameters
	 * of the kind and installs it; the tools: the ruler, which measures from one
	 * point of the chart to another, and the forecast of a model chosen among
	 * those trained on the series, from a bar chosen with a click; the
	 * drawings, one item per kind, which activates the tool that places it; the
	 * objects of the chart, the bars, the indicators, the forecast and the
	 * drawings, listed in a dialog where they can be hidden or shown, and all
	 * but the bars removed; and the image of the chart, saved to a file. The
	 * menu has the muted colors of the toolbar.
	 *
	 * @param desktop The desktop, to report the exceptions of the menu.
	 * @param pane    The pane where the objects are installed.
	 * @param chart   The node of the image, the pane with its axes.
	 * @param title   The title of the view, the name of the series.
	 * @param models  The models that forecast the series.
	 * @return The menu.
	 */
	private static ContextMenu createMenu(Desktop desktop, ChartPane pane, Node chart, String title,
			ForecastModels models) {
		Session session = Session.getMaster();
		String indicatorsText = session.getString(LibTexts.Chart.MENU_INDICATORS);
		Menu indicators = new Menu(indicatorsText);
		for (IndicatorKind kind : IndicatorKind.values()) {
			Text kindName = kind.getName();
			String name = session.getString(kindName);
			MenuItem item = new MenuItem(name);
			EventHandler<ActionEvent> install = event -> {
				Window owner = pane.getScene().getWindow();
				Record values = ParameterDialog.ask(owner, kind);
				if (values != null) {
					pane.installIndicator(kind, values);
				}
			};
			item.setOnAction(install);
			indicators.getItems().add(item);
		}

		String toolsText = session.getString(LibTexts.Chart.MENU_TOOLS);
		Menu tools = new Menu(toolsText);
		String rulerText = session.getString(LibTexts.Chart.TOOL_RULER);
		MenuItem ruler = new MenuItem(rulerText);
		EventHandler<ActionEvent> activateRuler = event -> pane.activateRuler();
		ruler.setOnAction(activateRuler);
		tools.getItems().add(ruler);
		String forecastText = session.getString(LibTexts.Chart.TOOL_FORECAST);
		MenuItem forecast = new MenuItem(forecastText);
		EventHandler<ActionEvent> chooseForecast = event -> chooseForecast(desktop, pane, models);
		forecast.setOnAction(chooseForecast);
		tools.getItems().add(forecast);

		String drawingsText = session.getString(LibTexts.Chart.MENU_DRAWINGS);
		Menu drawings = new Menu(drawingsText);
		for (DrawingKind kind : DrawingKind.values()) {
			Text kindName = kind.getName();
			String name = session.getString(kindName);
			MenuItem item = new MenuItem(name);
			EventHandler<ActionEvent> activate = event -> pane.activateDrawing(kind);
			item.setOnAction(activate);
			drawings.getItems().add(item);
		}

		String objectsText = session.getString(LibTexts.Chart.OBJECTS);
		MenuItem objects = new MenuItem(objectsText);
		EventHandler<ActionEvent> showObjects = event -> {
			Window owner = pane.getScene().getWindow();
			ChartObjectsDialog.show(owner, pane, title);
		};
		objects.setOnAction(showObjects);

		String saveText = session.getString(LibTexts.Chart.MENU_SAVE_IMAGE);
		MenuItem save = new MenuItem(saveText);
		EventHandler<ActionEvent> saveImage = event -> saveImage(desktop, chart, title);
		save.setOnAction(saveImage);

		ContextMenu menu = new ContextMenu(indicators, tools, drawings, new SeparatorMenuItem(), objects,
				new SeparatorMenuItem(), save);
		String style = ChartStyle.controlStyle();
		menu.setStyle(style);
		return menu;
	}

	/**
	 * Lists the models trained on the series, asks for one and installs its
	 * forecast, whose tool waits for the click of a bar. Without models, says
	 * so. An exception listing or opening the models is reported.
	 *
	 * @param desktop The desktop, to report an exception.
	 * @param pane    The pane where the forecast is installed.
	 * @param models  The models that forecast the series.
	 */
	private static void chooseForecast(Desktop desktop, ChartPane pane, ForecastModels models) {
		Session session = Session.getMaster();
		Window owner = pane.getScene().getWindow();
		String source = ChartView.class.getName();
		List<ForecastModel> listed;
		try {
			listed = models.list();
		} catch (Exception exc) {
			desktop.report(source, exc);
			return;
		}
		if (listed.isEmpty()) {
			String message = session.getString(LibTexts.Chart.FORECAST_NO_MODELS);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(owner);
			String title = session.getString(LibTexts.Chart.TOOL_FORECAST);
			alert.setTitle(title);
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		ForecastDialog.Choice choice = ForecastDialog.ask(owner, listed);
		if (choice == null) {
			return;
		}
		ForecastModel model = choice.model();
		Forecaster forecaster;
		try {
			forecaster = models.open(model);
		} catch (Exception exc) {
			desktop.report(source, exc);
			return;
		}
		pane.installForecast(model, forecaster, choice.shadePeriods());
	}

	/**
	 * Saves the image of the chart, the pane with its axes, to a PNG file chosen
	 * in a dialog, named after the series by default. The image has the pixels
	 * of the screen: the snapshot is scaled by the render scale of the window.
	 * The mouse lines are not in it, since the mouse has left the pane for the
	 * dialog. An exception writing the file is reported.
	 *
	 * @param desktop The desktop, to report an exception.
	 * @param chart   The node of the image, the pane with its axes.
	 * @param title   The title of the view, the name of the series.
	 */
	private static void saveImage(Desktop desktop, Node chart, String title) {
		Session session = Session.getMaster();
		FileChooser chooser = new FileChooser();
		String dialogTitle = session.getString(LibTexts.Chart.SAVE_IMAGE_TITLE);
		chooser.setTitle(dialogTitle);
		String filterText = session.getString(LibTexts.Chart.SAVE_IMAGE_FILTER);
		FileChooser.ExtensionFilter filter = new FileChooser.ExtensionFilter(filterText, "*.png");
		chooser.getExtensionFilters().add(filter);
		StringBuilder name = new StringBuilder();
		name.append(title);
		name.append(".png");
		chooser.setInitialFileName(name.toString());
		Window owner = chart.getScene().getWindow();
		File file = chooser.showSaveDialog(owner);
		if (file == null) {
			return;
		}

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
		try {
			Images.writePNG(file, width, height, argb);
		} catch (IOException exc) {
			desktop.report(ChartView.class.getName(), exc);
		}
	}

	/**
	 * Returns the style sheet of the thumb of the scroll bar, as a data URL: an
	 * inline style reaches only the scroll bar, not its thumb, which a sheet
	 * selects. The thumb gets a little more contrast than the other controls.
	 *
	 * @return The data URL of the sheet.
	 */
	private static String thumbStyleSheet() {
		StringBuilder css = new StringBuilder();
		css.append(".scroll-bar > .thumb { -fx-background-color: ");
		css.append(ChartStyle.toCSS(ChartStyle.THUMB));
		css.append("; -fx-background-insets: 2; -fx-background-radius: 3; } ");
		css.append(".scroll-bar > .thumb:hover, .scroll-bar > .thumb:pressed { -fx-background-color: ");
		css.append(ChartStyle.toCSS(ChartStyle.THUMB_HOVER));
		css.append("; }");
		byte[] bytes = css.toString().getBytes(StandardCharsets.UTF_8);
		String encoded = Base64.getEncoder().encodeToString(bytes);
		StringBuilder url = new StringBuilder();
		url.append("data:text/css;base64,");
		url.append(encoded);
		return url.toString();
	}

	/**
	 * @param type A type of chart.
	 * @return A new node with the icon of the type.
	 */
	static Node icon(ChartType type) {
		Node icon = switch (type) {
			case LINE:
				yield ChartIcons.line(ICON_SIZE);
			case BAR:
				yield ChartIcons.bar(ICON_SIZE);
			case CANDLE:
				yield ChartIcons.candle(ICON_SIZE);
		};
		return icon;
	}

	/**
	 * @param type A type of price scale.
	 * @return The text of the button of the scale for the type, Log or Lin, in
	 *         the language of the session.
	 */
	private static String scaleText(PriceScale.Type type) {
		Session session = Session.getMaster();
		Text scaleText = switch (type) {
			case LOGARITHMIC:
				yield LibTexts.Chart.SCALE_LOG;
			case LINEAR:
				yield LibTexts.Chart.SCALE_LIN;
		};
		String text = session.getString(scaleText);
		return text;
	}

	/**
	 * @param type A type of chart.
	 * @return The name of the type, in the language of the session.
	 */
	private static String text(ChartType type) {
		Session session = Session.getMaster();
		Text typeText = switch (type) {
			case LINE:
				yield LibTexts.Chart.TYPE_LINE;
			case BAR:
				yield LibTexts.Chart.TYPE_BAR;
			case CANDLE:
				yield LibTexts.Chart.TYPE_CANDLE;
		};
		String text = session.getString(typeText);
		return text;
	}
}
