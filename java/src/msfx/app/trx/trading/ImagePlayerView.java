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
package msfx.app.trx.trading;

import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.chart.Series;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.ImageScale;
import msfx.app.trx.trading.image.Level;
import msfx.app.trx.trading.image.Sheet;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.View;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.util.Dates;

/**
 * The player of the images that the trading agent sees: the chart at the close of
 * a bar, then at the next one, and so on, without any position, over all the bars
 * of a series. The images are those of the training (see {@link TradingImages}),
 * in one color, with the sheets chosen put together.
 * <ul>
 * <li>At the top, one bar back, play or pause, one bar forward, the delay between
 * two images, a date to go to, and the time of the last bar of the image, which
 * the agent does not see; below, the sheets, each one shown or hidden.</li>
 * <li>In the middle, the image, drawn at the size of its space in pixels of the
 * screen, like a chart, and drawn again when the size changes. Never enlarged, so
 * its lines are one pixel wide. At its right, out of it, the change of each line of
 * the grid from the last close (see {@link LevelStrip}), which the agent does not
 * see.</li>
 * <li>At the bottom, a slider over all the bars.</li>
 * </ul>
 * The quotes are read once, in the background, when the view opens; then each
 * image is drawn when it is shown.
 *
 * @author Miquel Sas
 */
public class ImagePlayerView extends View {

	/**
	 * The delays offered, in milliseconds.
	 */
	private static final List<Integer> DELAYS = List.of(10, 20, 50, 100, 200, 500);
	/**
	 * The delay at the start, in milliseconds.
	 */
	private static final Integer DELAY = 200;
	/**
	 * The name of the thread that reads the quotes.
	 */
	private static final String THREAD = "IMAGE-PLAYER";
	/**
	 * The format of the times.
	 */
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
	/**
	 * The length of a date without its time.
	 */
	private static final int DATE_LENGTH = 10;
	/**
	 * The color of the strokes, a light gray.
	 */
	private static final int STROKE = 0xFFC8C8C8;
	/**
	 * The color of the pixels without a stroke.
	 */
	private static final int EMPTY = 0xFF18181C;
	/**
	 * The style of the space of the image, of its color, seen until it is drawn.
	 */
	private static final String AREA_STYLE = "-fx-background-color: rgb(24, 24, 28);";
	/**
	 * The style of the bars above and below the image.
	 */
	private static final String BAR_STYLE = "-fx-background-color: derive(-fx-background, -6%);";
	/**
	 * The color of the message of a problem, a muted red.
	 */
	private static final Color PROBLEM = Color.rgb(200, 90, 85);
	/**
	 * The color of the time shown.
	 */
	private static final Color STATUS = Color.rgb(60, 60, 60);
	/**
	 * The least width and height of an image, in pixels: with less, nothing is
	 * drawn.
	 */
	private static final int MINIMUM = 20;
	/**
	 * The space between the controls.
	 */
	private static final double GAP = 8;
	/**
	 * The space between the groups of controls.
	 */
	private static final double GROUP_GAP = 20;
	/**
	 * The width of the field of the date, in pixels.
	 */
	private static final double DATE_WIDTH = 140;

	/**
	 * The desktop, where the failures are reported.
	 */
	private final Desktop desktop;
	/**
	 * The timer that plays.
	 */
	private final Timeline timer = new Timeline();
	/**
	 * The format of the numbers of the bars.
	 */
	private final NumberFormat numberFormat;

	/**
	 * The button of one bar back.
	 */
	private final Button back = new Button();
	/**
	 * The button that plays or pauses.
	 */
	private final Button play = new Button();
	/**
	 * The button of one bar forward.
	 */
	private final Button forward = new Button();
	/**
	 * The delay between two images.
	 */
	private final ComboBox<Integer> delay = new ComboBox<>();
	/**
	 * The date to go to.
	 */
	private final TextField date = new TextField();
	/**
	 * The time and the number of the bar, or a message.
	 */
	private final Label status = new Label();
	/**
	 * The bar of the check boxes of the sheets.
	 */
	private final HBox sheetBar = new HBox(GAP * 2);
	/**
	 * The check boxes of the sheets, in order.
	 */
	private final List<CheckBox> sheetBoxes = new ArrayList<>();
	/**
	 * The space of the image.
	 */
	private final StackPane area = new StackPane();
	/**
	 * The image.
	 */
	private final ImageView imageView = new ImageView();
	/**
	 * The numbers of the grid, at the right of the image.
	 */
	private final LevelStrip strip;
	/**
	 * The slider over all the bars.
	 */
	private final Slider slider = new Slider();

	/**
	 * The painter of the images, null until the quotes are read.
	 */
	private ImagePainter painter;
	/**
	 * The bars of the series, null until the quotes are read.
	 */
	private BarSequence bars;
	/**
	 * The period of the bars, in milliseconds.
	 */
	private long period;
	/**
	 * The pixels of the image, of the size of its space, null until it is drawn.
	 */
	private WritableImage image;
	/**
	 * The bar shown.
	 */
	private int current;
	/**
	 * Whether the image is waiting to be drawn again.
	 */
	private boolean marked;
	/**
	 * Whether it is playing.
	 */
	private boolean playing;

	/**
	 * Creates the view and starts reading the quotes.
	 *
	 * @param desktop The desktop.
	 * @param db      The engine of the application database.
	 * @param choice  What the dialog prepared.
	 */
	public ImagePlayerView(Desktop desktop, DBEngine db, PlayerDialog.Choice choice) {
		super(createTitle(choice), new BorderPane());
		this.desktop = desktop;
		Session session = Session.getMaster();
		numberFormat = NumberFormat.getIntegerInstance(session.getLocale());
		strip = new LevelStrip(session.getLocale());

		BorderPane layout = (BorderPane) getContent();
		VBox top = createTop();
		layout.setTop(top);
		createArea();
		HBox.setHgrow(area, Priority.ALWAYS);
		HBox middle = new HBox(area, strip);
		middle.setMinSize(0, 0);
		layout.setCenter(middle);
		slider.setPadding(new Insets(GAP));
		slider.setStyle(BAR_STYLE);
		// The arrows of the keyboard move the slider a bar.
		slider.setBlockIncrement(1);
		ChangeListener<Number> moved = (observable, oldValue, newValue) -> sliderMoved();
		slider.valueProperty().addListener(moved);
		layout.setBottom(slider);
		timer.setCycleCount(Timeline.INDEFINITE);
		setDelay();

		setDisabled(true);
		showMessage(TRXTexts.Player.READING, STATUS);
		Runnable read = () -> read(db, choice);
		Thread thread = new Thread(read, THREAD);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * @param choice What the dialog prepared.
	 * @return The title of the view.
	 */
	private static String createTitle(PlayerDialog.Choice choice) {
		Session session = Session.getMaster();
		String text = session.getString(TRXTexts.Player.TITLE);
		StringBuilder title = new StringBuilder();
		title.append(text);
		title.append(" ");
		Series series = choice.series();
		title.append(series.serverId());
		title.append(" ");
		title.append(series.instrumentId());
		title.append(" ");
		title.append(series.timeFrameId());
		return title.toString();
	}

	/**
	 * Creates the two bars above the image: the controls, and the sheets.
	 *
	 * @return The bars.
	 */
	private VBox createTop() {
		Session session = Session.getMaster();
		prepare(back, PlayerIcons.back(), TRXTexts.Player.BACK, event -> step(-1));
		prepare(play, PlayerIcons.play(), TRXTexts.Player.PLAY, event -> setPlaying(!playing));
		prepare(forward, PlayerIcons.forward(), TRXTexts.Player.FORWARD, event -> step(1));
		HBox buttons = new HBox(2, back, play, forward);

		String delayText = session.getString(TRXTexts.Player.DELAY);
		delay.getItems().setAll(DELAYS);
		delay.setValue(DELAY);
		EventHandler<ActionEvent> delayChanged = event -> setDelay();
		delay.setOnAction(delayChanged);
		HBox delayBox = new HBox(GAP, new Label(delayText), delay);
		delayBox.setAlignment(Pos.CENTER_LEFT);

		String dateText = session.getString(TRXTexts.Player.DATE);
		String dateHint = session.getString(TRXTexts.Player.DATE_HINT);
		date.setPrefWidth(DATE_WIDTH);
		date.setTooltip(new Tooltip(dateHint));
		EventHandler<ActionEvent> dateGiven = event -> goToDate();
		date.setOnAction(dateGiven);
		HBox dateBox = new HBox(GAP, new Label(dateText), date);
		dateBox.setAlignment(Pos.CENTER_LEFT);

		HBox controls = new HBox(GROUP_GAP, buttons, delayBox, dateBox, status);
		controls.setAlignment(Pos.CENTER_LEFT);
		sheetBar.setAlignment(Pos.CENTER_LEFT);
		VBox top = new VBox(GAP, controls, sheetBar);
		top.setPadding(new Insets(GAP));
		top.setStyle(BAR_STYLE);
		return top;
	}

	/**
	 * Prepares a button with an icon.
	 *
	 * @param button The button.
	 * @param icon   The icon.
	 * @param hint   The text of its tooltip.
	 * @param action What it does.
	 */
	private static void prepare(Button button, Node icon, Text hint, EventHandler<ActionEvent> action) {
		Session session = Session.getMaster();
		String text = session.getString(hint);
		button.setGraphic(icon);
		button.setTooltip(new Tooltip(text));
		button.setOnAction(action);
	}

	/**
	 * Prepares the space of the image, drawn again when its size changes.
	 */
	private void createArea() {
		area.setStyle(AREA_STYLE);
		area.setMinSize(0, 0);
		imageView.setSmooth(false);
		// Out of the layout: its size follows the area, never the other way round.
		imageView.setManaged(false);
		area.getChildren().add(imageView);
		ChangeListener<Number> resized = (observable, oldSize, newSize) -> redraw();
		area.widthProperty().addListener(resized);
		area.heightProperty().addListener(resized);
	}

	/**
	 * Marks the image to be drawn, once, after what is happening now: the width and
	 * the height change one after another.
	 */
	private void redraw() {
		if (marked || painter == null) {
			return;
		}
		marked = true;
		Runnable draw = () -> drawImage();
		Platform.runLater(draw);
	}

	/**
	 * Reads the quotes and prepares the images, in the background, and gives them
	 * to the view.
	 *
	 * @param db     The engine of the application database.
	 * @param choice What the dialog prepared.
	 */
	private void read(DBEngine db, PlayerDialog.Choice choice) {
		Series series = choice.series();
		BarSequence sequence;
		long millis;
		try {
			QuotesBarSource source = new QuotesBarSource(db, series.serverId(), series.instrumentId(),
					series.timeFrameId());
			sequence = source.readSequence();
			millis = source.getPeriod().toMillis();
		} catch (SQLException exc) {
			String name = getClass().getName();
			Runnable report = () -> {
				showMessage(TRXTexts.Player.FAILED, PROBLEM);
				desktop.report(name, exc);
			};
			Platform.runLater(report);
			return;
		}
		double interval = choice.interval().doubleValue() / 100;
		ImagePainter created = TradingImages.createPainter(sequence, choice.bars(), interval);
		Runnable ready = () -> open(sequence, millis, created);
		Platform.runLater(ready);
	}

	/**
	 * Shows the first image, once the quotes are read, or says that there are too
	 * few.
	 *
	 * @param sequence The bars of the series.
	 * @param millis   The period of the bars, in milliseconds.
	 * @param created  The painter of the images.
	 */
	private void open(BarSequence sequence, long millis, ImagePainter created) {
		int first = created.getFirst();
		int last = created.getLast();
		if (first > last) {
			showMessage(TRXTexts.Player.TOO_SHORT, PROBLEM);
			return;
		}
		bars = sequence;
		period = millis;
		painter = created;
		Session session = Session.getMaster();
		EventHandler<ActionEvent> sheetChanged = event -> redraw();
		for (ImageObject object : created.getObjects()) {
			String text = session.getString(object.getName());
			CheckBox box = new CheckBox(text);
			box.setSelected(true);
			box.setOnAction(sheetChanged);
			sheetBoxes.add(box);
			sheetBar.getChildren().add(box);
		}
		setDisabled(false);
		current = first;
		// The most first: the slider never holds a value beyond it.
		slider.setMax(last);
		slider.setMin(first);
		go(first);
	}

	/**
	 * @param disabled True to disable the controls.
	 */
	private void setDisabled(boolean disabled) {
		for (Node node : List.of(back, play, forward, delay, date, sheetBar, slider)) {
			node.setDisable(disabled);
		}
	}

	/**
	 * Shows a message in the place of the time.
	 *
	 * @param text  The message.
	 * @param color Its color.
	 */
	private void showMessage(Text text, Color color) {
		Session session = Session.getMaster();
		String message = session.getString(text);
		status.setText(message);
		status.setTextFill(color);
	}

	/**
	 * Goes to a bar and shows its image, with its time and its number.
	 *
	 * @param index The bar, taken to the nearest one with an image.
	 */
	private void go(int index) {
		int last = painter.getLast();
		current = Math.clamp(index, painter.getFirst(), last);
		slider.setValue(current);
		redraw();
		long millis = Slots.timeOf(bars.getSlot(current), period);
		LocalDateTime time = Dates.fromEpochMilli(millis);
		StringBuilder text = new StringBuilder();
		text.append(TIME_FORMAT.format(time));
		text.append(" UTC, ");
		text.append(numberFormat.format(current));
		text.append(" / ");
		text.append(numberFormat.format(last));
		status.setText(text.toString());
		status.setTextFill(STATUS);
	}

	/**
	 * Goes to the bar of the slider, when the user moves it.
	 */
	private void sliderMoved() {
		int index = (int) Math.round(slider.getValue());
		if (painter != null && index != current) {
			go(index);
		}
	}

	/**
	 * Moves some bars and pauses.
	 *
	 * @param count The bars, negative to go back.
	 */
	private void step(int count) {
		setPlaying(false);
		go(current + count);
	}

	/**
	 * Goes to the date written, or says how it is written.
	 */
	private void goToDate() {
		String text = date.getText().trim();
		LocalDateTime time;
		try {
			if (text.length() <= DATE_LENGTH) {
				LocalDate day = LocalDate.parse(text);
				time = day.atStartOfDay();
			} else {
				time = LocalDateTime.parse(text, TIME_FORMAT);
			}
		} catch (DateTimeException exc) {
			setPlaying(false);
			showMessage(TRXTexts.Player.DATE_HINT, PROBLEM);
			return;
		}
		long millis = Dates.toEpochMilli(time);
		int found = find(millis);
		go(found);
	}

	/**
	 * @param millis A time, in UTC milliseconds since the epoch.
	 * @return The first bar that starts then or later, the one after the last if
	 *         there is none.
	 */
	private int find(long millis) {
		int from = 0;
		int to = bars.size();
		while (from < to) {
			int middle = (from + to) >>> 1;
			long time = Slots.timeOf(bars.getSlot(middle), period);
			if (time < millis) {
				from = middle + 1;
			} else {
				to = middle;
			}
		}
		return from;
	}

	/**
	 * Plays or pauses.
	 *
	 * @param playing True to play.
	 */
	private void setPlaying(boolean playing) {
		if (this.playing == playing) {
			return;
		}
		this.playing = playing;
		Session session = Session.getMaster();
		Node icon = playing ? PlayerIcons.pause() : PlayerIcons.play();
		Text hint = playing ? TRXTexts.Player.PAUSE : TRXTexts.Player.PLAY;
		String text = session.getString(hint);
		play.setGraphic(icon);
		play.getTooltip().setText(text);
		if (playing) {
			timer.playFromStart();
		} else {
			timer.stop();
		}
	}

	/**
	 * Sets the delay chosen to the timer, going on if it plays.
	 */
	private void setDelay() {
		timer.stop();
		javafx.util.Duration interval = javafx.util.Duration.millis(delay.getValue());
		EventHandler<ActionEvent> tick = event -> playNext();
		KeyFrame frame = new KeyFrame(interval, tick);
		timer.getKeyFrames().setAll(frame);
		if (playing) {
			timer.playFromStart();
		}
	}

	/**
	 * Goes to the next bar while it plays, and pauses at the last one, or when the
	 * view has been closed.
	 */
	private void playNext() {
		boolean gone = getContent().getScene() == null;
		if (gone || current == painter.getLast()) {
			setPlaying(false);
			return;
		}
		go(current + 1);
	}

	/**
	 * Draws the image of the bar at the size of its space, in pixels of the screen,
	 * the sheets chosen put together: a pixel with a stroke in any of them. And the
	 * numbers of their levels.
	 */
	private void drawImage() {
		marked = false;
		Scene scene = area.getScene();
		if (scene == null || scene.getWindow() == null) {
			return;
		}
		double screen = scene.getWindow().getOutputScaleX();
		int width = (int) Math.floor(area.getWidth() * screen);
		int height = (int) Math.floor(area.getHeight() * screen);
		if (width < MINIMUM || height < MINIMUM) {
			return;
		}
		int[] pixels = new int[width * height];
		Arrays.fill(pixels, EMPTY);
		List<Sheet> sheets = painter.draw(current, width, height);
		ImageScale scale = painter.createScale(current, width, height);
		List<ImageObject> objects = painter.getObjects();
		List<Level> levels = new ArrayList<>();
		for (int i = 0; i < sheets.size(); i++) {
			CheckBox box = sheetBoxes.get(i);
			if (box.isSelected()) {
				Sheet sheet = sheets.get(i);
				sheet.paint(pixels, STROKE);
				ImageObject object = objects.get(i);
				levels.addAll(object.getLevels(scale));
			}
		}
		if (image == null || image.getWidth() != width || image.getHeight() != height) {
			image = new WritableImage(width, height);
			imageView.setImage(image);
		}
		// A pixel of the image for each one of the screen.
		imageView.setFitWidth(width / screen);
		imageView.setFitHeight(height / screen);
		image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
		strip.draw(levels, screen);
	}
}
