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
package msfx.lib.app;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.query.QInsertBatch;
import msfx.lib.log.ConsoleLog;
import msfx.lib.log.Level;
import msfx.lib.log.Log;
import msfx.lib.md.ColumnList;
import msfx.lib.md.Record;
import msfx.lib.md.Table;
import msfx.lib.md.Value;
import msfx.lib.util.Strings;
import msfx.lib.util.UUIDs;

/**
 * The log of a session, written to its system table of logs.
 * <p>
 * An entry is built when it is written, with the thread that writes it, and
 * queued; a background thread of the session takes the entries from the
 * queue and inserts them in batches, so writing to the log never waits for
 * the database. The thread starts with the first entry queued, and closing
 * the log writes the entries left and stops it.
 * <p>
 * Before the system tables of the session are set, after the log is closed,
 * and when a batch can not be inserted, the entries go to the standard error:
 * the log never writes its own failures to the table.
 *
 * @author Miquel Sas
 */
final class SessionLog implements Log {

	/**
	 * The maximum number of entries inserted in a batch.
	 */
	private static final int BATCH_SIZE = 500;

	/**
	 * The session.
	 */
	private final Session session;
	/**
	 * The log of the standard error, the fallback.
	 */
	private final ConsoleLog console = new ConsoleLog();
	/**
	 * The entries waiting to be inserted, and the stop mark at the end.
	 */
	private final BlockingQueue<Record> queue = new LinkedBlockingQueue<>();
	/**
	 * The mark queued when the log is closed, after the last entry.
	 */
	private final Record stop = new Record(new ColumnList(), new Value[0]);
	/**
	 * The name of the machine.
	 */
	private final String hostName;
	/**
	 * The minimum level written.
	 */
	private volatile Level level = Level.INFO;
	/**
	 * The thread that inserts the entries, or null until the first entry.
	 */
	private Thread writer;
	/**
	 * Whether the log is closed.
	 */
	private boolean closed;

	/**
	 * @param session The session.
	 */
	SessionLog(Session session) {
		this.session = session;
		hostName = readHostName();
	}

	/**
	 * @param level The minimum level written.
	 * @throws NullPointerException If the level is null.
	 */
	void setLevel(Level level) {
		this.level = Objects.requireNonNull(level, "Level can not be null");
	}

	/**
	 * @return The minimum level written.
	 */
	Level getLevel() {
		return level;
	}

	/**
	 * Queues the entry to be inserted, or prints it to the standard error if
	 * the system tables are not set or the log is closed.
	 */
	@Override
	public void log(Level level, String source, String message, Throwable exception) {
		Objects.requireNonNull(level, "Level can not be null");
		if (!level.isWritten(this.level)) {
			return;
		}
		Table table = session.getLogsTable();
		if (table == null) {
			console.log(level, source, message, exception);
			return;
		}
		Record entry = createEntry(table, level, source, message, exception);
		synchronized (this) {
			if (closed) {
				console.log(level, source, message, exception);
				return;
			}
			if (writer == null) {
				Runnable loop = () -> writeLoop();
				writer = new Thread(loop);
				writer.setName(writerName());
				writer.setDaemon(true);
				writer.start();
			}
			queue.add(entry);
		}
	}

	/**
	 * Closes the log: the entries queued are inserted, the thread stops, and
	 * the next entries go to the standard error. Closing a closed log has no
	 * effect.
	 */
	void close() {
		Thread running;
		synchronized (this) {
			if (closed) {
				return;
			}
			closed = true;
			running = writer;
			if (running != null) {
				queue.add(stop);
			}
		}
		if (running == null) {
			return;
		}
		try {
			running.join();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * Builds the record of an entry.
	 *
	 * @param table     The table of logs.
	 * @param level     The level.
	 * @param source    The source, or null.
	 * @param message   The message, or null, cut to the length of the column.
	 * @param exception The exception, or null.
	 * @return The record.
	 */
	private Record createEntry(Table table, Level level, String source, String message, Throwable exception) {
		ColumnList columns = table.columns();
		Value[] values = new Value[columns.size()];
		String id = UUIDs.timeOrdered();
		set(columns, values, CatalogProviderSYS.LOGS_LOG_ID, new Value(id));
		set(columns, values, CatalogProviderSYS.LOGS_LOG_TIME, new Value(LocalDateTime.now()));
		set(columns, values, CatalogProviderSYS.LOGS_LOG_LEVEL, new Value(level.name()));
		set(columns, values, CatalogProviderSYS.LOGS_SESSION_ID, new Value(session.getId()));
		String userId = session.getUserId();
		set(columns, values, CatalogProviderSYS.LOGS_USER_ID, new Value(userId != null ? userId : ""));
		set(columns, values, CatalogProviderSYS.LOGS_HOST_NAME, new Value(hostName));
		String threadName = Thread.currentThread().getName();
		set(columns, values, CatalogProviderSYS.LOGS_THREAD_NAME, new Value(threadName));
		set(columns, values, CatalogProviderSYS.LOGS_SOURCE, new Value(source != null ? source : ""));
		String text = (message != null ? message : "");
		if (text.length() > CatalogProviderSYS.LOGS_MESSAGE_LENGTH) {
			text = text.substring(0, CatalogProviderSYS.LOGS_MESSAGE_LENGTH);
		}
		set(columns, values, CatalogProviderSYS.LOGS_MESSAGE, new Value(text));
		String trace = (exception != null ? Strings.getStackTrace(exception) : "");
		set(columns, values, CatalogProviderSYS.LOGS_EXCEPTION, new Value(trace));
		Record record = new Record(columns, values);
		return record;
	}

	/**
	 * @param columns The columns of the table.
	 * @param values  The values of the record.
	 * @param name    The name of a column.
	 * @param value   Its value.
	 */
	private static void set(ColumnList columns, Value[] values, String name, Value value) {
		int index = columns.indexOf(name);
		values[index] = value;
	}

	/**
	 * The loop of the writer thread: takes the entries queued, up to a batch,
	 * and inserts them, until the stop mark.
	 */
	private void writeLoop() {
		List<Record> batch = new ArrayList<>();
		boolean stopping = false;
		while (!stopping) {
			batch.clear();
			try {
				Record first = queue.take();
				batch.add(first);
			} catch (InterruptedException exc) {
				Thread.currentThread().interrupt();
				return;
			}
			queue.drainTo(batch, BATCH_SIZE - 1);
			int stopIndex = batch.indexOf(stop);
			if (stopIndex >= 0) {
				stopping = true;
				batch.subList(stopIndex, batch.size()).clear();
			}
			if (!batch.isEmpty()) {
				insert(batch);
			}
		}
	}

	/**
	 * Inserts a batch of entries. If it fails, the failure and the entries are
	 * printed to the standard error, and the writer goes on.
	 *
	 * @param batch The entries.
	 */
	private void insert(List<Record> batch) {
		DBEngine db = session.getSystemDB();
		try (QInsertBatch insert = new QInsertBatch(db, BATCH_SIZE)) {
			for (Record entry : batch) {
				insert.add(entry);
			}
		} catch (Exception exc) {
			// The writer must keep running: any failure is printed, never written
			// to the table it could not write to. This is the end of the logging
			// chain, so the standard error is final here, not a stand-in.
			exc.printStackTrace();
			for (Record entry : batch) {
				printEntry(entry);
			}
		}
	}

	/**
	 * Prints an entry that could not be inserted to the standard error.
	 *
	 * @param entry The entry.
	 */
	private static void printEntry(Record entry) {
		StringBuilder line = new StringBuilder();
		line.append(entry.getValue(CatalogProviderSYS.LOGS_LOG_TIME));
		line.append(" ");
		line.append(entry.getValue(CatalogProviderSYS.LOGS_LOG_LEVEL));
		line.append(" ");
		line.append(entry.getValue(CatalogProviderSYS.LOGS_SOURCE));
		line.append(": ");
		line.append(entry.getValue(CatalogProviderSYS.LOGS_MESSAGE));
		System.err.println(line);
		String trace = entry.getValue(CatalogProviderSYS.LOGS_EXCEPTION).getString();
		if (!trace.isEmpty()) {
			System.err.println(trace);
		}
	}

	/**
	 * @return The name of the writer thread, after the session.
	 */
	private String writerName() {
		StringBuilder name = new StringBuilder();
		name.append("Log writer ");
		name.append(session.getId());
		return name.toString();
	}

	/**
	 * @return The name of the machine, or unknown if it can not be read.
	 */
	private static String readHostName() {
		try {
			InetAddress address = InetAddress.getLocalHost();
			return address.getHostName();
		} catch (UnknownHostException exc) {
			return "unknown";
		}
	}
}
