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
import msfx.lib.trade.ui.trading.ImagePlayerView;
import msfx.lib.trade.ui.trading.PlayerDialog;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;

/**
 * Opens the player of the images that the trading agent sees: asks for the series
 * and how its images are (see {@link PlayerDialog}), and opens their view
 * (see {@link ImagePlayerView}). Each call opens a new view, so two can be
 * compared. The dialog opens on what was chosen last.
 *
 * @author Miquel Sas
 */
public class ActionPlayImages extends Action {

	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * What was chosen last, or null.
	 */
	private PlayerDialog.Choice lastChoice;

	/**
	 * @param desktop  The desktop.
	 * @param database The database of the trading.
	 */
	public ActionPlayImages(Desktop desktop, TradeDatabase database) {
		super(desktop);
		this.database = database;
	}

	/**
	 * Reads the series with quotes, asks for one and opens the player in the active
	 * dock. Without quotes, says so.
	 *
	 * @throws SQLException If the series can not be read.
	 */
	@Override
	protected void perform() throws SQLException {
		Session session = Session.getMaster();
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		SeriesReader reader = new SeriesReader(database);
		List<Series> series = reader.readSeries();
		if (series.isEmpty()) {
			String message = session.getString(TradeTexts.Chart.NO_QUOTES);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		PlayerDialog.Choice choice = PlayerDialog.ask(frame, TradeTexts.Player.TITLE, series, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		ImagePlayerView view = new ImagePlayerView(desktop, database, choice);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
