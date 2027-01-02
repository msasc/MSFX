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
package msfx.lib.trade.ui.action;

import java.sql.SQLException;
import java.util.List;

import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.market.SeriesReader;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.position.TradingParameters;
import msfx.lib.trade.ui.trading.MonkeyDialog;
import msfx.lib.trade.ui.trading.MonkeyView;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;

/**
 * Lets the monkey trade on the images (see {@link MonkeyView}): asks for the
 * series, one whose instrument has its costs, how its images are, the distances
 * of its orders and its longest wait (see {@link MonkeyDialog}). Each call is
 * another monkey. The dialog opens on the values chosen last.
 *
 * @author Miquel Sas
 */
public class ActionMonkeyTrader extends Action {

	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * What was chosen last, or null.
	 */
	private MonkeyDialog.Choice lastChoice;

	/**
	 * @param desktop  The desktop.
	 * @param database The database of the trading.
	 */
	public ActionMonkeyTrader(Desktop desktop, TradeDatabase database) {
		super(desktop);
		this.database = database;
	}

	/**
	 * Reads the series with quotes and costs, asks for one and opens the view in
	 * the active dock. Without any, says so.
	 *
	 * @throws SQLException If the series or the costs can not be read.
	 */
	@Override
	protected void perform() throws SQLException {
		Session session = Session.getMaster();
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		List<TradingParameters> parameters = TradingParameters.readAll(database);
		SeriesReader reader = new SeriesReader(database);
		List<Series> series = TradingParameters.findSeries(parameters, reader.readSeries());
		if (series.isEmpty()) {
			String message = session.getString(TradeTexts.Practice.NO_SERIES);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		MonkeyDialog.Choice choice = MonkeyDialog.ask(frame, series, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		Series chosen = choice.series();
		TradingParameters costs = TradingParameters.find(parameters, chosen.serverId(), chosen.instrumentId());
		MonkeyView view = new MonkeyView(desktop, database, choice, costs);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
