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

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.chart.Series;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.ImagePosition;
import msfx.app.trx.trading.image.RangeUnit;
import msfx.app.trx.trading.position.EndReason;
import msfx.app.trx.trading.position.Position;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.app.trx.trading.position.TradingCosts;
import msfx.app.trx.training.TaskGenerateForecastData;
import msfx.app.trx.training.TrainingFolders;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.View;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.util.Dates;

/**
 * A session of someone who trades on the images of the agent, in its training
 * period (see {@link PracticeSession}). What is common to a person and to the
 * monkey:
 * <ul>
 * <li>At the top, play or pause, one bar forward, the delay, the controls of each
 * view, and a message; below, how the trade and the session are going (see
 * {@link PracticeBar}).</li>
 * <li>In the middle, the image (see {@link ImagePane}), and over it the entry and
 * the orders of the position.</li>
 * </ul>
 * The quotes are read once, in the background, when the view opens. The session
 * leaves its files in the runs of the trading (see {@link PracticeFiles}).
 *
 * @author Miquel Sas
 */
abstract class PracticeView extends View {

	/**
	 * The name of the thread that reads the quotes.
	 */
	private static final String THREAD = "PRACTICE";
	/**
	 * The format of the dates told at the end.
	 */
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
	/**
	 * The style of the bars above and below the image.
	 */
	private static final String BAR_STYLE = "-fx-background-color: derive(-fx-background, -6%);";
	/**
	 * The color of the stop loss, a muted red.
	 */
	private static final Color LOSS = Color.rgb(205, 105, 98);
	/**
	 * The color of the stop profit, a muted green.
	 */
	private static final Color PROFIT = Color.rgb(105, 170, 115);
	/**
	 * The color of the entry, a muted blue.
	 */
	private static final Color ENTRY = Color.rgb(125, 155, 195);
	/**
	 * The space between the controls.
	 */
	private static final double GAP = 8;
	/**
	 * The space between the groups of controls.
	 */
	static final double GROUP_GAP = 20;

	/**
	 * The desktop, where the failures are reported.
	 */
	private final Desktop desktop;
	/**
	 * What was chosen in the dialog.
	 */
	private final PlayerDialog.Choice choice;
	/**
	 * The costs of the instrument.
	 */
	private final TradingParameters parameters;
	/**
	 * What plays.
	 */
	final PlayTimer timer;
	/**
	 * The format of the percentages, always with their sign.
	 */
	private final DecimalFormat percentFormat;
	/**
	 * The format of the numbers of bars and trades.
	 */
	final NumberFormat numberFormat;

	/**
	 * The button of one bar forward.
	 */
	final Button forward = new Button();
	/**
	 * What to do now, or what has happened.
	 */
	final Label message = new Label();
	/**
	 * How the session is going.
	 */
	final PracticeBar practiceBar;
	/**
	 * The image, with the numbers of its grid.
	 */
	final ImagePane imagePane;
	/**
	 * The line of the entry.
	 */
	private final OrderLine entryLine = new OrderLine(ENTRY, false);
	/**
	 * The line of the stop loss.
	 */
	final OrderLine lossLine = new OrderLine(LOSS, true);
	/**
	 * The line of the stop profit.
	 */
	final OrderLine profitLine = new OrderLine(PROFIT, true);

	/**
	 * The session, null until the quotes are read.
	 */
	PracticeSession practice;
	/**
	 * The files of the session, null until the quotes are read.
	 */
	private PracticeFiles files;
	/**
	 * Whether the session has ended.
	 */
	private boolean finished;

	/**
	 * What the thread that reads the quotes prepares.
	 *
	 * @param practice The session, or null if the series has too few bars.
	 * @param files    Its files.
	 * @param painter  The painter of its images.
	 */
	private record Prepared(PracticeSession practice, PracticeFiles files, ImagePainter painter) {
	}

	/**
	 * Creates the view, without its controls. Whoever extends it opens it when it is
	 * complete (see {@link #open}).
	 *
	 * @param desktop    The desktop.
	 * @param title      The start of the title, followed by the series.
	 * @param choice     The series, and how its images are.
	 * @param parameters The costs of the instrument of the series.
	 */
	PracticeView(Desktop desktop, Text title, PlayerDialog.Choice choice, TradingParameters parameters) {
		super(createTitle(title, choice.series()), new BorderPane());
		this.desktop = desktop;
		this.choice = choice;
		this.parameters = parameters;
		Session session = Session.getMaster();
		Locale locale = session.getLocale();
		numberFormat = NumberFormat.getIntegerInstance(locale);
		percentFormat = PracticeBar.createResultFormat(locale);
		practiceBar = new PracticeBar(locale);
		imagePane = new ImagePane(locale);
		imagePane.getOverlay().getChildren().addAll(entryLine, lossLine, profitLine);
		Runnable next = () -> playNext();
		timer = new PlayTimer(next);
	}

	/**
	 * @param start  The start of the title.
	 * @param series The series.
	 * @return The title of the view.
	 */
	private static String createTitle(Text start, Series series) {
		Session session = Session.getMaster();
		String text = session.getString(start);
		StringBuilder title = new StringBuilder();
		title.append(text);
		title.append(" ");
		title.append(series.serverId());
		title.append(" ");
		title.append(series.instrumentId());
		title.append(" ");
		title.append(series.timeFrameId());
		return title.toString();
	}

	/**
	 * Completes the view and starts reading the quotes.
	 *
	 * @param db     The engine of the application database.
	 * @param groups The controls of the view, by groups.
	 */
	final void open(DBEngine db, List<Region> groups) {
		Runnable place = () -> placeLines();
		imagePane.setOnDrawn(place);
		BorderPane layout = (BorderPane) getContent();
		HBox controls = createControls(groups);
		VBox top = new VBox(GAP, controls, practiceBar);
		top.setPadding(new Insets(GAP));
		top.setStyle(BAR_STYLE);
		layout.setTop(top);
		layout.setCenter(imagePane);
		// The keys belong to the whole view: it takes the focus, never a control.
		layout.setFocusTraversable(true);
		EventHandler<MouseEvent> focus = event -> layout.requestFocus();
		layout.addEventFilter(MouseEvent.MOUSE_PRESSED, focus);
		EventHandler<KeyEvent> key = event -> keyPressed(event);
		layout.addEventFilter(KeyEvent.KEY_PRESSED, key);

		enableControls();
		showMessage(TRXTexts.Player.READING, PracticeBar.TEXT);
		Runnable read = () -> read(db);
		Thread thread = new Thread(read, THREAD);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Chooses the bar where the session starts. Called in the thread that reads the
	 * quotes.
	 *
	 * @param first The first bar with an image.
	 * @param last  The last bar that can be played, that of the training period.
	 * @return The start, or -1 if there are too few bars.
	 */
	abstract int chooseStart(int first, int last);

	/**
	 * Creates the files of the session. Called in the thread that reads the quotes.
	 *
	 * @param runs   The folder of the runs of the trading.
	 * @param userId The user of the session of the application, or null if there is
	 *               none.
	 * @return The files.
	 */
	abstract PracticeFiles createFiles(File runs, String userId);

	/**
	 * Prepares what the view needs of the session, once there is one, and tells how
	 * to start.
	 */
	abstract void ready();

	/**
	 * Plays the next bar, whatever each view does in it.
	 */
	abstract void advance();

	/**
	 * @param code A key other than those that play.
	 * @return The button it fires, or null.
	 */
	abstract Button findButton(KeyCode code);

	/**
	 * @param groups The controls of the view, by groups.
	 * @return The row of the controls.
	 */
	private HBox createControls(List<Region> groups) {
		PlayTimer.prepare(forward, PlayerIcons.forward(), TRXTexts.Player.FORWARD, event -> step());
		Button play = timer.getButton();
		play.setFocusTraversable(false);
		forward.setFocusTraversable(false);
		HBox playing = new HBox(2, play, forward);
		List<Region> all = new ArrayList<>(List.of(playing, timer.getDelayBox()));
		all.addAll(groups);
		// With little space only the message is cut.
		for (Region region : all) {
			region.setMinWidth(Region.USE_PREF_SIZE);
		}
		HBox controls = new HBox(GROUP_GAP);
		controls.getChildren().addAll(all);
		controls.getChildren().add(message);
		controls.setAlignment(Pos.CENTER_LEFT);
		return controls;
	}

	/**
	 * Prepares a button with a text, that never takes the focus.
	 *
	 * @param button The button.
	 * @param text   Its text.
	 * @param hint   The text of its tooltip.
	 * @param action What it does.
	 */
	static void prepare(Button button, Text text, Text hint, Runnable action) {
		Session session = Session.getMaster();
		String label = session.getString(text);
		String hintText = session.getString(hint);
		EventHandler<ActionEvent> pressed = event -> action.run();
		button.setText(label);
		button.setTooltip(new Tooltip(hintText));
		button.setOnAction(pressed);
		button.setFocusTraversable(false);
	}

	/**
	 * Reads the quotes and prepares the session, in the background, and gives it to
	 * the view.
	 *
	 * @param db The engine of the application database.
	 */
	private void read(DBEngine db) {
		Prepared prepared;
		try {
			prepared = prepare(db);
		} catch (SQLException | IOException exc) {
			String name = getClass().getName();
			Runnable report = () -> {
				showMessage(TRXTexts.Player.FAILED, PracticeBar.LOSS);
				desktop.report(name, exc);
			};
			Platform.runLater(report);
			return;
		}
		Runnable ready = () -> show(prepared);
		Platform.runLater(ready);
	}

	/**
	 * Reads the quotes and prepares a session in their training period.
	 *
	 * @param db The engine of the application database.
	 * @return The session, its files and its images.
	 * @throws SQLException If the quotes can not be read.
	 * @throws IOException  If the root of the training data, where the files are
	 *                      written, is not found.
	 */
	private Prepared prepare(DBEngine db) throws SQLException, IOException {
		Series series = choice.series();
		QuotesBarSource source = new QuotesBarSource(db, series.serverId(), series.instrumentId(),
				series.timeFrameId());
		BarSequence bars = source.readSequence();
		long period = source.getPeriod().toMillis();
		double interval = choice.interval().doubleValue() / 100;
		ImagePainter painter = TradingImages.createPainter(bars, choice.bars(), interval);
		long[] times = new long[bars.size()];
		for (int i = 0; i < times.length; i++) {
			times[i] = Slots.timeOf(bars.getSlot(i), period);
		}
		int start = -1;
		int last = -1;
		if (painter.getFirst() <= painter.getLast()) {
			last = TaskGenerateForecastData.findTrainingEnd(times) - 1;
			start = chooseStart(painter.getFirst(), last);
		}
		if (start < 0) {
			Prepared none = new Prepared(null, null, null);
			return none;
		}
		double[] units = RangeUnit.compute(bars);
		TradingCosts costs = parameters.createCosts();
		PracticeSession created = new PracticeSession(bars, period, units, costs, start, last);
		String userId = Session.getMaster().getUserId();
		File runs = TrainingFolders.getRuns(PracticeFiles.SCHEME);
		PracticeFiles createdFiles = createFiles(runs, userId);
		Prepared prepared = new Prepared(created, createdFiles, painter);
		return prepared;
	}

	/**
	 * Shows the first image, once the session is prepared, or says that there are
	 * too few bars.
	 *
	 * @param prepared The session, its files and its images.
	 */
	private void show(Prepared prepared) {
		if (prepared.practice() == null) {
			showMessage(TRXTexts.Practice.TOO_SHORT, PracticeBar.LOSS);
			return;
		}
		practice = prepared.practice();
		files = prepared.files();
		imagePane.setPainter(prepared.painter());
		ready();
		refresh();
		getContent().requestFocus();
	}

	/**
	 * @return Whether the session is going on.
	 */
	final boolean isActive() {
		return practice != null && !finished;
	}

	/**
	 * Does what a key does, if its button is enabled.
	 *
	 * @param event The event of the key.
	 */
	private void keyPressed(KeyEvent event) {
		if (event.isShortcutDown() || event.isAltDown()) {
			return;
		}
		KeyCode code = event.getCode();
		Button button;
		switch (code) {
		case SPACE:
			button = timer.getButton();
			break;
		case RIGHT:
			button = forward;
			break;
		default:
			button = findButton(code);
			break;
		}
		if (button == null) {
			return;
		}
		// A button disabled does nothing when fired.
		button.fire();
		event.consume();
	}

	/**
	 * Enables what can be done now.
	 */
	void enableControls() {
		boolean active = isActive();
		timer.getButton().setDisable(!active);
		forward.setDisable(!active);
		timer.getDelayBox().setDisable(!active);
	}

	/**
	 * Goes to the next bar while it plays, and pauses when the view has been
	 * closed.
	 */
	private void playNext() {
		if (getContent().getScene() == null) {
			timer.setPlaying(false);
			return;
		}
		advance();
	}

	/**
	 * Goes to the next bar and pauses.
	 */
	private void step() {
		timer.setPlaying(false);
		advance();
	}

	/**
	 * Ends the session: writes it and tells its dates.
	 */
	void finish() {
		timer.setPlaying(false);
		finished = true;
		// A session without decisions leaves no folder.
		boolean decided = !practice.getDecisions().isEmpty();
		if (decided) {
			save(true);
		}
		Session session = Session.getMaster();
		String endedText = session.getString(TRXTexts.Practice.ENDED);
		StringBuilder text = new StringBuilder();
		text.append(endedText);
		text.append(" ");
		text.append(DATE_FORMAT.format(Dates.fromEpochMilli(practice.getFromTime())));
		text.append(" / ");
		text.append(DATE_FORMAT.format(Dates.fromEpochMilli(practice.getToTime())));
		message.setText(text.toString());
		message.setTextFill(PracticeBar.TEXT);
		if (decided) {
			message.setTooltip(new Tooltip(files.getFolder().getPath()));
		}
		refresh();
	}

	/**
	 * Writes the files of the session. A failure is reported and the session goes
	 * on: the next writing has everything again.
	 *
	 * @param ended Whether the session has ended.
	 */
	void save(boolean ended) {
		try {
			files.write(practice, ended);
		} catch (IOException exc) {
			desktop.report(getClass().getName(), exc);
		}
	}

	/**
	 * @return Whether there are orders to show, those of the position.
	 */
	boolean hasOrders() {
		return practice.getPosition() != null;
	}

	/**
	 * @return Whether the orders shown work already.
	 */
	boolean isWorking() {
		return true;
	}

	/**
	 * @return The side of the orders shown.
	 */
	Side getSide() {
		return practice.getPosition().side();
	}

	/**
	 * @return The price of the stop loss shown.
	 */
	double getStopLoss() {
		return practice.getPosition().getStopLoss();
	}

	/**
	 * @return The price of the stop profit shown.
	 */
	double getStopProfit() {
		return practice.getPosition().getStopProfit();
	}

	/**
	 * @return What the image has to hold of the position, or null for nothing.
	 */
	ImagePosition createImagePosition() {
		Position position = practice.getPosition();
		if (position == null) {
			return null;
		}
		ImagePosition shown = new ImagePosition(position.entryIndex(), position.entryPrice(), getStopLoss(),
				getStopProfit());
		return shown;
	}

	/**
	 * @param object An object of the image.
	 * @return Whether it is shown.
	 */
	boolean isShown(ImageObject object) {
		return true;
	}

	/**
	 * Shows the image of the last bar with the position, what can be done and the
	 * results.
	 */
	final void refresh() {
		ImagePosition shown = createImagePosition();
		Predicate<ImageObject> visible = object -> isShown(object);
		imagePane.show(practice.getIndex(), shown, visible);
		enableControls();
		practiceBar.showSession(practice);
		showDistances();
	}

	/**
	 * Shows how far the price is from the orders.
	 */
	final void showDistances() {
		if (!hasOrders()) {
			practiceBar.clearDistances();
			return;
		}
		double toStopLoss = practice.getDistance(getStopLoss());
		double toStopProfit = practice.getDistance(getStopProfit());
		practiceBar.showDistances(toStopLoss, toStopProfit);
	}

	/**
	 * Places the lines of the entry and the orders over the image drawn.
	 */
	final void placeLines() {
		Position position = practice.getPosition();
		entryLine.setVisible(false);
		lossLine.setVisible(false);
		profitLine.setVisible(false);
		if (!hasOrders() || !imagePane.isDrawn()) {
			return;
		}
		Session session = Session.getMaster();
		double width = imagePane.getOverlay().getWidth();
		if (position != null) {
			String entryText = session.getString(TRXTexts.Player.ENTRY);
			double height = imagePane.getHeightOf(position.entryPrice());
			entryLine.show(width, height, entryText, true);
		}
		boolean working = isWorking();
		Side side = getSide();
		double stopLoss = getStopLoss();
		double stopProfit = getStopProfit();
		String lossText = describeOrder(TRXTexts.Player.STOP_LOSS, practice.estimate(side, stopLoss, true));
		String profitText = describeOrder(TRXTexts.Player.STOP_PROFIT, practice.estimate(side, stopProfit, false));
		lossLine.show(width, imagePane.getHeightOf(stopLoss), lossText, working);
		profitLine.show(width, imagePane.getHeightOf(stopProfit), profitText, working);
	}

	/**
	 * @param name    The name of an order.
	 * @param percent The result if it is executed, in percentage.
	 * @return Its text.
	 */
	private String describeOrder(Text name, double percent) {
		Session session = Session.getMaster();
		String nameText = session.getString(name);
		StringBuilder text = new StringBuilder();
		text.append(nameText);
		text.append("  ");
		text.append(percentFormat.format(percent));
		return text.toString();
	}

	/**
	 * Appends a value with its name, apart from what is before.
	 *
	 * @param text  Where to append it.
	 * @param name  The name.
	 * @param value The value.
	 */
	static void append(StringBuilder text, Text name, String value) {
		Session session = Session.getMaster();
		String nameText = session.getString(name);
		text.append(text.isEmpty() ? "" : "    ");
		text.append(nameText);
		text.append(" ");
		text.append(value);
	}

	/**
	 * Tells how a trade has ended.
	 *
	 * @param trade The trade.
	 */
	void showEnd(Trade trade) {
		EndReason reason = trade.reason();
		Text name = switch (reason) {
		case STOP_LOSS:
			yield TRXTexts.Player.STOP_LOSS;
		case STOP_PROFIT:
			yield TRXTexts.Player.STOP_PROFIT;
		case CLOSED:
			yield TRXTexts.Practice.CLOSED;
		case OPEN:
			throw new IllegalArgumentException("The trade has not ended");
		};
		Session session = Session.getMaster();
		String nameText = session.getString(name);
		StringBuilder text = new StringBuilder();
		text.append(nameText);
		append(text, TRXTexts.Practice.RESULT, percentFormat.format(trade.percent()));
		append(text, TRXTexts.Practice.BARS, numberFormat.format(trade.getBars()));
		message.setText(text.toString());
		message.setTextFill(trade.points() > 0 ? PracticeBar.GAIN : PracticeBar.LOSS);
	}

	/**
	 * @param text  What to tell.
	 * @param color Its color.
	 */
	void showMessage(Text text, Color color) {
		Session session = Session.getMaster();
		String told = session.getString(text);
		message.setText(told);
		message.setTextFill(color);
	}
}
