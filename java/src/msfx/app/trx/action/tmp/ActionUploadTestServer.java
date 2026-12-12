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

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import msfx.app.trx.TRXApp;
import msfx.app.trx.md.CatalogProviderTRX;
import msfx.lib.app.Session;
import msfx.lib.db.DBEngine;
import msfx.lib.log.Log;
import msfx.lib.task.Execution;
import msfx.lib.task.ExecutionState;
import msfx.lib.task.Snapshot;
import msfx.lib.task.Task;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;

/**
 * Uploads the test server, TD, from the Dukascopy files of a folder chosen by
 * the user: the server, the time frames and the instruments in the reference
 * tables, and the quotes of each instrument. Temporary, it may be removed or
 * refactored when the servers are reached through their interfaces.
 * <p>
 * The work runs in a pool, one task for the reference tables and one per
 * instrument, all in one group, so a failure cancels the rest. There is no
 * progress window: the tasks print their progress to the standard output. A
 * thread waits for the end, prints the outcome and, if a task failed, reports
 * its exception on the desktop.
 *
 * @author Miquel Sas
 */
public class ActionUploadTestServer extends Action {

	/**
	 * The code of the test server.
	 */
	static final String SERVER_ID = "TD";
	/**
	 * The description of the test server.
	 */
	static final String SERVER_NAME = "Test Dukascopy";

	/**
	 * The instruments of the test server.
	 */
	private static final List<TestInstrument> INSTRUMENTS = List.of(
			new TestInstrument("EURUSD", "EUR/USD", "Euro against US dollar", CatalogProviderTRX.TYPE_FOREX, 5, 4),
			new TestInstrument("EURJPY", "EUR/JPY", "Euro against Japanese yen", CatalogProviderTRX.TYPE_FOREX, 3, 2),
			new TestInstrument("SP500", "USA500.IDX/USD", "US 500 index", CatalogProviderTRX.TYPE_INDEX, 3, 1),
			new TestInstrument("NASDAQ100", "USATECH.IDX/USD", "US Tech 100 index", CatalogProviderTRX.TYPE_INDEX, 3,
					1),
			new TestInstrument("DAX", "DEU.IDX/EUR", "Germany 40 index", CatalogProviderTRX.TYPE_INDEX, 3, 1));

	/**
	 * The key of the title of the folder chooser.
	 */
	private static final String CHOOSER_KEY = "trx.upload_test.chooser";
	/**
	 * The English title of the folder chooser.
	 */
	private static final String CHOOSER = "Folder of the Dukascopy files";
	/**
	 * The key of the execution.
	 */
	private static final String EXECUTION_KEY = "trx.upload_test";
	/**
	 * The title of the execution.
	 */
	private static final String EXECUTION_TITLE = "Upload of the test server";
	/**
	 * The name of the pool, the root of the names of its threads.
	 */
	private static final String POOL_NAME = "UPLOAD-TEST";
	/**
	 * The name of the thread that waits for the end.
	 */
	private static final String WAITER_NAME = "UPLOAD-TEST-WAITER";

	/**
	 * The execution of the last upload, null if none was launched, to refuse a
	 * second one while it runs.
	 */
	private Execution execution;

	/**
	 * @param desktop The desktop.
	 */
	public ActionUploadTestServer(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Asks for the folder of the files and launches the upload, without waiting
	 * for it.
	 *
	 * @throws IllegalStateException If an upload is already running.
	 */
	@Override
	protected void perform() {
		if (execution != null && !execution.hasTerminated()) {
			throw new IllegalStateException("The upload of the test server is already running");
		}
		Session session = Session.getMaster();
		String chooserTitle = session.getString(CHOOSER_KEY, CHOOSER);
		DirectoryChooser chooser = new DirectoryChooser();
		chooser.setTitle(chooserTitle);
		Stage frame = getDesktop().getFrame();
		File folder = chooser.showDialog(frame);
		if (folder == null) {
			return;
		}

		DBEngine db = session.getDBEngine(TRXApp.DB_MSFX);
		List<Task> tasks = new ArrayList<>();
		Task references = new TaskUploadReferences(db, INSTRUMENTS);
		tasks.add(references);
		for (TestInstrument instrument : INSTRUMENTS) {
			Task quotes = new TaskUploadQuotes(db, folder, instrument);
			tasks.add(quotes);
		}
		Log log = session.getLog();
		TaskPool pool = new TaskPool(POOL_NAME, tasks.size(), log);
		TaskGroup group = new TaskGroup(EXECUTION_KEY, EXECUTION_TITLE, tasks);
		long timeStart = System.nanoTime();
		Execution started = pool.submit(group);
		pool.shutdown();
		execution = started;

		StringBuilder msg = new StringBuilder();
		msg.append(EXECUTION_TITLE);
		msg.append(" started, from ");
		msg.append(folder);
		System.out.println(msg);
		log.info(getClass().getName(), msg.toString());

		Runnable waiter = () -> awaitEnd(started, tasks, timeStart);
		Thread thread = new Thread(waiter, WAITER_NAME);
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * Waits for the end of the upload, in the thread of the waiter, prints the
	 * outcome and, if a task failed, reports the exception of the first one on
	 * the desktop, from the JavaFX thread.
	 *
	 * @param started   The execution.
	 * @param tasks     The tasks of the execution.
	 * @param timeStart The start, from {@link System#nanoTime()}.
	 */
	private void awaitEnd(Execution started, List<Task> tasks, long timeStart) {
		try {
			started.await();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			return;
		}
		long seconds = (System.nanoTime() - timeStart) / 1000000000L;
		Snapshot snapshot = started.getSnapshot();
		ExecutionState state = snapshot.getState();
		StringBuilder msg = new StringBuilder();
		msg.append(EXECUTION_TITLE);
		msg.append(" ended ");
		msg.append(state);
		msg.append(" in ");
		msg.append(seconds);
		msg.append(" s");
		System.out.println(msg);
		Session session = Session.getMaster();
		Log log = session.getLog();
		log.info(getClass().getName(), msg.toString());

		Exception failure = null;
		for (Task task : tasks) {
			Exception exc = task.getException();
			if (failure == null && exc != null) {
				failure = exc;
			}
		}
		if (failure != null) {
			Exception reported = failure;
			String source = getClass().getName();
			Runnable report = () -> getDesktop().report(source, reported);
			Platform.runLater(report);
		}
	}
}
