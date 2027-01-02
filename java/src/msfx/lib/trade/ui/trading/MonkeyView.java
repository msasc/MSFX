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

import java.io.File;
import java.util.List;

import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.position.Trade;
import msfx.lib.trade.position.TradingParameters;
import msfx.lib.trade.strategy.MonkeyTrader;
import msfx.lib.trade.strategy.PracticeFiles;
import msfx.lib.ui.Desktop;

/**
 * The monkey trades on the images (see {@link MonkeyTrader}), over the whole
 * training period of a series, from its first bar with an image. To what is common
 * to every session (see {@link PracticeView}) it adds a button that plays all the
 * bars left at once. Nothing pauses it.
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
	 * @param database   The database of the trading.
	 * @param choice     What was chosen in the dialog.
	 * @param parameters The costs of the instrument chosen.
	 */
	public MonkeyView(Desktop desktop, TradeDatabase database, MonkeyDialog.Choice choice,
			TradingParameters parameters) {
		super(desktop, TradeTexts.Monkey.TITLE, createImages(choice), parameters);
		this.choice = choice;
		this.parameters = parameters;
		prepare(runAll, TradeTexts.Monkey.RUN_ALL, TradeTexts.Monkey.RUN_ALL_HINT, () -> playAll());
		open(database, List.of(runAll));
	}

	/**
	 * @param choice What was chosen in the dialog.
	 * @return The series with its images.
	 */
	private static PlayerDialog.Choice createImages(MonkeyDialog.Choice choice) {
		PlayerDialog.Choice images = new PlayerDialog.Choice(choice.series(), choice.images());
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
	 * @return The files, under the name of the monkey, with its longest wait and its
	 *         seed.
	 */
	@Override
	PracticeFiles createFiles(File runs, String userId) {
		PracticeFiles files = new PracticeFiles(runs, TRADER, userId, choice.series(), choice.images(), parameters,
				choice.stopLoss(), choice.stopProfit());
		files.putWaitFactor(choice.waitFactor());
		files.putSeed(choice.seed());
		return files;
	}

	/**
	 * Creates the monkey.
	 */
	@Override
	void ready() {
		double stopLoss = choice.stopLoss().doubleValue();
		double stopProfit = choice.stopProfit().doubleValue();
		double waitFactor = choice.waitFactor().doubleValue();
		monkey = new MonkeyTrader(practice, stopLoss, stopProfit, waitFactor, choice.seed());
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
	 * Lets the monkey play the next bar. The files are written when a trade starts
	 * and when it ends.
	 */
	@Override
	void advance() {
		int decided = practice.getDecisions().size();
		Trade ended = monkey.next();
		boolean opened = practice.getDecisions().size() > decided;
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
