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
import java.util.ArrayList;
import java.util.List;

import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.log.Log;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.trade.TradeTexts;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.market.SeriesReader;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.training.TaskGenerateForecastData;
import msfx.lib.trade.ui.training.ForecastDataDialog;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.task.ExecutionView;

/**
 * Generates the training data of the forecast to a dataset folder (see
 * {@link TaskGenerateForecastData}): first asks for the series
 * ({@link ForecastDataDialog}). Only the series of the time
 * frames of minutes and hours are offered: the daily bars of the test server
 * wait for their rebuild from the hourly ones, and the weekly ones come after.
 * The dialog opens on the series chosen last.
 * <p>
 * Each call accepted opens the view of a new generation, ready to start: the
 * steps are written to its console, and a failure is shown in it. The pool has
 * one thread, so two generations never run at a time: a second one waits for
 * the first, and fails if it is of the same dataset, which then exists.
 *
 * @author Miquel Sas
 */
public class ActionGenerateForecastData extends Action {

	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * The key of the executions.
	 */
	private static final String EXECUTION_KEY = "lib.trade.generate_forecast";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "GENERATE-FORECAST";

	/**
	 * The pool of the generations, created on the first call. Its thread ends
	 * when it stays idle.
	 */
	private TaskPool pool;
	/**
	 * The series chosen last, or null if none was chosen yet.
	 */
	private Series lastSeries;

	/**
	 * @param desktop  The desktop.
	 * @param database The database of the trading.
	 */
	public ActionGenerateForecastData(Desktop desktop, TradeDatabase database) {
		super(desktop);
		this.database = database;
	}

	/**
	 * Reads the series of minutes and hours, asks for the one of the dataset
	 * and opens the view of a new generation in the active dock, ready to start.
	 * Without series, says so.
	 *
	 * @throws SQLException If the series can not be read.
	 */
	@Override
	protected void perform() throws SQLException {
		Session session = Session.getMaster();
		Desktop desktop = getDesktop();
		Stage frame = desktop.getFrame();
		SeriesReader reader = new SeriesReader(database);
		List<Series> all = reader.readSeries();
		List<Series> intraday = new ArrayList<>();
		for (Series one : all) {
			String unit = one.timeFrameUnit();
			boolean minutesOrHours = CatalogProviderTrade.UNIT_MINUTE.equals(unit)
					|| CatalogProviderTrade.UNIT_HOUR.equals(unit);
			if (minutesOrHours) {
				intraday.add(one);
			}
		}
		if (intraday.isEmpty()) {
			String message = session.getString(TradeTexts.Training.NO_SERIES);
			Alert alert = new Alert(Alert.AlertType.INFORMATION);
			alert.initOwner(frame);
			alert.setTitle(frame.getTitle());
			alert.setHeaderText(null);
			alert.setContentText(message);
			alert.showAndWait();
			return;
		}
		Series chosen = ForecastDataDialog.ask(frame, intraday, lastSeries);
		if (chosen == null) {
			return;
		}
		lastSeries = chosen;
		if (pool == null) {
			Log log = session.getLog();
			pool = new TaskPool(POOL_NAME, 1, log);
		}
		Task generation = new TaskGenerateForecastData(database, chosen);
		List<Task> tasks = List.of(generation);
		String title = session.getString(TradeTexts.Training.GENERATE_TITLE);
		TaskGroup group = new TaskGroup(EXECUTION_KEY, title, tasks);
		ExecutionView view = new ExecutionView(desktop, pool, group);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}
}
