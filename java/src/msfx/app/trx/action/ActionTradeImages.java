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
package msfx.app.trx.action;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.app.trx.TRXApp;
import msfx.app.trx.TRXTexts;
import msfx.app.trx.chart.Series;
import msfx.app.trx.chart.SeriesChooser;
import msfx.app.trx.trading.ImageTradingView;
import msfx.app.trx.trading.PlayerDialog;
import msfx.app.trx.trading.TradingParameters;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;

/**
 * Opens a session where a person trades on the images, in the place of the agent:
 * asks for the series, one whose instrument has its costs, and how its images are
 * (see {@link PlayerDialog}), and opens the view (see {@link ImageTradingView}).
 * Each call is a new session, from another bar. The dialog opens on what was
 * chosen last.
 *
 * @author Miquel Sas
 */
public class ActionTradeImages extends Action {

	/**
	 * What was chosen last, or null.
	 */
	private PlayerDialog.Choice lastChoice;

	/**
	 * @param desktop The desktop.
	 */
	public ActionTradeImages(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Reads the series with quotes and costs, asks for one and opens the session in
	 * the active dock. Without any, says so.
	 *
	 * @throws SQLException If the series or the costs can not be read.
	 */
	@Override
	protected void perform() throws SQLException {
		Session session = Session.getMaster();
		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		List<TradingParameters> parameters = TradingParameters.readAll(db);
		SeriesChooser chooser = new SeriesChooser(db);
		List<Series> series = new ArrayList<>();
		for (Series one : chooser.readSeries()) {
			TradingParameters costs = TradingParameters.find(parameters, one.serverId(), one.instrumentId());
			if (costs != null) {
				series.add(one);
			}
		}
		if (series.isEmpty()) {
			String message = session.getString(TRXTexts.Practice.NO_SERIES);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		PlayerDialog.Choice choice = PlayerDialog.ask(frame, TRXTexts.Practice.TITLE, series, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		Series chosen = choice.series();
		TradingParameters costs = TradingParameters.find(parameters, chosen.serverId(), chosen.instrumentId());
		Random random = new Random();
		ImageTradingView view = new ImageTradingView(desktop, db, choice, costs, random);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
