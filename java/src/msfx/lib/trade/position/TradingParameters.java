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
package msfx.lib.trade.position;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QSelect;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.trade.market.Series;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.util.json.JSONObject;

/**
 * The costs of trading an instrument of a server, in points, as the table
 * {@link CatalogProviderTrade#TRADING_PARAMETERS} keeps them, with the price of a
 * point: a pip in forex, a unit of the price in the rest.
 *
 * @param serverId     The code of the server.
 * @param instrumentId The code of the instrument.
 * @param spread       The spread, charged once at the entry.
 * @param slippage     The slippage of each execution at the price of the market.
 * @param swapLong     The swap of each night of a long position, a charge or
 *                     zero.
 * @param swapShort    The swap of each night of a short position, a charge or
 *                     zero.
 * @param commission   The commission of each execution, the entry and any exit,
 *                     or zero.
 * @param point        The price of a point.
 *
 * @author Miquel Sas
 */
public record TradingParameters(String serverId, String instrumentId, double spread, double slippage, double swapLong,
		double swapShort, double commission, double point) {

	/**
	 * Reads the parameters of every instrument that has them.
	 *
	 * @param database The database of the trading.
	 * @return The parameters, ordered by server and instrument.
	 * @throws SQLException If the tables can not be read.
	 */
	public static List<TradingParameters> readAll(TradeDatabase database) throws SQLException {
		DBEngine db = database.getEngine();
		Table table = database.getTable(CatalogProviderTrade.TRADING_PARAMETERS);
		Table instruments = database.getTable(CatalogProviderTrade.INSTRUMENTS);
		ColumnList columns = table.columns();
		Column serverColumn = columns.get(CatalogProviderTrade.SERVER_ID);
		Column instrumentColumn = columns.get(CatalogProviderTrade.INSTRUMENT_ID);
		Column spreadColumn = columns.get(CatalogProviderTrade.TRADING_PARAMETERS_SPREAD);
		Column slippageColumn = columns.get(CatalogProviderTrade.TRADING_PARAMETERS_SLIPPAGE);
		Column swapLongColumn = columns.get(CatalogProviderTrade.TRADING_PARAMETERS_SWAP_LONG);
		Column swapShortColumn = columns.get(CatalogProviderTrade.TRADING_PARAMETERS_SWAP_SHORT);
		Column commissionColumn = columns.get(CatalogProviderTrade.TRADING_PARAMETERS_COMMISSION);
		Column pipColumn = instruments.columns().get(CatalogProviderTrade.INSTRUMENTS_PIP_DECIMALS);
		QSelect select = new QSelect(db);
		select.from(table, "P");
		select.innerJoin(instruments, "I", "P.SERVER_ID = I.SERVER_ID AND P.INSTRUMENT_ID = I.INSTRUMENT_ID");
		select.addColumn("P.SERVER_ID", CatalogProviderTrade.SERVER_ID, serverColumn);
		select.addColumn("P.INSTRUMENT_ID", CatalogProviderTrade.INSTRUMENT_ID, instrumentColumn);
		select.addColumn("P.SPREAD", CatalogProviderTrade.TRADING_PARAMETERS_SPREAD, spreadColumn);
		select.addColumn("P.SLIPPAGE", CatalogProviderTrade.TRADING_PARAMETERS_SLIPPAGE, slippageColumn);
		select.addColumn("P.SWAP_LONG", CatalogProviderTrade.TRADING_PARAMETERS_SWAP_LONG, swapLongColumn);
		select.addColumn("P.SWAP_SHORT", CatalogProviderTrade.TRADING_PARAMETERS_SWAP_SHORT, swapShortColumn);
		select.addColumn("P.COMMISSION", CatalogProviderTrade.TRADING_PARAMETERS_COMMISSION, commissionColumn);
		select.addColumn("I.PIP_DECIMALS", CatalogProviderTrade.INSTRUMENTS_PIP_DECIMALS, pipColumn);
		select.orderBy(CatalogProviderTrade.SERVER_ID, CatalogProviderTrade.INSTRUMENT_ID);
		List<Record> records = select.readList();
		List<TradingParameters> all = new ArrayList<>();
		for (Record record : records) {
			String serverId = record.getValue(0).getString();
			String instrumentId = record.getValue(1).getString();
			double spread = record.getValue(2).getDouble();
			double slippage = record.getValue(3).getDouble();
			double swapLong = record.getValue(4).getDouble();
			double swapShort = record.getValue(5).getDouble();
			double commission = record.getValue(6).getDouble();
			int pipDecimals = record.getValue(7).getInteger();
			double point = BigDecimal.ONE.movePointLeft(pipDecimals).doubleValue();
			TradingParameters one = new TradingParameters(serverId, instrumentId, spread, slippage, swapLong, swapShort,
					commission, point);
			all.add(one);
		}
		return all;
	}

	/**
	 * Finds the parameters of an instrument.
	 *
	 * @param all          The parameters read.
	 * @param serverId     The code of the server, or null if not known.
	 * @param instrumentId The code of the instrument, or null if not known.
	 * @return The parameters, or null if the instrument has none.
	 */
	public static TradingParameters find(List<TradingParameters> all, String serverId, String instrumentId) {
		for (TradingParameters one : all) {
			if (one.serverId().equals(serverId) && one.instrumentId().equals(instrumentId)) {
				return one;
			}
		}
		return null;
	}

	/**
	 * Chooses the series where one can trade.
	 *
	 * @param all    The parameters read.
	 * @param series The series with quotes.
	 * @return Those whose instrument has its parameters, in the same order.
	 */
	public static List<Series> findSeries(List<TradingParameters> all, List<Series> series) {
		List<Series> found = new ArrayList<>();
		for (Series one : series) {
			TradingParameters parameters = find(all, one.serverId(), one.instrumentId());
			if (parameters != null) {
				found.add(one);
			}
		}
		return found;
	}

	/**
	 * Turns the points into prices.
	 *
	 * @return The costs, as prices.
	 */
	public TradingCosts createCosts() {
		double spreadPrice = spread * point;
		double slippagePrice = slippage * point;
		double swapLongPrice = swapLong * point;
		double swapShortPrice = swapShort * point;
		double commissionPrice = commission * point;
		TradingCosts costs = new TradingCosts(point, spreadPrice, slippagePrice, swapLongPrice, swapShortPrice,
				commissionPrice);
		return costs;
	}

	/**
	 * @return The costs in points, and the point.
	 */
	public JSONObject toJSON() {
		JSONObject costs = new JSONObject();
		costs.put("spread", spread);
		costs.put("slippage", slippage);
		costs.put("swapLong", swapLong);
		costs.put("swapShort", swapShort);
		costs.put("commission", commission);
		costs.put("point", point);
		return costs;
	}
}
