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
package msfx.lib.trade.market;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.LongStream;

import msfx.lib.db.DBEngine;
import msfx.lib.db.query.Logical;
import msfx.lib.db.query.QSelect;
import msfx.lib.db.query.QWhere;
import msfx.lib.md.Column;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Domain;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Types;
import msfx.lib.md.Value;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.util.Dates;

/**
 * The source of the bars of a chart over the table of the quotes: the quotes
 * of an instrument of a server in a time frame. Each read is a select of the
 * range asked; the chart keeps what it reads in its cache.
 *
 * @author Miquel Sas
 */
public class QuotesBarSource implements BarSource {

	/**
	 * The alias of the table of the quotes in the selects.
	 */
	private static final String ALIAS = "Q";
	/**
	 * The alias of the column of the time of the first or the last bar.
	 */
	private static final String TIME = "BOUND_TIME";

	/**
	 * The engine of the database.
	 */
	private final DBEngine db;
	/**
	 * The table of the quotes.
	 */
	private final Table quotes;
	/**
	 * The code of the server.
	 */
	private final Value serverId;
	/**
	 * The code of the instrument.
	 */
	private final Value instrumentId;
	/**
	 * The code of the time frame.
	 */
	private final Value timeFrameId;
	/**
	 * The period of the time frame.
	 */
	private final Duration period;
	/**
	 * The number of decimals of the prices of the instrument.
	 */
	private final int priceDecimals;

	/**
	 * Creates the source, reading the unit and the size of the time frame and
	 * the decimals of the prices of the instrument.
	 *
	 * @param database     The database of the trading.
	 * @param serverId     The code of the server.
	 * @param instrumentId The code of the instrument.
	 * @param timeFrameId  The code of the time frame.
	 * @throws SQLException If the time frame or the instrument can not be read
	 *                      or does not exist.
	 */
	public QuotesBarSource(TradeDatabase database, String serverId, String instrumentId, String timeFrameId)
			throws SQLException {
		this.db = database.getEngine();
		this.quotes = database.getTable(CatalogProviderTrade.QUOTES);
		this.serverId = new Value(serverId);
		this.instrumentId = new Value(instrumentId);
		this.timeFrameId = new Value(timeFrameId);
		Table timeFrames = database.getTable(CatalogProviderTrade.TIME_FRAMES);
		this.period = readPeriod(timeFrames, timeFrameId);
		Table instruments = database.getTable(CatalogProviderTrade.INSTRUMENTS);
		this.priceDecimals = readPriceDecimals(instruments, serverId, instrumentId);
	}

	/**
	 * Reads the number of decimals of the prices of the instrument.
	 *
	 * @param instruments The table of the instruments.
	 * @param server      The code of the server.
	 * @param instrument  The code of the instrument.
	 * @return The decimals.
	 * @throws SQLException If the instrument can not be read or does not exist.
	 */
	private int readPriceDecimals(Table instruments, String server, String instrument) throws SQLException {
		ColumnList columns = instruments.columns();
		Column decimalsColumn = columns.get(CatalogProviderTrade.INSTRUMENTS_PRICE_DECIMALS);
		QSelect select = new QSelect(db);
		select.from(instruments, "I");
		select.addColumn("I.PRICE_DECIMALS", CatalogProviderTrade.INSTRUMENTS_PRICE_DECIMALS, decimalsColumn);
		QWhere where = select.getWhere();
		where.cond("I.SERVER_ID = ?", serverId);
		where.cond(Logical.AND, "I.INSTRUMENT_ID = ?", instrumentId);
		List<Record> records = select.readList();
		if (records.isEmpty()) {
			StringBuilder msg = new StringBuilder();
			msg.append("Instrument ");
			msg.append(instrument);
			msg.append(" of server ");
			msg.append(server);
			msg.append(" not found");
			throw new SQLException(msg.toString());
		}
		Record record = records.get(0);
		Value decimalsValue = record.getValue(0);
		int decimals = decimalsValue.getInteger();
		return decimals;
	}

	/**
	 * Reads the period of a time frame from its unit and size.
	 *
	 * @param timeFrames The table of the time frames.
	 * @param id         The code of the time frame.
	 * @return The period.
	 * @throws SQLException If the time frame can not be read or does not exist.
	 */
	private Duration readPeriod(Table timeFrames, String id) throws SQLException {
		ColumnList columns = timeFrames.columns();
		Column unitColumn = columns.get(CatalogProviderTrade.TIME_FRAMES_UNIT);
		Column sizeColumn = columns.get(CatalogProviderTrade.TIME_FRAMES_SIZE);
		QSelect select = new QSelect(db);
		select.from(timeFrames, "T");
		select.addColumn("T.UNIT", CatalogProviderTrade.TIME_FRAMES_UNIT, unitColumn);
		select.addColumn("T.SIZE", CatalogProviderTrade.TIME_FRAMES_SIZE, sizeColumn);
		QWhere where = select.getWhere();
		where.cond("T.TIME_FRAME_ID = ?", timeFrameId);
		List<Record> records = select.readList();
		if (records.isEmpty()) {
			StringBuilder msg = new StringBuilder();
			msg.append("Time frame ");
			msg.append(id);
			msg.append(" not found");
			throw new SQLException(msg.toString());
		}
		Record record = records.get(0);
		Value unitValue = record.getValue(0);
		Value sizeValue = record.getValue(1);
		String unit = unitValue.getString();
		int size = sizeValue.getInteger();
		Duration duration = switch (unit) {
			case CatalogProviderTrade.UNIT_MINUTE:
				yield Duration.ofMinutes(size);
			case CatalogProviderTrade.UNIT_HOUR:
				yield Duration.ofHours(size);
			case CatalogProviderTrade.UNIT_DAY:
				yield Duration.ofDays(size);
			case CatalogProviderTrade.UNIT_WEEK:
				yield Duration.ofDays(7L * size);
			default: {
				StringBuilder msg = new StringBuilder();
				msg.append("Time frame ");
				msg.append(id);
				msg.append(": unknown unit ");
				msg.append(unit);
				throw new SQLException(msg.toString());
			}
		};
		return duration;
	}

	/**
	 * @return The period of the time frame.
	 */
	@Override
	public Duration getPeriod() {
		return period;
	}

	/**
	 * @return The number of decimals of the prices of the instrument.
	 */
	@Override
	public int getPriceDecimals() {
		return priceDecimals;
	}

	/**
	 * @return The start time of the first quote, in milliseconds since the
	 *         epoch, or -1 if there are no quotes.
	 * @throws SQLException If the quotes can not be read.
	 */
	@Override
	public long getFirstTime() throws SQLException {
		long millis = readTime("MIN");
		return millis;
	}

	/**
	 * @return The start time of the last quote, in milliseconds since the epoch,
	 *         or -1 if there are no quotes.
	 * @throws SQLException If the quotes can not be read.
	 */
	@Override
	public long getLastTime() throws SQLException {
		long millis = readTime("MAX");
		return millis;
	}

	/**
	 * Reads the time of the first or the last quote of the series.
	 *
	 * @param function The aggregate function of the bar time, MIN or MAX.
	 * @return The time, in milliseconds since the epoch, or -1 if there are no
	 *         quotes.
	 * @throws SQLException If the quotes can not be read.
	 */
	private long readTime(String function) throws SQLException {
		Domain domain = new Domain(TIME, Types.DATETIME, -1, -1);
		StringBuilder expr = new StringBuilder();
		expr.append(function);
		expr.append("(Q.BAR_TIME)");
		QSelect select = new QSelect(db);
		select.from(quotes, ALIAS);
		select.addColumn(expr.toString(), TIME, domain);
		addSeries(select.getWhere());
		List<Record> records = select.readList();
		Record record = records.get(0);
		Value value = record.getValue(0);
		if (value.isNull()) {
			return -1;
		}
		LocalDateTime time = value.getDateTime();
		long millis = Dates.toEpochMilli(time);
		return millis;
	}

	/**
	 * Reads the start times of all the quotes of the series, only the bar time
	 * along the primary key, streamed without building records.
	 *
	 * @return The times, in ascending order, empty if there are no quotes.
	 * @throws SQLException If the quotes can not be read.
	 */
	@Override
	public long[] readTimes() throws SQLException {
		ColumnList columns = quotes.columns();
		Column timeColumn = columns.get(CatalogProviderTrade.QUOTES_BAR_TIME);
		QSelect select = new QSelect(db);
		select.from(quotes, ALIAS);
		select.addColumn("Q.BAR_TIME", CatalogProviderTrade.QUOTES_BAR_TIME, timeColumn);
		QWhere where = select.getWhere();
		addSeries(where);
		select.orderBy(CatalogProviderTrade.QUOTES_BAR_TIME);
		LongStream.Builder times = LongStream.builder();
		QSelect.Callback addTime = rs -> {
			Value[] values = select.getValues(rs);
			LocalDateTime time = values[0].getDateTime();
			long millis = Dates.toEpochMilli(time);
			times.add(millis);
			return true;
		};
		select.readCallback(addTime);
		LongStream stream = times.build();
		long[] array = stream.toArray();
		return array;
	}

	/**
	 * Reads all the bars of the series, without the empty slots.
	 *
	 * @return The sequence of the bars.
	 * @throws SQLException If the quotes can not be read, or there are none.
	 */
	public BarSequence readSequence() throws SQLException {
		long firstTime = getFirstTime();
		long lastTime = getLastTime();
		if (firstTime < 0 || lastTime < 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("There are no quotes of ");
			msg.append(instrumentId.getString());
			msg.append(" ");
			msg.append(timeFrameId.getString());
			msg.append(" in server ");
			msg.append(serverId.getString());
			throw new SQLException(msg.toString());
		}
		long periodMillis = period.toMillis();
		long firstSlot = Slots.slotOf(firstTime, periodMillis);
		long lastSlot = Slots.slotOf(lastTime, periodMillis);
		int slots = (int) (lastSlot - firstSlot + 1);
		Bars all = new Bars(periodMillis, firstSlot, slots);
		readBars(all);
		BarSequence sequence = new BarSequence(all);
		return sequence;
	}

	/**
	 * Reads the quotes of the range of the bars and sets them.
	 *
	 * @param bars The bars, empty, that give the range.
	 * @throws SQLException If the quotes can not be read.
	 */
	@Override
	public void readBars(Bars bars) throws SQLException {
		ColumnList columns = quotes.columns();
		Column timeColumn = columns.get(CatalogProviderTrade.QUOTES_BAR_TIME);
		Column openColumn = columns.get(CatalogProviderTrade.QUOTES_OPEN);
		Column highColumn = columns.get(CatalogProviderTrade.QUOTES_HIGH);
		Column lowColumn = columns.get(CatalogProviderTrade.QUOTES_LOW);
		Column closeColumn = columns.get(CatalogProviderTrade.QUOTES_CLOSE);
		QSelect select = new QSelect(db);
		select.from(quotes, ALIAS);
		select.addColumn("Q.BAR_TIME", CatalogProviderTrade.QUOTES_BAR_TIME, timeColumn);
		select.addColumn("Q.OPEN", CatalogProviderTrade.QUOTES_OPEN, openColumn);
		select.addColumn("Q.HIGH", CatalogProviderTrade.QUOTES_HIGH, highColumn);
		select.addColumn("Q.LOW", CatalogProviderTrade.QUOTES_LOW, lowColumn);
		select.addColumn("Q.CLOSE", CatalogProviderTrade.QUOTES_CLOSE, closeColumn);
		QWhere where = select.getWhere();
		addSeries(where);
		long fromMillis = bars.getFromTime();
		long toMillis = bars.getToTime();
		LocalDateTime fromTime = Dates.fromEpochMilli(fromMillis);
		LocalDateTime toTime = Dates.fromEpochMilli(toMillis);
		Value from = new Value(fromTime);
		Value to = new Value(toTime);
		where.cond(Logical.AND, "Q.BAR_TIME >= ?", from);
		where.cond(Logical.AND, "Q.BAR_TIME < ?", to);
		QSelect.Callback setBar = rs -> {
			Value[] values = select.getValues(rs);
			LocalDateTime time = values[0].getDateTime();
			long millis = Dates.toEpochMilli(time);
			double open = values[1].getDouble();
			double high = values[2].getDouble();
			double low = values[3].getDouble();
			double close = values[4].getDouble();
			bars.set(millis, open, high, low, close);
			return true;
		};
		select.readCallback(setBar);
	}

	/**
	 * Adds the conditions of the series, the server, the instrument and the
	 * time frame, as the first conditions of a WHERE clause.
	 *
	 * @param where The WHERE clause.
	 */
	private void addSeries(QWhere where) {
		where.cond("Q.SERVER_ID = ?", serverId);
		where.cond(Logical.AND, "Q.INSTRUMENT_ID = ?", instrumentId);
		where.cond(Logical.AND, "Q.TIME_FRAME_ID = ?", timeFrameId);
	}
}
