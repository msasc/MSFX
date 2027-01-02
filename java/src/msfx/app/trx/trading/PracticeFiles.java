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

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import msfx.app.trx.training.TaskGenerateForecastData;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.position.Decision;
import msfx.lib.trade.position.OrdersChange;
import msfx.lib.trade.position.Side;
import msfx.lib.trade.position.Trade;
import msfx.lib.trade.position.TradingParameters;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;
import msfx.lib.util.json.JSONWriter;

/**
 * The files of a session, of a person or of the monkey, in a folder of the runs of the
 * trading: its settings, its decisions, and its trades with the changes of their
 * orders. They are written whole after each decision, and the folder is created
 * with the first one.
 *
 * @author Miquel Sas
 */
public final class PracticeFiles {

	/**
	 * The folder of the trading in the runs.
	 */
	static final String SCHEME = "trading";
	/**
	 * The period of the history of the sessions.
	 */
	private static final String PERIOD = "training";
	/**
	 * The format of the moment in the name of the folder.
	 */
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");

	/**
	 * The folder of the session.
	 */
	private final File folder;
	/**
	 * The name of who trades, like person.
	 */
	private final String trader;
	/**
	 * The series.
	 */
	private final Series series;
	/**
	 * What does not change during the session.
	 */
	private final JSONObject settings;

	/**
	 * @param runs       The folder of the runs of the trading.
	 * @param trader     The name of who trades, like person.
	 * @param userId     The user of the session of the application, or null if there is
	 *                   none.
	 * @param choice     The series, and how its images are.
	 * @param parameters The costs of its instrument.
	 * @param stopLoss   The distance of the stop loss suggested, in units.
	 * @param stopProfit The distance of the stop profit suggested, in units.
	 */
	public PracticeFiles(File runs, String trader, String userId, PlayerDialog.Choice choice,
			TradingParameters parameters, BigDecimal stopLoss, BigDecimal stopProfit) {
		this.trader = trader;
		series = choice.series();
		StringBuilder name = new StringBuilder();
		name.append(STAMP.format(LocalDateTime.now()));
		name.append("-");
		name.append(trader);
		name.append("-");
		name.append(TaskGenerateForecastData.getDatasetName(series));
		folder = new File(runs, name.toString());
		JSONObject images = choice.images().toJSON();
		JSONObject suggested = new JSONObject();
		suggested.put("stopLoss", stopLoss);
		suggested.put("stopProfit", stopProfit);
		settings = new JSONObject();
		if (userId != null) {
			settings.put("user", userId);
		}
		settings.put("series", createSeries());
		settings.put("costs", parameters.toJSON());
		settings.put("images", images);
		settings.put("suggestedUnits", suggested);
	}

	/**
	 * Keeps the seed of a trader that decides at random, to repeat its session.
	 *
	 * @param seed The seed.
	 */
	public void putSeed(long seed) {
		settings.put("seed", seed);
	}

	/**
	 * Keeps the longest wait of the monkey after a trade.
	 *
	 * @param waitFactor The wait, in times the bars of the trade.
	 */
	public void putWaitFactor(BigDecimal waitFactor) {
		settings.put("waitFactor", waitFactor);
	}

	/**
	 * @return The folder of the session.
	 */
	public File getFolder() {
		return folder;
	}

	/**
	 * Writes the files with what the session has until now. A position open is
	 * among the trades, valued at the last close.
	 *
	 * @param session The session.
	 * @param ended   Whether it has ended.
	 * @throws IOException If a file can not be written.
	 */
	public void write(PracticeSession session, boolean ended) throws IOException {
		if (!folder.isDirectory() && !folder.mkdirs()) {
			throw new IOException("The folder can not be created: ".concat(folder.getPath()));
		}
		settings.put("fromTime", session.getFromTime());
		settings.put("toTime", session.getToTime());
		settings.put("ended", ended);
		write("settings.json", settings);

		JSONArray decisions = new JSONArray();
		for (PracticeSession.Taken taken : session.getDecisions()) {
			decisions.add(describe(taken));
		}
		JSONObject decided = new JSONObject();
		decided.put("decisions", decisions);
		write("decisions.json", decided);

		List<Trade> all = new ArrayList<>(session.getTrades());
		Trade open = session.getOpenTrade();
		if (open != null) {
			all.add(open);
		}
		JSONArray trades = new JSONArray();
		for (Trade trade : all) {
			trades.add(describe(trade));
		}
		JSONObject traded = new JSONObject();
		traded.put("rule", trader);
		traded.put("period", PERIOD);
		traded.put("series", createSeries());
		traded.put("trades", trades);
		StringBuilder name = new StringBuilder();
		name.append("trades-");
		name.append(PERIOD);
		name.append("-");
		name.append(trader);
		name.append(".json");
		write(name.toString(), traded);
	}

	/**
	 * @return The codes of the series.
	 */
	private JSONObject createSeries() {
		JSONObject described = new JSONObject();
		described.put("server", series.serverId());
		described.put("instrument", series.instrumentId());
		described.put("timeFrame", series.timeFrameId());
		return described;
	}

	/**
	 * @param taken A decision taken.
	 * @return Its description.
	 */
	private static JSONObject describe(PracticeSession.Taken taken) {
		JSONObject described = new JSONObject();
		described.put("time", taken.time());
		Decision decision = taken.decision();
		switch (decision) {
		case Decision.Open open:
			described.put("decision", "open");
			described.put("side", getCode(open.side()));
			putOrders(described, open.stopLoss(), open.stopProfit());
			break;
		case Decision.Move move:
			described.put("decision", "move");
			putOrders(described, move.stopLoss(), move.stopProfit());
			break;
		case Decision.Close close:
			described.put("decision", "close");
			break;
		case Decision.Wait wait:
			throw new IllegalArgumentException("To wait is not kept");
		case Decision.OpenAtDistances open:
			throw new IllegalArgumentException("A person places the orders at prices");
		}
		described.put("executed", taken.executed());
		return described;
	}

	/**
	 * Describes a trade, with the changes of its orders.
	 *
	 * @param trade The trade.
	 * @return Its description.
	 */
	private static JSONObject describe(Trade trade) {
		JSONObject described = new JSONObject();
		described.put("side", getCode(trade.side()));
		described.put("entryTime", trade.entryTime());
		described.put("entryPrice", trade.entryPrice(), 8);
		putOrders(described, trade.stopLoss(), trade.stopProfit());
		described.put("exitTime", trade.exitTime());
		described.put("exitPrice", trade.exitPrice(), 8);
		described.put("reason", trade.reason().name().toLowerCase(Locale.ROOT));
		described.put("bars", trade.getBars());
		described.put("spread", trade.spread(), 4);
		described.put("slippage", trade.slippage(), 4);
		described.put("swap", trade.swap(), 4);
		described.put("commission", trade.commission(), 4);
		described.put("points", trade.points(), 4);
		described.put("percent", trade.percent(), 6);
		JSONArray changes = new JSONArray();
		for (OrdersChange change : trade.changes()) {
			JSONObject moved = new JSONObject();
			moved.put("time", change.time());
			putOrders(moved, change.stopLoss(), change.stopProfit());
			changes.add(moved);
		}
		described.put("changes", changes);
		return described;
	}

	/**
	 * Puts the prices of the two orders.
	 *
	 * @param described  Where they go.
	 * @param stopLoss   The price of the stop loss.
	 * @param stopProfit The price of the stop profit.
	 */
	private static void putOrders(JSONObject described, double stopLoss, double stopProfit) {
		described.put("stopLoss", stopLoss, 8);
		described.put("stopProfit", stopProfit, 8);
	}

	/**
	 * @param side A side.
	 * @return Its code, long or short.
	 */
	private static String getCode(Side side) {
		String code = side.name().toLowerCase(Locale.ROOT);
		return code;
	}

	/**
	 * Writes a file.
	 *
	 * @param name    Its name.
	 * @param content Its content.
	 * @throws IOException If it can not be written.
	 */
	private void write(String name, JSONObject content) throws IOException {
		File file = new File(folder, name);
		JSONWriter writer = new JSONWriter(true);
		try (FileOutputStream stream = new FileOutputStream(file);
				Writer out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
			writer.write(out, content);
		}
	}
}
