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
package msfx.app.trx.action.tmp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

import msfx.lib.db.DBEngine;
import msfx.lib.db.query.Logical;
import msfx.lib.db.query.QDelete;
import msfx.lib.db.query.QInsertBatch;
import msfx.lib.db.query.QWhere;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.task.Task;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;

/**
 * Uploads the quotes of an instrument of the test server from its Dukascopy
 * files, one per time frame, named
 * <code>&lt;INSTRUMENT&gt;_&lt;TF&gt;_BID_&lt;FROM&gt;_&lt;TO&gt;.csv</code>, with
 * the header <code>timestamp,open,high,low,close,volume</code> and the start
 * of the bar in UTC. The volume is not loaded.
 * <p>
 * The steps are:
 * <ol>
 * <li>Find the start: the day of the first bar after the last gap of any of
 * the files of the instrument, so that all its time frames start on the same
 * day with no gap after it. Without gaps, each file is loaded from its first
 * bar.</li>
 * <li>Delete the quotes of the instrument in the test server, so the upload
 * can run again.</li>
 * <li>Insert the bars of each file from the start. A daily bar without range,
 * the high equal to the low, fills a day without trading, like the Sunday bars
 * of the indexes, and is not loaded.</li>
 * </ol>
 * A gap is a pause between two bars longer than {@link #GAP_MINUTES}, except
 * the closures of the end of the year, those that include Christmas or New
 * Year's day. Shorter pauses are week-ends and holidays.
 * <p>
 * The progress is printed to the standard output.
 *
 * @author Miquel Sas
 */
class TaskUploadQuotes extends Task {

	/**
	 * The time frames of the files, the short ones first, so that the first
	 * results come soon.
	 */
	private static final String[] TIME_FRAMES = { "D01", "H01", "M30", "M05" };
	/**
	 * The time frame of the daily bars, whose bars without range are not
	 * loaded.
	 */
	private static final String DAILY = "D01";
	/**
	 * The header of the files.
	 */
	private static final String HEADER = "timestamp,open,high,low,close,volume";
	/**
	 * The format of the time of the bars in the files.
	 */
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	/**
	 * The longest pause between two bars that is not a gap, five days, in
	 * minutes.
	 */
	private static final long GAP_MINUTES = 5 * 24 * 60;
	/**
	 * The number of records of a submit of the insert batch.
	 */
	private static final int BATCH_SIZE = 5000;
	/**
	 * The number of bars between two progress messages.
	 */
	private static final long PROGRESS_STEP = 100000;

	/**
	 * A bar read from a file.
	 *
	 * @param time  The start time, in UTC.
	 * @param open  The open price.
	 * @param high  The high price.
	 * @param low   The low price.
	 * @param close The close price.
	 */
	private record Bar(LocalDateTime time, double open, double high, double low, double close) {
	}

	/**
	 * The engine of the application database.
	 */
	private final DBEngine db;
	/**
	 * The database of the trading.
	 */
	private final TradeDatabase database;
	/**
	 * The folder of the files.
	 */
	private final File folder;
	/**
	 * The instrument.
	 */
	private final TestInstrument instrument;

	/**
	 * @param database   The database of the trading.
	 * @param folder     The folder of the files.
	 * @param instrument The instrument.
	 */
	TaskUploadQuotes(TradeDatabase database, File folder, TestInstrument instrument) {
		super(true);
		this.database = database;
		this.db = database.getEngine();
		this.folder = folder;
		this.instrument = instrument;
	}

	/**
	 * Finds the start, deletes the quotes of the instrument and inserts the bars
	 * of its files. A cancel is checked between the files and at each progress
	 * message.
	 *
	 * @throws IOException  If a file can not be read or is not valid.
	 * @throws SQLException If the quotes can not be deleted or inserted.
	 */
	@Override
	public void execute() throws IOException, SQLException {
		long timeStart = System.nanoTime();
		File[] files = new File[TIME_FRAMES.length];
		for (int i = 0; i < TIME_FRAMES.length; i++) {
			files[i] = findFile(TIME_FRAMES[i]);
		}

		LocalDate start = null;
		for (int i = 0; i < TIME_FRAMES.length; i++) {
			if (files[i] == null) {
				continue;
			}
			boolean daily = TIME_FRAMES[i].equals(DAILY);
			LocalDate gapEnd = findLastGapEnd(files[i], daily);
			if (gapEnd != null && (start == null || gapEnd.isAfter(start))) {
				start = gapEnd;
			}
		}
		StringBuilder msg = new StringBuilder();
		msg.append(instrument.id());
		if (start == null) {
			msg.append(": no gaps, each file from its first bar");
		} else {
			msg.append(": from ");
			msg.append(start);
			msg.append(", after the last gap");
		}
		print(msg.toString());

		Table table = database.getTable(CatalogProviderTrade.QUOTES);
		int deleted = delete(table);
		msg = new StringBuilder();
		msg.append(instrument.id());
		msg.append(": ");
		msg.append(deleted);
		msg.append(" quotes deleted");
		print(msg.toString());

		long total = 0;
		for (int i = 0; i < TIME_FRAMES.length; i++) {
			boolean cancel = shouldCancel();
			if (cancel) {
				setCancelled();
				return;
			}
			if (files[i] == null) {
				continue;
			}
			long count = load(table, files[i], TIME_FRAMES[i], start);
			total += count;
		}
		boolean cancel = shouldCancel();
		if (cancel) {
			setCancelled();
			return;
		}

		long seconds = elapsedSeconds(timeStart);
		msg = new StringBuilder();
		msg.append(instrument.id());
		msg.append(": done, ");
		msg.append(total);
		msg.append(" bars in ");
		msg.append(seconds);
		msg.append(" s");
		print(msg.toString());
	}

	/**
	 * Finds the file of a time frame of the instrument in the folder.
	 *
	 * @param timeFrame The time frame.
	 * @return The file, or null if there is none, which is printed.
	 * @throws IOException If the folder can not be read, or there is more than
	 *                     one file.
	 */
	private File findFile(String timeFrame) throws IOException {
		StringBuilder prefix = new StringBuilder();
		prefix.append(instrument.id());
		prefix.append("_");
		prefix.append(timeFrame);
		prefix.append("_");
		String start = prefix.toString();
		File[] all = folder.listFiles();
		if (all == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("The folder ");
			msg.append(folder);
			msg.append(" can not be read");
			throw new IOException(msg.toString());
		}
		File found = null;
		for (File file : all) {
			String name = file.getName();
			boolean matches = name.startsWith(start) && name.endsWith(".csv");
			if (!matches) {
				continue;
			}
			if (found != null) {
				StringBuilder msg = new StringBuilder();
				msg.append("More than one file of ");
				msg.append(instrument.id());
				msg.append(" ");
				msg.append(timeFrame);
				msg.append(": ");
				msg.append(found.getName());
				msg.append(", ");
				msg.append(name);
				throw new IOException(msg.toString());
			}
			found = file;
		}
		if (found == null) {
			StringBuilder msg = new StringBuilder();
			msg.append(instrument.id());
			msg.append(" ");
			msg.append(timeFrame);
			msg.append(": no file, skipped");
			print(msg.toString());
		}
		return found;
	}

	/**
	 * Reads a file and returns the day of the first bar after its last gap. In
	 * the daily file, the bars without range are left out, as in the load.
	 *
	 * @param file  The file.
	 * @param daily True if it is the file of the daily bars.
	 * @return The day, or null if the file has no gaps.
	 * @throws IOException If the file can not be read or is not valid.
	 */
	private LocalDate findLastGapEnd(File file, boolean daily) throws IOException {
		LocalDate gapEnd = null;
		LocalDateTime previous = null;
		try (BufferedReader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8))) {
			String header = reader.readLine();
			checkHeader(header, file);
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty()) {
					continue;
				}
				Bar bar = parse(line, file);
				if (daily && bar.high() <= bar.low()) {
					continue;
				}
				LocalDateTime time = bar.time();
				if (previous != null) {
					boolean gap = isGap(previous, time);
					if (gap) {
						gapEnd = time.toLocalDate();
					}
				}
				previous = time;
			}
		}
		return gapEnd;
	}

	/**
	 * Tells whether the pause between two consecutive bars is a gap: longer than
	 * {@link #GAP_MINUTES} and not a closure of the end of the year, one that
	 * includes Christmas or New Year's day.
	 *
	 * @param previous The time of the previous bar.
	 * @param next     The time of the next bar.
	 * @return True if it is a gap.
	 */
	private static boolean isGap(LocalDateTime previous, LocalDateTime next) {
		Duration pause = Duration.between(previous, next);
		long minutes = pause.toMinutes();
		if (minutes <= GAP_MINUTES) {
			return false;
		}
		LocalDate from = previous.toLocalDate();
		LocalDate to = next.toLocalDate();
		LocalDate christmas = LocalDate.of(from.getYear(), 12, 25);
		LocalDate newYear = LocalDate.of(to.getYear(), 1, 1);
		boolean christmasClosure = !christmas.isBefore(from) && !christmas.isAfter(to);
		boolean newYearClosure = !newYear.isBefore(from) && !newYear.isAfter(to);
		boolean yearEnd = christmasClosure || newYearClosure;
		return !yearEnd;
	}

	/**
	 * Deletes the quotes of the instrument in the test server, of all the time
	 * frames.
	 *
	 * @param table The table of the quotes.
	 * @return The number of quotes deleted.
	 * @throws SQLException If the delete fails.
	 */
	private int delete(Table table) throws SQLException {
		Value server = new Value(ActionUploadTestServer.SERVER_ID);
		Value instrumentId = new Value(instrument.id());
		QDelete delete = new QDelete(db);
		delete.from(table, "Q");
		QWhere where = delete.getWhere();
		where.cond("Q.SERVER_ID = ?", server);
		where.cond(Logical.AND, "Q.INSTRUMENT_ID = ?", instrumentId);
		int rows = delete.execute();
		return rows;
	}

	/**
	 * Inserts the bars of a file from the start, printing the progress. Stops at
	 * a progress message if a cancel was requested.
	 *
	 * @param table     The table of the quotes.
	 * @param file      The file.
	 * @param timeFrame The time frame of the file.
	 * @param start     The day of the first bar to load, or null to load from the
	 *                  first bar of the file.
	 * @return The number of bars inserted.
	 * @throws IOException  If the file can not be read or is not valid.
	 * @throws SQLException If the bars can not be inserted.
	 */
	private long load(Table table, File file, String timeFrame, LocalDate start) throws IOException, SQLException {
		long timeStart = System.nanoTime();
		ColumnList columns = table.columns();
		int serverIndex = columns.indexOf(CatalogProviderTrade.SERVER_ID);
		int instrumentIndex = columns.indexOf(CatalogProviderTrade.INSTRUMENT_ID);
		int timeFrameIndex = columns.indexOf(CatalogProviderTrade.TIME_FRAME_ID);
		int timeIndex = columns.indexOf(CatalogProviderTrade.QUOTES_BAR_TIME);
		int openIndex = columns.indexOf(CatalogProviderTrade.QUOTES_OPEN);
		int highIndex = columns.indexOf(CatalogProviderTrade.QUOTES_HIGH);
		int lowIndex = columns.indexOf(CatalogProviderTrade.QUOTES_LOW);
		int closeIndex = columns.indexOf(CatalogProviderTrade.QUOTES_CLOSE);
		Value server = new Value(ActionUploadTestServer.SERVER_ID);
		Value instrumentId = new Value(instrument.id());
		Value timeFrameId = new Value(timeFrame);
		boolean daily = timeFrame.equals(DAILY);
		LocalDateTime from = null;
		if (start != null) {
			from = start.atStartOfDay();
		}

		long count = 0;
		long flat = 0;
		try (BufferedReader reader = new BufferedReader(new FileReader(file, StandardCharsets.UTF_8));
				QInsertBatch batch = new QInsertBatch(db, BATCH_SIZE)) {
			String header = reader.readLine();
			checkHeader(header, file);
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty()) {
					continue;
				}
				Bar bar = parse(line, file);
				LocalDateTime time = bar.time();
				if (from != null && time.isBefore(from)) {
					continue;
				}
				if (daily && bar.high() <= bar.low()) {
					flat++;
					continue;
				}
				Value[] values = new Value[columns.size()];
				values[serverIndex] = server;
				values[instrumentIndex] = instrumentId;
				values[timeFrameIndex] = timeFrameId;
				values[timeIndex] = new Value(time);
				values[openIndex] = new Value(bar.open());
				values[highIndex] = new Value(bar.high());
				values[lowIndex] = new Value(bar.low());
				values[closeIndex] = new Value(bar.close());
				Record record = new Record(columns, values);
				batch.add(record);
				count++;
				if (count % PROGRESS_STEP == 0) {
					long seconds = elapsedSeconds(timeStart);
					StringBuilder msg = new StringBuilder();
					msg.append(instrument.id());
					msg.append(" ");
					msg.append(timeFrame);
					msg.append(": ");
					msg.append(count);
					msg.append(" bars, ");
					msg.append(seconds);
					msg.append(" s");
					System.out.println(msg);
					boolean cancel = shouldCancel();
					if (cancel) {
						return count;
					}
				}
			}
		}

		long seconds = elapsedSeconds(timeStart);
		StringBuilder msg = new StringBuilder();
		msg.append(instrument.id());
		msg.append(" ");
		msg.append(timeFrame);
		msg.append(": ");
		msg.append(count);
		msg.append(" bars loaded from ");
		msg.append(file.getName());
		if (daily) {
			msg.append(", ");
			msg.append(flat);
			msg.append(" without range left out");
		}
		msg.append(", ");
		msg.append(seconds);
		msg.append(" s");
		print(msg.toString());
		return count;
	}

	/**
	 * Checks the header of a file.
	 *
	 * @param header The first line of the file, null if it is empty.
	 * @param file   The file.
	 * @throws IOException If the header is not the expected one.
	 */
	private static void checkHeader(String header, File file) throws IOException {
		if (HEADER.equals(header)) {
			return;
		}
		StringBuilder msg = new StringBuilder();
		msg.append("File ");
		msg.append(file.getName());
		msg.append(": the header must be ");
		msg.append(HEADER);
		throw new IOException(msg.toString());
	}

	/**
	 * Parses a line of a file: the time and the four prices; the volume is not
	 * read.
	 *
	 * @param line The line.
	 * @param file The file, for the message of an error.
	 * @return The bar.
	 * @throws IOException If the line is not valid.
	 */
	private static Bar parse(String line, File file) throws IOException {
		String[] fields = line.split(",");
		if (fields.length < 5) {
			throw invalidLine(line, file, null);
		}
		try {
			LocalDateTime time = LocalDateTime.parse(fields[0], TIME_FORMAT);
			double open = Double.parseDouble(fields[1]);
			double high = Double.parseDouble(fields[2]);
			double low = Double.parseDouble(fields[3]);
			double close = Double.parseDouble(fields[4]);
			Bar bar = new Bar(time, open, high, low, close);
			return bar;
		} catch (DateTimeParseException | NumberFormatException exc) {
			throw invalidLine(line, file, exc);
		}
	}

	/**
	 * Returns the exception of a line that is not valid.
	 *
	 * @param line  The line.
	 * @param file  The file.
	 * @param cause The exception of the parse, or null.
	 * @return The exception.
	 */
	private static IOException invalidLine(String line, File file, RuntimeException cause) {
		StringBuilder msg = new StringBuilder();
		msg.append("File ");
		msg.append(file.getName());
		msg.append(", invalid line: ");
		msg.append(line);
		IOException exc = new IOException(msg.toString(), cause);
		return exc;
	}

	/**
	 * @param timeStart The start, from {@link System#nanoTime()}.
	 * @return The seconds elapsed since the start.
	 */
	private static long elapsedSeconds(long timeStart) {
		long nanos = System.nanoTime() - timeStart;
		long seconds = nanos / 1000000000L;
		return seconds;
	}

	/**
	 * Prints a message to the standard output and writes it to the log.
	 *
	 * @param message The message.
	 */
	private void print(String message) {
		System.out.println(message);
		getLog().info(getClass().getName(), message);
	}
}
