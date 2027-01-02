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
import java.util.List;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.trading.position.Trade;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Desktop;

/**
 * The monkey trades on the images (see {@link MonkeyTrader}), over the whole
 * training period of a series, from its first bar with an image. To what is common
 * to every session (see {@link PracticeView}) it adds a button that plays all the
 * bars left at once. Nothing pauses it: when a trade ends it tells how, and the
 * bars it is going to wait.
 *
 * @author Miquel Sas
 */
public class MonkeyView extends PracticeView {

	/**
	 * The name of who trades, in the files.
	 */
	private static final String TRADER = "monkey";

	/**
	 * What was chosen in the dialog.
	 */
	private final MonkeyDialog.Choice choice;
	/**
	 * The costs of the instrument.
	 */
	private final TradingParameters parameters;
	/**
	 * The button that plays all the bars left.
	 */
	private final Button runAll = new Button();
	/**
	 * The monkey, null until the quotes are read.
	 */
	private MonkeyTrader monkey;

	/**
	 * Creates the view and starts reading the quotes.
	 *
	 * @param desktop    The desktop.
	 * @param db         The engine of the application database.
	 * @param choice     What was chosen in the dialog.
	 * @param parameters The costs of the instrument chosen.
	 */
	public MonkeyView(Desktop desktop, DBEngine db, MonkeyDialog.Choice choice, TradingParameters parameters) {
		super(desktop, TRXTexts.Monkey.TITLE, createImages(choice), parameters);
		this.choice = choice;
		this.parameters = parameters;
		prepare(runAll, TRXTexts.Monkey.RUN_ALL, TRXTexts.Monkey.RUN_ALL_HINT, () -> playAll());
		open(db, List.of(runAll));
	}

	/**
	 * @param choice What was chosen in the dialog.
	 * @return The series with the usual images.
	 */
	private static PlayerDialog.Choice createImages(MonkeyDialog.Choice choice) {
		PlayerDialog.Choice images = new PlayerDialog.Choice(choice.series(), PlayerDialog.BARS, PlayerDialog.INTERVAL);
		return images;
	}

	/**
	 * @param first The first bar with an image.
	 * @param last  The last bar that can be played.
	 * @return The first bar, or -1 if there is none after it.
	 */
	@Override
	int chooseStart(int first, int last) {
		return first < last ? first : -1;
	}

	/**
	 * @param runs   The folder of the runs of the trading.
	 * @param userId The user of the session of the application, or null.
	 * @return The files, under the name of the monkey, with its seed.
	 */
	@Override
	PracticeFiles createFiles(File runs, String userId) {
		PlayerDialog.Choice images = createImages(choice);
		PracticeFiles files = new PracticeFiles(runs, TRADER, userId, images, parameters, choice.stopLoss(),
				choice.stopProfit());
		files.putSeed(choice.seed());
		return files;
	}

	/**
	 * Creates the monkey and tells how to start it.
	 */
	@Override
	void ready() {
		double stopLoss = choice.stopLoss().doubleValue();
		double stopProfit = choice.stopProfit().doubleValue();
		monkey = new MonkeyTrader(practice, stopLoss, stopProfit, choice.seed());
		showMessage(TRXTexts.Monkey.READY, PracticeBar.TEXT);
	}

	/**
	 * @param code A key.
	 * @return Null, the monkey has no keys of its own.
	 */
	@Override
	Button findButton(KeyCode code) {
		return null;
	}

	/**
	 * Enables what can be done now.
	 */
	@Override
	void enableControls() {
		super.enableControls();
		runAll.setDisable(!isActive());
	}

	/**
	 * Lets the monkey play the next bar. The end of a trade is told until the next
	 * one starts, and the files are written at both.
	 */
	@Override
	void advance() {
		int decided = practice.getDecisions().size();
		Trade ended = monkey.next();
		boolean opened = practice.getDecisions().size() > decided;
		if (opened) {
			message.setText("");
		}
		if (ended != null) {
			showEnd(ended);
			StringBuilder text = new StringBuilder(message.getText());
			append(text, TRXTexts.Monkey.WAITS, numberFormat.format(monkey.getWaiting()));
			message.setText(text.toString());
		}
		if (opened || ended != null) {
			save(false);
		}
		if (practice.hasNext()) {
			refresh();
		} else {
			finish();
		}
	}

	/**
	 * Lets the monkey play all the bars left, without showing them, and ends the
	 * session.
	 */
	private void playAll() {
		timer.setPlaying(false);
		while (practice.hasNext()) {
			monkey.next();
		}
		finish();
	}
}
