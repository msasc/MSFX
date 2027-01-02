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
package msfx.lib.trade.ui.trading;

import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.image.ImageObject;
import msfx.lib.trade.image.ImagePainter;
import msfx.lib.trade.image.TradingImages;
import msfx.lib.trade.market.BarSequence;
import msfx.lib.trade.market.QuotesBarSource;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.market.Slots;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.View;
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
 * <li>In the middle, the image (see {@link ImagePane}).</li>
 * <li>At the bottom, a slider over all the bars.</li>
 * </ul>
 * The quotes are read once, in the background, when the view opens; then each
 * image is drawn when it is shown.
 *
 * @author Miquel Sas
 */
public class ImagePlayerView extends View {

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
	 * What plays.
	 */
	private final PlayTimer timer;
	/**
	 * The format of the numbers of the bars.
	 */
	private final NumberFormat numberFormat;

	/**
	 * The button of one bar back.
	 */
	private final Button back = new Button();
	/**
	 * The button of one bar forward.
	 */
	private final Button forward = new Button();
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
	 * The check box of the sheet of each object.
	 */
	private final Map<ImageObject, CheckBox> sheetBoxes = new LinkedHashMap<>();
	/**
	 * The image, with the numbers of its grid.
	 */
	private final ImagePane imagePane;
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
	 * The bar shown.
	 */
	private int current;

	/**
	 * Creates the view and starts reading the quotes.
	 *
	 * @param desktop  The desktop.
	 * @param database The database of the trading.
	 * @param choice   What the dialog prepared.
	 */
	public ImagePlayerView(Desktop desktop, TradeDatabase database, PlayerDialog.Choice choice) {
		super(createTitle(choice), new BorderPane());
		this.desktop = desktop;
		Session session = Session.getMaster();
		numberFormat = NumberFormat.getIntegerInstance(session.getLocale());
		imagePane = new ImagePane(session.getLocale());

		Runnable next = () -> playNext();
		timer = new PlayTimer(next);

		BorderPane layout = (BorderPane) getContent();
		VBox top = createTop();
		layout.setTop(top);
		layout.setCenter(imagePane);
		slider.setPadding(new Insets(GAP));
		slider.setStyle(BAR_STYLE);
		// The arrows of the keyboard move the slider a bar.
		slider.setBlockIncrement(1);
		ChangeListener<Number> moved = (observable, oldValue, newValue) -> sliderMoved();
		slider.valueProperty().addListener(moved);
		layout.setBottom(slider);

		setDisabled(true);
		showMessage(TradeTexts.Player.READING, STATUS);
		Runnable read = () -> read(database, choice);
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
		String text = session.getString(TradeTexts.Player.TITLE);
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
		PlayTimer.prepare(back, PlayerIcons.back(), TradeTexts.Player.BACK, event -> step(-1));
		PlayTimer.prepare(forward, PlayerIcons.forward(), TradeTexts.Player.FORWARD, event -> step(1));
		HBox buttons = new HBox(2, back, timer.getButton(), forward);

		String dateText = session.getString(TradeTexts.Player.DATE);
		String dateHint = session.getString(TradeTexts.Player.DATE_HINT);
		date.setPrefWidth(DATE_WIDTH);
		date.setTooltip(new Tooltip(dateHint));
		EventHandler<ActionEvent> dateGiven = event -> goToDate();
		date.setOnAction(dateGiven);
		HBox dateBox = new HBox(GAP, new Label(dateText), date);
		dateBox.setAlignment(Pos.CENTER_LEFT);

		HBox controls = new HBox(GROUP_GAP, buttons, timer.getDelayBox(), dateBox, status);
		controls.setAlignment(Pos.CENTER_LEFT);
		sheetBar.setAlignment(Pos.CENTER_LEFT);
		VBox top = new VBox(GAP, controls, sheetBar);
		top.setPadding(new Insets(GAP));
		top.setStyle(BAR_STYLE);
		return top;
	}

	/**
	 * Reads the quotes and prepares the images, in the background, and gives them
	 * to the view.
	 *
	 * @param database The database of the trading.
	 * @param choice   What the dialog prepared.
	 */
	private void read(TradeDatabase database, PlayerDialog.Choice choice) {
		Series series = choice.series();
		BarSequence sequence;
		long millis;
		try {
			QuotesBarSource source = new QuotesBarSource(database, series.serverId(), series.instrumentId(),
					series.timeFrameId());
			sequence = source.readSequence();
			millis = source.getPeriod().toMillis();
		} catch (SQLException exc) {
			String name = getClass().getName();
			Runnable report = () -> {
				showMessage(TradeTexts.Player.FAILED, PROBLEM);
				desktop.report(name, exc);
			};
			Platform.runLater(report);
			return;
		}
		ImagePainter created = TradingImages.createMarketPainter(sequence, choice.images());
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
			showMessage(TradeTexts.Player.TOO_SHORT, PROBLEM);
			return;
		}
		bars = sequence;
		period = millis;
		painter = created;
		imagePane.setPainter(created);
		Session session = Session.getMaster();
		EventHandler<ActionEvent> sheetChanged = event -> showImage();
		for (ImageObject object : created.getObjects()) {
			String text = session.getString(object.getName());
			CheckBox box = new CheckBox(text);
			box.setSelected(true);
			box.setOnAction(sheetChanged);
			sheetBoxes.put(object, box);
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
		for (Node node : List.of(back, timer.getButton(), forward, timer.getDelayBox(), date, sheetBar, slider)) {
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
		showImage();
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
		timer.setPlaying(false);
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
			timer.setPlaying(false);
			showMessage(TradeTexts.Player.DATE_HINT, PROBLEM);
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
	 * Goes to the next bar while it plays, and pauses at the last one, or when the
	 * view has been closed.
	 */
	private void playNext() {
		boolean gone = getContent().getScene() == null;
		if (gone || current == painter.getLast()) {
			timer.setPlaying(false);
			return;
		}
		go(current + 1);
	}

	/**
	 * Shows the image of the bar, with the sheets chosen and no position.
	 */
	private void showImage() {
		Predicate<ImageObject> chosen = object -> sheetBoxes.get(object).isSelected();
		imagePane.show(current, null, chosen);
	}
}
