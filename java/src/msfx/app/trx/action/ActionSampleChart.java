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
import java.util.List;

import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.app.trx.chart.SeriesChooser;
import msfx.lib.app.Session;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.forecast.ModelCatalog;
import msfx.lib.trade.market.BarSource;
import msfx.lib.trade.market.QuotesBarSource;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.market.SeriesReader;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.ui.chart.ChartView;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;

/**
 * Opens the chart of a series of quotes chosen in a dialog: the server, the
 * instrument and one of its time frames with quotes, and whether the time
 * axis removes the empty slots. The dialog opens on the choice made last. The
 * chart gets all the models trained, for the forecast of its menu.
 * First stage, a sample, until there are utilities to select from tables.
 *
 * @author Miquel Sas
 */
public class ActionSampleChart extends Action {

	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * The series and the slots of the time axis chosen last, or null if none
	 * was chosen yet.
	 */
	private SeriesChooser.Choice lastChoice;
	/**
	 * The models trained in Python, shared by the charts, so a model opened from
	 * one chart is not opened again from another.
	 */
	private final ModelCatalog catalog = new ModelCatalog();

	/**
	 * @param desktop  The desktop.
	 * @param database The database of the trading.
	 */
	public ActionSampleChart(Desktop desktop, TradeDatabase database) {
		super(desktop);
		this.database = database;
	}

	/**
	 * Reads the series with quotes, asks for one and opens its chart in the
	 * active dock. Without quotes, says so.
	 *
	 * @throws SQLException If the series or the time frame can not be read.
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
		SeriesChooser.Choice choice = SeriesChooser.choose(frame, series, lastChoice);
		if (choice == null) {
			return;
		}
		lastChoice = choice;
		Series chosen = choice.series();

		BarSource source = new QuotesBarSource(database, chosen.serverId(), chosen.instrumentId(),
				chosen.timeFrameId());
		StringBuilder title = new StringBuilder();
		title.append(chosen.serverId());
		title.append(" ");
		title.append(chosen.instrumentId());
		title.append(" ");
		title.append(chosen.timeFrameId());
		ChartView view = new ChartView(desktop, title.toString(), source, choice.mode(), catalog);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
