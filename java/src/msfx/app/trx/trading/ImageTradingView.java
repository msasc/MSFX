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

import java.io.IOException;
import java.sql.SQLException;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.Predicate;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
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
import msfx.app.trx.trading.image.EntryObject;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePainter;
import msfx.app.trx.trading.image.ImagePosition;
import msfx.app.trx.trading.image.PositionObject;
import msfx.app.trx.trading.image.RangeUnit;
import msfx.app.trx.trading.position.Decision;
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
 * A person trades in the place of the agent: the same images, with the sheets of
 * the position, the same actions and the same rules (see {@link PracticeSession}).
 * It starts at a bar at random of the training period, and neither the date nor
 * the price are told until the end, as the agent does not know them.
 * <ul>
 * <li>At the top, play or pause, one bar forward, the delay, the actions, to accept
 * or cancel the one prepared, and the end of the session; below, how the trade
 * and the session are going (see {@link PracticeBar}).</li>
 * <li>In the middle, the image (see {@link ImagePane}), and over it the orders,
 * that are dragged.</li>
 * </ul>
 * An action is first prepared, a draft, and the bars stop. Accepted, it is
 * executed from the open of the next bar, which is played at once; the view stays
 * paused. The files of the session are written after each decision (see
 * {@link PracticeFiles}).
 *
 * @author Miquel Sas
 */
public class ImageTradingView extends View {

	/**
	 * The name of the thread that reads the quotes.
	 */
	private static final String THREAD = "IMAGE-TRADING";
	/**
	 * To wait.
	 */
	private static final Decision WAIT = new Decision.Wait();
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
	private static final double GROUP_GAP = 20;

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
	 * The random numbers that choose the start.
	 */
	private final Random random;
	/**
	 * What plays.
	 */
	private final PlayTimer timer;
	/**
	 * The format of the percentages, always with their sign.
	 */
	private final DecimalFormat percentFormat;
	/**
	 * The format of the numbers of bars and trades.
	 */
	private final NumberFormat numberFormat;

	/**
	 * The button of one bar forward.
	 */
	private final Button forward = new Button();
	/**
	 * The button that prepares a long.
	 */
	private final Button buy = new Button();
	/**
	 * The button that prepares a short.
	 */
	private final Button sell = new Button();
	/**
	 * The button that prepares to close the position.
	 */
	private final Button close = new Button();
	/**
	 * The button that accepts what is prepared.
	 */
	private final Button accept = new Button();
	/**
	 * The button that cancels what is prepared.
	 */
	private final Button cancel = new Button();
	/**
	 * The button that ends the session.
	 */
	private final Button end = new Button();
	/**
	 * What to do now, or what has happened.
	 */
	private final Label message = new Label();
	/**
	 * How the session is going.
	 */
	private final PracticeBar practiceBar;
	/**
	 * The image, with the numbers of its grid.
	 */
	private final ImagePane imagePane;
	/**
	 * The line of the entry.
	 */
	private final OrderLine entryLine = new OrderLine(ENTRY, false);
	/**
	 * The line of the stop loss.
	 */
	private final OrderLine lossLine = new OrderLine(LOSS, true);
	/**
	 * The line of the stop profit.
	 */
	private final OrderLine profitLine = new OrderLine(PROFIT, true);

	/**
	 * The session, null until the quotes are read.
	 */
	private PracticeSession practice;
	/**
	 * The files of the session, null until the quotes are read.
	 */
	private PracticeFiles files;
	/**
	 * What is prepared, to open, to move or to close, or null.
	 */
	private Decision draft;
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
	 * Creates the view and starts reading the quotes.
	 *
	 * @param desktop    The desktop.
	 * @param db         The engine of the application database.
	 * @param choice     What was chosen in the dialog.
	 * @param parameters The costs of the instrument chosen.
	 * @param random     The random numbers that choose the start.
	 */
	public ImageTradingView(Desktop desktop, DBEngine db, PlayerDialog.Choice choice, TradingParameters parameters,
			Random random) {
		super(createTitle(choice), new BorderPane());
		this.desktop = desktop;
		this.choice = choice;
		this.parameters = parameters;
		this.random = random;
		Session session = Session.getMaster();
		Locale locale = session.getLocale();
		numberFormat = NumberFormat.getIntegerInstance(locale);
		percentFormat = PracticeBar.createResultFormat(locale);
		practiceBar = new PracticeBar(locale);
		imagePane = new ImagePane(locale);
		Runnable place = () -> placeLines();
		imagePane.setOnDrawn(place);
		imagePane.getOverlay().getChildren().addAll(entryLine, lossLine, profitLine);
		BooleanSupplier pressed = () -> prepareMove();
		Runnable released = () -> release();
		DoubleConsumer lossMoved = height -> moveOrder(height, true);
		DoubleConsumer profitMoved = height -> moveOrder(height, false);
		lossLine.setOnDrag(pressed, lossMoved, released);
		profitLine.setOnDrag(pressed, profitMoved, released);
		Runnable next = () -> playNext();
		timer = new PlayTimer(next);

		BorderPane layout = (BorderPane) getContent();
		HBox controls = createControls();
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
	 * @param choice What was chosen in the dialog.
	 * @return The title of the view.
	 */
	private static String createTitle(PlayerDialog.Choice choice) {
		Session session = Session.getMaster();
		String text = session.getString(TRXTexts.Practice.TITLE);
		Series series = choice.series();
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
	 * @return The row of the controls.
	 */
	private HBox createControls() {
		PlayTimer.prepare(forward, PlayerIcons.forward(), TRXTexts.Player.FORWARD, event -> step());
		prepare(buy, TRXTexts.Practice.BUY, TRXTexts.Practice.BUY_HINT, () -> prepareOpen(Side.LONG));
		prepare(sell, TRXTexts.Practice.SELL, TRXTexts.Practice.SELL_HINT, () -> prepareOpen(Side.SHORT));
		prepare(close, TRXTexts.Practice.CLOSE, TRXTexts.Practice.CLOSE_HINT, () -> prepareClose());
		prepare(accept, TRXTexts.Practice.ACCEPT, TRXTexts.Practice.ACCEPT_HINT, () -> accept());
		prepare(cancel, TRXTexts.Practice.CANCEL, TRXTexts.Practice.CANCEL_HINT, () -> cancel());
		prepare(end, TRXTexts.Practice.END, TRXTexts.Practice.END_HINT, () -> finish());
		Button play = timer.getButton();
		HBox playing = new HBox(2, play, forward);
		HBox actions = new HBox(2, buy, sell, close);
		HBox answers = new HBox(2, accept, cancel);
		HBox controls = new HBox(GROUP_GAP, playing, timer.getDelayBox(), actions, answers, end, message);
		for (Node node : List.of(play, forward, buy, sell, close, accept, cancel, end)) {
			node.setFocusTraversable(false);
		}
		// With little space only the message is cut.
		for (Region region : List.of(playing, timer.getDelayBox(), actions, answers, end)) {
			region.setMinWidth(Region.USE_PREF_SIZE);
		}
		controls.setAlignment(Pos.CENTER_LEFT);
		return controls;
	}

	/**
	 * Prepares a button with a text.
	 *
	 * @param button The button.
	 * @param text   Its text.
	 * @param hint   The text of its tooltip.
	 * @param action What it does.
	 */
	private static void prepare(Button button, Text text, Text hint, Runnable action) {
		Session session = Session.getMaster();
		String label = session.getString(text);
		String hintText = session.getString(hint);
		EventHandler<ActionEvent> pressed = event -> action.run();
		button.setText(label);
		button.setTooltip(new Tooltip(hintText));
		button.setOnAction(pressed);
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
		Runnable ready = () -> open(prepared);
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
			start = PracticeSession.chooseStart(painter.getFirst(), last, random);
		}
		if (start < 0) {
			Prepared none = new Prepared(null, null, null);
			return none;
		}
		double[] units = RangeUnit.compute(bars);
		TradingCosts costs = parameters.createCosts(1);
		PracticeSession created = new PracticeSession(bars, period, units, costs, start, last);
		String userId = Session.getMaster().getUserId();
		PracticeFiles createdFiles = new PracticeFiles(TrainingFolders.getRuns(PracticeFiles.SCHEME), userId, series,
				parameters, choice.bars(), choice.interval());
		Prepared prepared = new Prepared(created, createdFiles, painter);
		return prepared;
	}

	/**
	 * Shows the first image, once the session is prepared, or says that there are
	 * too few bars.
	 *
	 * @param prepared The session, its files and its images.
	 */
	private void open(Prepared prepared) {
		if (prepared.practice() == null) {
			showMessage(TRXTexts.Practice.TOO_SHORT, PracticeBar.LOSS);
			return;
		}
		practice = prepared.practice();
		files = prepared.files();
		imagePane.setPainter(prepared.painter());
		showMessage(TRXTexts.Practice.READY, PracticeBar.TEXT);
		refresh();
		getContent().requestFocus();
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
		Button button;
		switch (event.getCode()) {
		case SPACE:
			button = timer.getButton();
			break;
		case RIGHT:
			button = forward;
			break;
		case B:
			button = buy;
			break;
		case S:
			button = sell;
			break;
		case C:
			button = close;
			break;
		case ENTER:
			button = accept;
			break;
		case ESCAPE:
			button = cancel;
			break;
		default:
			return;
		}
		// A button disabled does nothing when fired.
		button.fire();
		event.consume();
	}

	/**
	 * Enables what can be done now.
	 */
	private void enableControls() {
		boolean active = practice != null && !finished;
		boolean in = active && practice.getPosition() != null;
		boolean drafted = draft != null;
		timer.getButton().setDisable(!active || drafted);
		forward.setDisable(!active || drafted);
		timer.getDelayBox().setDisable(!active);
		buy.setDisable(!active || in);
		sell.setDisable(!active || in);
		close.setDisable(!in);
		accept.setDisable(!drafted);
		cancel.setDisable(!drafted);
		end.setDisable(!active);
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
		advance(WAIT);
	}

	/**
	 * Goes to the next bar and pauses.
	 */
	private void step() {
		timer.setPlaying(false);
		advance(WAIT);
	}

	/**
	 * Prepares to open a position, with its orders suggested.
	 *
	 * @param side The side.
	 */
	private void prepareOpen(Side side) {
		Decision.Open suggested = practice.suggest(side);
		setDraft(suggested, TRXTexts.Practice.DRAG);
	}

	/**
	 * Prepares to close the position.
	 */
	private void prepareClose() {
		Decision closing = new Decision.Close();
		setDraft(closing, TRXTexts.Practice.CLOSING);
	}

	/**
	 * Prepares to move the orders of the position, when one is pressed.
	 *
	 * @return Whether the orders can be dragged.
	 */
	private boolean prepareMove() {
		if (finished) {
			return false;
		}
		boolean movable = draft instanceof Decision.Open || draft instanceof Decision.Move;
		if (!movable) {
			Position position = practice.getPosition();
			Decision move = new Decision.Move(position.getStopLoss(), position.getStopProfit());
			setDraft(move, TRXTexts.Practice.DRAG);
		}
		return true;
	}

	/**
	 * Takes what is prepared, and pauses.
	 *
	 * @param decision What is prepared, or null for nothing.
	 * @param text     What to do now.
	 */
	private void setDraft(Decision decision, Text text) {
		timer.setPlaying(false);
		draft = decision;
		showMessage(text, PracticeBar.TEXT);
		refresh();
	}

	/**
	 * Cancels what is prepared.
	 */
	private void cancel() {
		setDraft(null, TRXTexts.Practice.CANCELLED);
	}

	/**
	 * Accepts what is prepared and plays the next bar, where it is executed.
	 */
	private void accept() {
		Decision accepted = draft;
		draft = null;
		advance(accepted);
	}

	/**
	 * Takes the height where an order is dragged to, at the nearest price where it
	 * can be. The image does not change until it is released, so the prices keep
	 * their heights.
	 *
	 * @param height The height, from the top of the image.
	 * @param loss   Whether it is the stop loss, or the stop profit.
	 */
	private void moveOrder(double height, boolean loss) {
		Side side = getSide();
		double stopLoss = getStopLoss();
		double stopProfit = getStopProfit();
		double price = imagePane.getPriceAt(height);
		if (loss) {
			stopLoss = practice.limitStopLoss(side, price);
		} else {
			stopProfit = practice.limitStopProfit(side, price);
		}
		boolean opening = draft instanceof Decision.Open;
		draft = opening ? new Decision.Open(side, stopLoss, stopProfit) : new Decision.Move(stopLoss, stopProfit);
		placeLines();
		showDistances();
	}

	/**
	 * Fits the image to the orders once they are released. If those of a position
	 * have not moved, nothing stays prepared.
	 */
	private void release() {
		if (draft instanceof Decision.Move move) {
			Position position = practice.getPosition();
			boolean same = move.stopLoss() == position.getStopLoss() && move.stopProfit() == position.getStopProfit();
			if (same) {
				draft = null;
				message.setText("");
			}
		}
		refresh();
	}

	/**
	 * Takes a decision, plays the next bar and tells what has happened. A decision,
	 * and the end of a trade, pause and are written.
	 *
	 * @param decision The decision.
	 */
	private void advance(Decision decision) {
		message.setText("");
		Trade ended = practice.next(decision);
		boolean decided = decision != WAIT;
		if (ended != null) {
			showEnd(ended);
		} else if (decision instanceof Decision.Open && practice.getPosition() == null) {
			showMessage(TRXTexts.Practice.NOT_OPENED, PracticeBar.LOSS);
		}
		if (decided || ended != null) {
			timer.setPlaying(false);
			save(false);
		}
		if (practice.hasNext()) {
			refresh();
		} else {
			finish();
		}
	}

	/**
	 * Ends the session: writes it and tells its dates.
	 */
	private void finish() {
		timer.setPlaying(false);
		draft = null;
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
	private void save(boolean ended) {
		try {
			files.write(practice, ended);
		} catch (IOException exc) {
			desktop.report(getClass().getName(), exc);
		}
	}

	/**
	 * @return The side of what is prepared, or that of the position.
	 */
	private Side getSide() {
		if (draft instanceof Decision.Open open) {
			return open.side();
		}
		return practice.getPosition().side();
	}

	/**
	 * @return The stop loss of what is prepared, or that of the position.
	 */
	private double getStopLoss() {
		if (draft instanceof Decision.Open open) {
			return open.stopLoss();
		}
		if (draft instanceof Decision.Move move) {
			return move.stopLoss();
		}
		return practice.getPosition().getStopLoss();
	}

	/**
	 * @return The stop profit of what is prepared, or that of the position.
	 */
	private double getStopProfit() {
		if (draft instanceof Decision.Open open) {
			return open.stopProfit();
		}
		if (draft instanceof Decision.Move move) {
			return move.stopProfit();
		}
		return practice.getPosition().getStopProfit();
	}

	/**
	 * Shows the image of the last bar with the position, and the results. The orders
	 * that are prepared are not in the image yet, but it is fitted to them.
	 */
	private void refresh() {
		Position position = practice.getPosition();
		ImagePosition shown = null;
		if (draft instanceof Decision.Open open) {
			shown = new ImagePosition(practice.getIndex(), practice.getLastClose(), open.stopLoss(), open.stopProfit());
		} else if (position != null) {
			shown = new ImagePosition(position.entryIndex(), position.entryPrice(), getStopLoss(), getStopProfit());
		}
		boolean opening = draft instanceof Decision.Open;
		boolean moving = draft instanceof Decision.Move;
		Predicate<ImageObject> visible = object -> {
			boolean hidden = object instanceof PositionObject
					&& (opening || moving && !(object instanceof EntryObject));
			return !hidden;
		};
		imagePane.show(practice.getIndex(), shown, visible);
		enableControls();
		practiceBar.showSession(practice);
		showDistances();
	}

	/**
	 * Shows how far the price is from the orders, those prepared or those of the
	 * position.
	 */
	private void showDistances() {
		boolean opening = draft instanceof Decision.Open;
		if (!opening && practice.getPosition() == null) {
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
	private void placeLines() {
		Position position = practice.getPosition();
		boolean opening = draft instanceof Decision.Open;
		boolean moving = draft instanceof Decision.Move;
		entryLine.setVisible(false);
		lossLine.setVisible(false);
		profitLine.setVisible(false);
		if (position == null && !opening || !imagePane.isDrawn()) {
			return;
		}
		Session session = Session.getMaster();
		double width = imagePane.getOverlay().getWidth();
		if (position != null) {
			String entryText = session.getString(TRXTexts.Player.ENTRY);
			double height = imagePane.getHeightOf(position.entryPrice());
			entryLine.show(width, height, entryText, true);
		}
		boolean decided = !opening && !moving;
		Side side = getSide();
		double stopLoss = getStopLoss();
		double stopProfit = getStopProfit();
		String lossText = describeOrder(TRXTexts.Player.STOP_LOSS, practice.estimate(side, stopLoss, true));
		String profitText = describeOrder(TRXTexts.Player.STOP_PROFIT, practice.estimate(side, stopProfit, false));
		lossLine.show(width, imagePane.getHeightOf(stopLoss), lossText, decided);
		profitLine.show(width, imagePane.getHeightOf(stopProfit), profitText, decided);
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
	private static void append(StringBuilder text, Text name, String value) {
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
	private void showEnd(Trade trade) {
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
	private void showMessage(Text text, Color color) {
		Session session = Session.getMaster();
		String told = session.getString(text);
		message.setText(told);
		message.setTextFill(color);
	}
}
