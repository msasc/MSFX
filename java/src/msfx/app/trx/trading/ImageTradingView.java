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
import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.trading.image.EntryObject;
import msfx.app.trx.trading.image.ImageObject;
import msfx.app.trx.trading.image.ImagePosition;
import msfx.app.trx.trading.image.PositionObject;
import msfx.app.trx.trading.position.Decision;
import msfx.app.trx.trading.position.Position;
import msfx.app.trx.trading.position.Side;
import msfx.app.trx.trading.position.Trade;
import msfx.lib.app.Text;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Desktop;

/**
 * A person trades in the place of the agent: the same images, with the sheets of
 * the position, the same actions and the same rules. It starts at a bar at random
 * of the training period, and neither the date nor the price are told until the
 * end, as the agent does not know them. To what is common to every session (see
 * {@link PracticeView}) it adds the actions, to accept or cancel the one prepared,
 * and the end of the session, each with its key, and the orders are dragged over
 * the image.
 * <p>
 * An action is first prepared, a draft, and the bars stop. Accepted, it is
 * executed from the open of the next bar, which is played at once; the view stays
 * paused. The files of the session are written after each decision.
 *
 * @author Miquel Sas
 */
public class ImageTradingView extends PracticeView {

	/**
	 * The name of who trades, in the files.
	 */
	private static final String TRADER = "person";
	/**
	 * To wait.
	 */
	private static final Decision WAIT = new Decision.Wait();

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
	 * What is prepared, to open, to move or to close, or null.
	 */
	private Decision draft;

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
		super(desktop, TRXTexts.Practice.TITLE, choice, parameters);
		this.choice = choice;
		this.parameters = parameters;
		this.random = random;
		BooleanSupplier pressed = () -> prepareMove();
		Runnable released = () -> release();
		DoubleConsumer lossMoved = height -> moveOrder(height, true);
		DoubleConsumer profitMoved = height -> moveOrder(height, false);
		lossLine.setOnDrag(pressed, lossMoved, released);
		profitLine.setOnDrag(pressed, profitMoved, released);

		prepare(buy, TRXTexts.Practice.BUY, TRXTexts.Practice.BUY_HINT, () -> prepareOpen(Side.LONG));
		prepare(sell, TRXTexts.Practice.SELL, TRXTexts.Practice.SELL_HINT, () -> prepareOpen(Side.SHORT));
		prepare(close, TRXTexts.Practice.CLOSE, TRXTexts.Practice.CLOSE_HINT, () -> prepareClose());
		prepare(accept, TRXTexts.Practice.ACCEPT, TRXTexts.Practice.ACCEPT_HINT, () -> accept());
		prepare(cancel, TRXTexts.Practice.CANCEL, TRXTexts.Practice.CANCEL_HINT, () -> cancel());
		prepare(end, TRXTexts.Practice.END, TRXTexts.Practice.END_HINT, () -> finish());
		HBox actions = new HBox(2, buy, sell, close);
		HBox answers = new HBox(2, accept, cancel);
		open(db, List.of(actions, answers, end));
	}

	/**
	 * @param first The first bar with an image.
	 * @param last  The last bar that can be played.
	 * @return A bar at random with enough bars ahead, or -1.
	 */
	@Override
	int chooseStart(int first, int last) {
		int start = PracticeSession.chooseStart(first, last, random);
		return start;
	}

	/**
	 * @param runs   The folder of the runs of the trading.
	 * @param userId The user of the session of the application, or null.
	 * @return The files, under the name of a person.
	 */
	@Override
	PracticeFiles createFiles(File runs, String userId) {
		BigDecimal stopLoss = BigDecimal.valueOf(PracticeSession.STOP_LOSS);
		BigDecimal stopProfit = BigDecimal.valueOf(PracticeSession.STOP_PROFIT);
		PracticeFiles files = new PracticeFiles(runs, TRADER, userId, choice, parameters, stopLoss, stopProfit);
		return files;
	}

	/**
	 * Tells the keys to start with.
	 */
	@Override
	void ready() {
		showMessage(TRXTexts.Practice.READY, PracticeBar.TEXT);
	}

	/**
	 * @param code A key.
	 * @return The button of the action of the key, or null.
	 */
	@Override
	Button findButton(KeyCode code) {
		switch (code) {
		case B:
			return buy;
		case S:
			return sell;
		case C:
			return close;
		case ENTER:
			return accept;
		case ESCAPE:
			return cancel;
		default:
			return null;
		}
	}

	/**
	 * Enables what can be done now. The bars stop while something is prepared.
	 */
	@Override
	void enableControls() {
		super.enableControls();
		boolean active = isActive();
		boolean in = active && practice.getPosition() != null;
		boolean drafted = draft != null;
		timer.getButton().setDisable(!active || drafted);
		forward.setDisable(!active || drafted);
		buy.setDisable(!active || in);
		sell.setDisable(!active || in);
		close.setDisable(!in);
		accept.setDisable(!drafted);
		cancel.setDisable(!drafted);
		end.setDisable(!active);
	}

	/**
	 * Waits, or holds the position, one bar.
	 */
	@Override
	void advance() {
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
		if (!isActive()) {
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
	 * Ends the session, without what was prepared.
	 */
	@Override
	void finish() {
		draft = null;
		super.finish();
	}

	/**
	 * @return Whether there are orders to show, those prepared or those of the
	 *         position.
	 */
	@Override
	boolean hasOrders() {
		return draft instanceof Decision.Open || super.hasOrders();
	}

	/**
	 * @return False while the orders shown are only prepared.
	 */
	@Override
	boolean isWorking() {
		boolean prepared = draft instanceof Decision.Open || draft instanceof Decision.Move;
		return !prepared;
	}

	/**
	 * @return The side of what is prepared, or that of the position.
	 */
	@Override
	Side getSide() {
		if (draft instanceof Decision.Open open) {
			return open.side();
		}
		return super.getSide();
	}

	/**
	 * @return The stop loss of what is prepared, or that of the position.
	 */
	@Override
	double getStopLoss() {
		if (draft instanceof Decision.Open open) {
			return open.stopLoss();
		}
		if (draft instanceof Decision.Move move) {
			return move.stopLoss();
		}
		return super.getStopLoss();
	}

	/**
	 * @return The stop profit of what is prepared, or that of the position.
	 */
	@Override
	double getStopProfit() {
		if (draft instanceof Decision.Open open) {
			return open.stopProfit();
		}
		if (draft instanceof Decision.Move move) {
			return move.stopProfit();
		}
		return super.getStopProfit();
	}

	/**
	 * @return What the image has to hold. The orders that are prepared are not in it
	 *         yet, but it is fitted to them.
	 */
	@Override
	ImagePosition createImagePosition() {
		if (draft instanceof Decision.Open open) {
			ImagePosition prepared = new ImagePosition(practice.getIndex(), practice.getLastClose(), open.stopLoss(),
					open.stopProfit());
			return prepared;
		}
		return super.createImagePosition();
	}

	/**
	 * @param object An object of the image.
	 * @return False for the sheets of what is only prepared.
	 */
	@Override
	boolean isShown(ImageObject object) {
		boolean opening = draft instanceof Decision.Open;
		boolean moving = draft instanceof Decision.Move;
		boolean hidden = object instanceof PositionObject
				&& (opening || moving && !(object instanceof EntryObject));
		return !hidden;
	}
}
