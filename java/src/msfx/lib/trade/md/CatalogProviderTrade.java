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
package msfx.lib.trade.md;

import java.util.List;
import java.util.Objects;

import msfx.lib.md.CatalogProvider;
import msfx.lib.md.Column;
import msfx.lib.md.Domain;
import msfx.lib.md.Index;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.md.Value;

/**
 * Catalog provider of the domains and tables of the trading, shared by every
 * application that trades. The library does not know the schemas of each
 * application, so the provider defines its tables only in the schema given when
 * it is created. The tables of the charting data:
 * <ul>
 * <li>{@link #SERVERS}: the servers (brokers) the quotes come from.</li>
 * <li>{@link #INSTRUMENTS}: the instruments of each server.</li>
 * <li>{@link #TIME_FRAMES}: the periods of the bars, a closed list.</li>
 * <li>{@link #QUOTES}: the closed bars of an instrument of a server in a time
 * frame.</li>
 * </ul>
 * And that of the trading:
 * <ul>
 * <li>{@link #TRADING_PARAMETERS}: the costs of trading an instrument of a
 * server.</li>
 * </ul>
 * The key columns shared by the tables are defined by domains, so their texts
 * are translated once.
 *
 * @author Miquel Sas
 */
public class CatalogProviderTrade implements CatalogProvider {

	/**
	 * Domain of the code of a server.
	 */
	public static final String SERVER_ID = "SERVER_ID";
	/**
	 * Domain of the code of an instrument in the application.
	 */
	public static final String INSTRUMENT_ID = "INSTRUMENT_ID";
	/**
	 * Domain of the code of a time frame.
	 */
	public static final String TIME_FRAME_ID = "TIME_FRAME_ID";

	/**
	 * Table of the servers: one row per server, like IB, DUKASCOPY or TEST.
	 */
	public static final String SERVERS = "SERVERS";
	/**
	 * Column of {@link #SERVERS}: the description.
	 */
	public static final String SERVERS_DESCRIPTION = "DESCRIPTION";

	/**
	 * Table of the instruments: one row per instrument of a server.
	 */
	public static final String INSTRUMENTS = "INSTRUMENTS";
	/**
	 * Column of {@link #INSTRUMENTS}: the identifier of the instrument on the
	 * server, like the contract identifier of IB or EUR/USD on Dukascopy.
	 */
	public static final String INSTRUMENTS_SERVER_KEY = "SERVER_KEY";
	/**
	 * Column of {@link #INSTRUMENTS}: the description.
	 */
	public static final String INSTRUMENTS_DESCRIPTION = "DESCRIPTION";
	/**
	 * Column of {@link #INSTRUMENTS}: the type, one of the instrument types.
	 */
	public static final String INSTRUMENTS_INSTRUMENT_TYPE = "INSTRUMENT_TYPE";
	/**
	 * Column of {@link #INSTRUMENTS}: the number of decimals of the prices.
	 */
	public static final String INSTRUMENTS_PRICE_DECIMALS = "PRICE_DECIMALS";
	/**
	 * Column of {@link #INSTRUMENTS}: the number of decimals of a pip, forex
	 * only, zero for other instruments.
	 */
	public static final String INSTRUMENTS_PIP_DECIMALS = "PIP_DECIMALS";

	/**
	 * Instrument type: a currency pair.
	 */
	public static final String TYPE_FOREX = "FOREX";
	/**
	 * Instrument type: a contract for difference.
	 */
	public static final String TYPE_CFD = "CFD";
	/**
	 * Instrument type: a metal, like gold.
	 */
	public static final String TYPE_METAL = "METAL";
	/**
	 * Instrument type: a stock.
	 */
	public static final String TYPE_STOCK = "STOCK";
	/**
	 * Instrument type: an index.
	 */
	public static final String TYPE_INDEX = "INDEX";
	/**
	 * Instrument type: a future.
	 */
	public static final String TYPE_FUTURE = "FUTURE";

	/**
	 * Table of the time frames: the periods of the bars, a closed list.
	 */
	public static final String TIME_FRAMES = "TIME_FRAMES";
	/**
	 * Column of {@link #TIME_FRAMES}: the unit of the period, one of the
	 * units.
	 */
	public static final String TIME_FRAMES_UNIT = "UNIT";
	/**
	 * Column of {@link #TIME_FRAMES}: the number of units of the period.
	 */
	public static final String TIME_FRAMES_SIZE = "SIZE";
	/**
	 * Column of {@link #TIME_FRAMES}: the description.
	 */
	public static final String TIME_FRAMES_DESCRIPTION = "DESCRIPTION";

	/**
	 * Unit of a time frame: minute.
	 */
	public static final String UNIT_MINUTE = "M";
	/**
	 * Unit of a time frame: hour.
	 */
	public static final String UNIT_HOUR = "H";
	/**
	 * Unit of a time frame: day.
	 */
	public static final String UNIT_DAY = "D";
	/**
	 * Unit of a time frame: week.
	 */
	public static final String UNIT_WEEK = "W";

	/**
	 * Table of the quotes: the closed bars of an instrument of a server in a
	 * time frame.
	 */
	public static final String QUOTES = "QUOTES";
	/**
	 * Column of {@link #QUOTES}: the start time of the bar, in UTC.
	 */
	public static final String QUOTES_BAR_TIME = "BAR_TIME";
	/**
	 * Column of {@link #QUOTES}: the open price.
	 */
	public static final String QUOTES_OPEN = "OPEN";
	/**
	 * Column of {@link #QUOTES}: the high price.
	 */
	public static final String QUOTES_HIGH = "HIGH";
	/**
	 * Column of {@link #QUOTES}: the low price.
	 */
	public static final String QUOTES_LOW = "LOW";
	/**
	 * Column of {@link #QUOTES}: the close price.
	 */
	public static final String QUOTES_CLOSE = "CLOSE";

	/**
	 * Table of the trading parameters: the costs of trading an instrument of a
	 * server, in points, a pip in forex and a unit of the price in the rest.
	 */
	public static final String TRADING_PARAMETERS = "TRADING_PARAMETERS";
	/**
	 * Column of {@link #TRADING_PARAMETERS}: the spread, in points.
	 */
	public static final String TRADING_PARAMETERS_SPREAD = "SPREAD";
	/**
	 * Column of {@link #TRADING_PARAMETERS}: the slippage, in points.
	 */
	public static final String TRADING_PARAMETERS_SLIPPAGE = "SLIPPAGE";
	/**
	 * Column of {@link #TRADING_PARAMETERS}: the swap of a long position, in
	 * points a night.
	 */
	public static final String TRADING_PARAMETERS_SWAP_LONG = "SWAP_LONG";
	/**
	 * Column of {@link #TRADING_PARAMETERS}: the swap of a short position, in
	 * points a night.
	 */
	public static final String TRADING_PARAMETERS_SWAP_SHORT = "SWAP_SHORT";
	/**
	 * Column of {@link #TRADING_PARAMETERS}: the commission of each execution, in
	 * points.
	 */
	public static final String TRADING_PARAMETERS_COMMISSION = "COMMISSION";

	/**
	 * Length of the code of a server.
	 */
	private static final int SERVER_ID_LENGTH = 20;
	/**
	 * Length of the code of an instrument.
	 */
	private static final int INSTRUMENT_ID_LENGTH = 40;
	/**
	 * Length of the code of a time frame.
	 */
	private static final int TIME_FRAME_ID_LENGTH = 3;
	/**
	 * Length of the descriptions.
	 */
	private static final int DESCRIPTION_LENGTH = 200;

	/**
	 * The schema of the tables in the database of the application.
	 */
	private final String schema;
	/**
	 * The domain of the code of a server.
	 */
	private final Domain serverId;
	/**
	 * The domain of the code of an instrument.
	 */
	private final Domain instrumentId;
	/**
	 * The domain of the code of a time frame.
	 */
	private final Domain timeFrameId;
	/**
	 * The design of the table of the servers.
	 */
	private final Table servers;
	/**
	 * The design of the table of the instruments.
	 */
	private final Table instruments;
	/**
	 * The design of the table of the time frames.
	 */
	private final Table timeFrames;
	/**
	 * The design of the table of the quotes.
	 */
	private final Table quotes;
	/**
	 * The design of the table of the trading parameters.
	 */
	private final Table tradingParameters;

	/**
	 * @param schema The schema of the tables in the database of the application.
	 * @throws NullPointerException If the schema is null.
	 */
	public CatalogProviderTrade(String schema) {
		this.schema = Objects.requireNonNull(schema, "Schema can not be null");
		serverId = createServerId();
		instrumentId = createInstrumentId();
		timeFrameId = createTimeFrameId();
		servers = createServers(serverId);
		instruments = createInstruments(serverId, instrumentId);
		timeFrames = createTimeFrames(timeFrameId);
		quotes = createQuotes(serverId, instrumentId, timeFrameId);
		tradingParameters = createTradingParameters(serverId, instrumentId);
	}

	/**
	 * @return The domain of the code of a server.
	 */
	private static Domain createServerId() {
		Domain domain = new Domain(SERVER_ID, Types.STRING, SERVER_ID_LENGTH, -1);
		domain.setHeaderDefault("Server");
		domain.setLabelDefault("Server code");
		domain.setDescriptionDefault("Code of the server the quotes come from, like IB, DUKASCOPY or TEST");
		return domain;
	}

	/**
	 * @return The domain of the code of an instrument.
	 */
	private static Domain createInstrumentId() {
		Domain domain = new Domain(INSTRUMENT_ID, Types.STRING, INSTRUMENT_ID_LENGTH, -1);
		domain.setHeaderDefault("Instrument");
		domain.setLabelDefault("Instrument code");
		domain.setDescriptionDefault("Code of the instrument in the application, like EURUSD");
		return domain;
	}

	/**
	 * @return The domain of the code of a time frame.
	 */
	private static Domain createTimeFrameId() {
		Domain domain = new Domain(TIME_FRAME_ID, Types.STRING, TIME_FRAME_ID_LENGTH, -1);
		domain.setHeaderDefault("TF");
		domain.setLabelDefault("Time frame");
		domain.setDescriptionDefault("Code of the period of the bars, the unit and the size, like M05 or D01");
		return domain;
	}

	/**
	 * @param serverId The domain of the code of a server.
	 * @return The design of the table of the servers.
	 */
	private static Table createServers(Domain serverId) {
		Table table = new Table(SERVERS);
		table.setTitleDefault("Servers");
		table.setDescriptionDefault("Servers or brokers the quotes come from, and the test server of the local data");

		Column id = new Column(serverId);
		table.columns().add(id);

		Column description = new Column(SERVERS_DESCRIPTION, Types.STRING, DESCRIPTION_LENGTH, -1);
		description.setHeaderDefault("Description");
		description.setLabelDefault("Description");
		table.columns().add(description);

		Index primaryKey = new Index(table);
		primaryKey.addColumns(SERVER_ID);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @param serverId     The domain of the code of a server.
	 * @param instrumentId The domain of the code of an instrument.
	 * @return The design of the table of the instruments.
	 */
	private static Table createInstruments(Domain serverId, Domain instrumentId) {
		Table table = new Table(INSTRUMENTS);
		table.setTitleDefault("Instruments");
		table.setDescriptionDefault("Instruments of each server, with the precision of their prices");

		Column server = new Column(serverId);
		table.columns().add(server);

		Column id = new Column(instrumentId);
		table.columns().add(id);

		Column serverKey = new Column(INSTRUMENTS_SERVER_KEY, Types.STRING, 100, -1);
		serverKey.setHeaderDefault("Server key");
		serverKey.setLabelDefault("Key on the server");
		serverKey.setDescriptionDefault("Identifier of the instrument on the server, like EUR/USD on Dukascopy");
		table.columns().add(serverKey);

		Column description = new Column(INSTRUMENTS_DESCRIPTION, Types.STRING, DESCRIPTION_LENGTH, -1);
		description.setHeaderDefault("Description");
		description.setLabelDefault("Description");
		table.columns().add(description);

		Column type = new Column(INSTRUMENTS_INSTRUMENT_TYPE, Types.STRING, 10, -1);
		type.setHeaderDefault("Type");
		type.setLabelDefault("Instrument type");
		type.setPossibleValue(new Value(TYPE_FOREX), "Forex");
		type.setPossibleValue(new Value(TYPE_CFD), "CFD");
		type.setPossibleValue(new Value(TYPE_METAL), "Metal");
		type.setPossibleValue(new Value(TYPE_STOCK), "Stock");
		type.setPossibleValue(new Value(TYPE_INDEX), "Index");
		type.setPossibleValue(new Value(TYPE_FUTURE), "Future");
		table.columns().add(type);

		Column priceDecimals = new Column(INSTRUMENTS_PRICE_DECIMALS, Types.INTEGER, -1, -1);
		priceDecimals.setHeaderDefault("Dec");
		priceDecimals.setLabelDefault("Price decimals");
		priceDecimals.setDescriptionDefault("Number of decimals of the prices, the precision of the tick");
		table.columns().add(priceDecimals);

		Column pipDecimals = new Column(INSTRUMENTS_PIP_DECIMALS, Types.INTEGER, -1, -1);
		pipDecimals.setHeaderDefault("Pip dec");
		pipDecimals.setLabelDefault("Pip decimals");
		pipDecimals.setDescriptionDefault("Number of decimals of a pip, forex only, zero for other instruments");
		table.columns().add(pipDecimals);

		Index primaryKey = new Index(table);
		primaryKey.addColumns(SERVER_ID, INSTRUMENT_ID);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @param timeFrameId The domain of the code of a time frame.
	 * @return The design of the table of the time frames.
	 */
	private static Table createTimeFrames(Domain timeFrameId) {
		Table table = new Table(TIME_FRAMES);
		table.setTitleDefault("Time frames");
		table.setDescriptionDefault("Periods of the bars, a closed list that the programs depend on");

		Column id = new Column(timeFrameId);
		table.columns().add(id);

		Column unit = new Column(TIME_FRAMES_UNIT, Types.STRING, 1, -1);
		unit.setHeaderDefault("Unit");
		unit.setLabelDefault("Unit");
		unit.setDescriptionDefault("Unit of the period, a closed list that the programs depend on");
		unit.setPossibleValue(new Value(UNIT_MINUTE), "Minute");
		unit.setPossibleValue(new Value(UNIT_HOUR), "Hour");
		unit.setPossibleValue(new Value(UNIT_DAY), "Day");
		unit.setPossibleValue(new Value(UNIT_WEEK), "Week");
		table.columns().add(unit);

		Column size = new Column(TIME_FRAMES_SIZE, Types.INTEGER, -1, -1);
		size.setHeaderDefault("Size");
		size.setLabelDefault("Size");
		size.setDescriptionDefault("Number of units of the period");
		table.columns().add(size);

		Column description = new Column(TIME_FRAMES_DESCRIPTION, Types.STRING, DESCRIPTION_LENGTH, -1);
		description.setHeaderDefault("Description");
		description.setLabelDefault("Description");
		table.columns().add(description);

		Index primaryKey = new Index(table);
		primaryKey.addColumns(TIME_FRAME_ID);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @param serverId     The domain of the code of a server.
	 * @param instrumentId The domain of the code of an instrument.
	 * @param timeFrameId  The domain of the code of a time frame.
	 * @return The design of the table of the quotes, keyed by server,
	 *         instrument, time frame and the start time of the bar.
	 */
	private static Table createQuotes(Domain serverId, Domain instrumentId, Domain timeFrameId) {
		Table table = new Table(QUOTES);
		table.setTitleDefault("Quotes");
		table.setDescriptionDefault("Closed bars of an instrument of a server in a time frame, mid prices");

		Column server = new Column(serverId);
		table.columns().add(server);

		Column instrument = new Column(instrumentId);
		table.columns().add(instrument);

		Column timeFrame = new Column(timeFrameId);
		table.columns().add(timeFrame);

		Column barTime = new Column(QUOTES_BAR_TIME, Types.DATETIME, -1, -1);
		barTime.setHeaderDefault("Time");
		barTime.setLabelDefault("Bar time");
		barTime.setDescriptionDefault("Start time of the bar, in UTC");
		barTime.setNullable(false);
		table.columns().add(barTime);

		Column open = new Column(QUOTES_OPEN, Types.DOUBLE, -1, -1);
		open.setHeaderDefault("Open");
		open.setLabelDefault("Open price");
		table.columns().add(open);

		Column high = new Column(QUOTES_HIGH, Types.DOUBLE, -1, -1);
		high.setHeaderDefault("High");
		high.setLabelDefault("High price");
		table.columns().add(high);

		Column low = new Column(QUOTES_LOW, Types.DOUBLE, -1, -1);
		low.setHeaderDefault("Low");
		low.setLabelDefault("Low price");
		table.columns().add(low);

		Column close = new Column(QUOTES_CLOSE, Types.DOUBLE, -1, -1);
		close.setHeaderDefault("Close");
		close.setLabelDefault("Close price");
		table.columns().add(close);

		Index primaryKey = new Index(table);
		primaryKey.addColumns(SERVER_ID, INSTRUMENT_ID, TIME_FRAME_ID, QUOTES_BAR_TIME);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @param serverId     The domain of the code of a server.
	 * @param instrumentId The domain of the code of an instrument.
	 * @return The design of the table of the trading parameters, keyed by server
	 *         and instrument.
	 */
	private static Table createTradingParameters(Domain serverId, Domain instrumentId) {
		Table table = new Table(TRADING_PARAMETERS);
		table.setTitleDefault("Trading parameters");
		table.setDescriptionDefault("Costs of trading an instrument of a server, in points (a pip in forex)");

		Column server = new Column(serverId);
		table.columns().add(server);

		Column instrument = new Column(instrumentId);
		table.columns().add(instrument);

		Column spread = new Column(TRADING_PARAMETERS_SPREAD, Types.DOUBLE, -1, -1);
		spread.setHeaderDefault("Spread");
		spread.setLabelDefault("Spread");
		spread.setDescriptionDefault("Difference between the ask and the bid, in points, charged once at the entry");
		table.columns().add(spread);

		Column slippage = new Column(TRADING_PARAMETERS_SLIPPAGE, Types.DOUBLE, -1, -1);
		slippage.setHeaderDefault("Slippage");
		slippage.setLabelDefault("Slippage");
		slippage.setDescriptionDefault("Points lost each time an order is executed at the price of the market");
		table.columns().add(slippage);

		Column swapLong = new Column(TRADING_PARAMETERS_SWAP_LONG, Types.DOUBLE, -1, -1);
		swapLong.setHeaderDefault("Swap long");
		swapLong.setLabelDefault("Swap of a long position");
		swapLong.setDescriptionDefault("Points charged for each night a long position stays open, zero for none");
		table.columns().add(swapLong);

		Column swapShort = new Column(TRADING_PARAMETERS_SWAP_SHORT, Types.DOUBLE, -1, -1);
		swapShort.setHeaderDefault("Swap short");
		swapShort.setLabelDefault("Swap of a short position");
		swapShort.setDescriptionDefault("Points charged for each night a short position stays open, zero for none");
		table.columns().add(swapShort);

		Column commission = new Column(TRADING_PARAMETERS_COMMISSION, Types.DOUBLE, -1, -1);
		commission.setHeaderDefault("Commission");
		commission.setLabelDefault("Commission of an execution");
		commission.setDescriptionDefault("Points charged at the entry and at the exit, zero for none");
		table.columns().add(commission);

		Index primaryKey = new Index(table);
		primaryKey.addColumns(SERVER_ID, INSTRUMENT_ID);
		table.setPrimaryKey(primaryKey);
		return table;
	}

	/**
	 * @return The namespace of the tables in the keys of their texts, lib.trade.
	 */
	@Override
	public String getNamespace() {
		return "lib.trade";
	}

	/**
	 * @param name The domain name.
	 * @return The domain, or null if it is not one of the provider.
	 */
	@Override
	public Domain getDomain(String name) {
		if (SERVER_ID.equalsIgnoreCase(name)) {
			return serverId;
		}
		if (INSTRUMENT_ID.equalsIgnoreCase(name)) {
			return instrumentId;
		}
		if (TIME_FRAME_ID.equalsIgnoreCase(name)) {
			return timeFrameId;
		}
		return null;
	}

	/**
	 * @param schema The schema.
	 * @param name   The table name.
	 * @return The design of the table, or null if it is not a table of the
	 *         provider or the schema is not the one of the provider.
	 */
	@Override
	public Table getTable(String schema, String name) {
		if (!this.schema.equalsIgnoreCase(schema)) {
			return null;
		}
		if (SERVERS.equalsIgnoreCase(name)) {
			return servers;
		}
		if (INSTRUMENTS.equalsIgnoreCase(name)) {
			return instruments;
		}
		if (TIME_FRAMES.equalsIgnoreCase(name)) {
			return timeFrames;
		}
		if (QUOTES.equalsIgnoreCase(name)) {
			return quotes;
		}
		if (TRADING_PARAMETERS.equalsIgnoreCase(name)) {
			return tradingParameters;
		}
		return null;
	}

	/**
	 * @return The names of the domains.
	 */
	@Override
	public List<String> getAllDomainNames() {
		return List.of(SERVER_ID, INSTRUMENT_ID, TIME_FRAME_ID);
	}

	/**
	 * @param schema The schema.
	 * @return The names of the tables if the schema is the one of the provider,
	 *         otherwise an empty list.
	 */
	@Override
	public List<String> getAllTableNames(String schema) {
		if (!this.schema.equalsIgnoreCase(schema)) {
			return List.of();
		}
		return List.of(SERVERS, INSTRUMENTS, TIME_FRAMES, QUOTES, TRADING_PARAMETERS);
	}
}
