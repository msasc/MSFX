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
package msfx.app.trx;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import msfx.app.trx.action.ActionSampleMessage;
import msfx.app.trx.action.ActionSampleTask;
import msfx.app.trx.action.tmp.ActionUploadTestServer;
import msfx.app.trx.md.CatalogProviderCMA;
import msfx.lib.app.Session;
import msfx.lib.app.md.CatalogProviderSYS;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineOracle;
import msfx.lib.db.adapters.DBEngineSQLServer;
import msfx.lib.log.Log;
import msfx.lib.md.CatalogProvider;
import msfx.lib.trade.md.CatalogProviderTrade;
import msfx.lib.trade.md.TradeDatabase;
import msfx.lib.trade.ui.action.ActionGenerateForecastData;
import msfx.lib.trade.ui.action.ActionMonkeyTrader;
import msfx.lib.trade.ui.action.ActionOpenChart;
import msfx.lib.trade.ui.action.ActionPlayImages;
import msfx.lib.trade.ui.action.ActionTradeImages;
import msfx.lib.trade.ui.action.ActionTrainModel;
import msfx.lib.ui.Action;
import msfx.lib.ui.ActionExit;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.View;
import msfx.lib.ui.menu.MenuOption;
import msfx.lib.ui.menu.MenuView;
import msfx.lib.util.Files;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONEntry;
import msfx.lib.util.json.JSONObject;

/**
 * The trading application. When it starts, it opens the session: it reads the
 * connection file, creates the database engines with their catalog providers,
 * and checks that their schemas exist. Then it opens the desktop, the main
 * window with the docks of the views, and the tree menu in them; Ctrl+N adds
 * sample views to try the docks. If the session can't be opened, it shows the
 * reason and ends.
 * <p>
 * JavaFX is launched from the module path: the launch configuration runs it
 * with <code>--module-path java/lib/javafx/lib --add-modules
 * javafx.controls</code>. Launched from the classpath, an application class
 * fails with "JavaFX runtime components are missing". The launch
 * configuration also adds to the class path the folder java/res, where the
 * connection file is found, and the folders of the training: the Python
 * module and the root of the training data (see
 * {@link msfx.lib.trade.training.TrainingFolders}).
 *
 * @author Miquel Sas
 */
public class TRXApp extends Application {

	/**
	 * The alias of the engine of the application database, msfx.
	 */
	public static final String DB_MSFX = "MSFX";
	/**
	 * The alias of the engine of the CMA database, for tests of processes on
	 * huge tables.
	 */
	public static final String DB_CMA = "CMA";
	/**
	 * The schema of the application database that holds the tables of the trading.
	 */
	public static final String SCHEMA_DAT = "TRX_DAT";
	/**
	 * The schema of the application database that holds the system tables of
	 * the library.
	 */
	public static final String SCHEMA_SYS = "TRX_SYS";

	/**
	 * The title of the main window.
	 */
	private static final String TITLE = "TRX";
	/**
	 * The initial width of the main window.
	 */
	private static final double WIDTH = 1200;
	/**
	 * The initial height of the main window.
	 */
	private static final double HEIGHT = 800;
	/**
	 * The connection file, found in the class path: the folder java/res is
	 * added to it at startup.
	 */
	private static final String CONNECTIONS = "trx/cn/connections.json";

	/**
	 * The desktop: the main window with the docks of the views.
	 */
	private Desktop desktop;
	/**
	 * The number of sample views added, to title them.
	 */
	private int viewCount;

	/**
	 * Launches the application.
	 *
	 * @param args The command line arguments, not used.
	 */
	public static void main(String[] args) {
		launch(args);
	}

	/**
	 * Creates the application, as JavaFX requires: a public constructor with
	 * no arguments.
	 */
	public TRXApp() {
	}

	/**
	 * Registers the single session of the application as the master session,
	 * opens it and opens the main window, on the JavaFX thread. Closing the
	 * window ends the application. If the session can't be opened, shows the
	 * reason and ends the application.
	 *
	 * @param stage The main window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		Session session = new Session(Session.MASTER);
		Session.register(session);
		String error;
		try {
			error = openSession();
		} catch (IOException | SQLException exc) {
			StringBuilder msg = new StringBuilder();
			msg.append(exc.getClass().getSimpleName());
			msg.append(": ");
			msg.append(exc.getMessage());
			error = msg.toString();
		}
		if (error != null) {
			Log log = session.getLog();
			log.error(TRXApp.class.getName(), error, null);
			Alert alert = new Alert(Alert.AlertType.ERROR);
			alert.setTitle(TITLE);
			String header = session.getString(TRXTexts.App.CANT_START);
			alert.setHeaderText(header);
			alert.setContentText(error);
			alert.showAndWait();
			Platform.exit();
			return;
		}

		stage.setTitle(TITLE);
		desktop = new Desktop(stage, WIDTH, HEIGHT);
		DockManager docks = desktop.getDocks();
		KeyCombination newViewKeys = new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
		Runnable newViewAction = () -> addSampleView();
		docks.addAccelerator(newViewKeys, newViewAction);
		DBEngine db = session.getDBEngine(DB_MSFX);
		TradeDatabase database = new TradeDatabase(db, SCHEMA_DAT);
		MenuView menu = createMenu(database);
		docks.addView(menu);
		stage.show();
	}

	/**
	 * Creates the tree menu of the application. First stage, a skeleton with a
	 * folder of samples, the training, the system utilities and the exit.
	 *
	 * @param database The database of the trading.
	 * @return The view of the menu.
	 */
	private MenuView createMenu(TradeDatabase database) {
		MenuOption root = new MenuOption(TRXTexts.Menu.ROOT);

		MenuOption samples = new MenuOption(TRXTexts.Menu.SAMPLES);
		Action messageAction = new ActionSampleMessage(desktop);
		MenuOption message = new MenuOption(TRXTexts.Menu.SAMPLE_MESSAGE, messageAction);
		samples.add(message);
		Action chartAction = new ActionOpenChart(desktop, database);
		MenuOption chart = new MenuOption(TRXTexts.Menu.SAMPLE_CHART, chartAction);
		samples.add(chart);
		Action taskAction = new ActionSampleTask(desktop);
		MenuOption task = new MenuOption(TRXTexts.Menu.SAMPLE_TASK, taskAction);
		samples.add(task);
		root.add(samples);

		MenuOption training = new MenuOption(TRXTexts.Menu.TRAINING);
		Action generateAction = new ActionGenerateForecastData(desktop, database);
		MenuOption generate = new MenuOption(TRXTexts.Menu.GENERATE_FORECAST, generateAction);
		training.add(generate);
		Action trainAction = new ActionTrainModel(desktop);
		MenuOption train = new MenuOption(TRXTexts.Menu.TRAIN_MODEL, trainAction);
		training.add(train);
		Action playAction = new ActionPlayImages(desktop, database);
		MenuOption play = new MenuOption(TRXTexts.Menu.PLAY_IMAGES, playAction);
		training.add(play);
		Action tradeAction = new ActionTradeImages(desktop, database);
		MenuOption trade = new MenuOption(TRXTexts.Menu.TRADE_IMAGES, tradeAction);
		training.add(trade);
		Action monkeyAction = new ActionMonkeyTrader(desktop, database);
		MenuOption monkey = new MenuOption(TRXTexts.Menu.MONKEY, monkeyAction);
		training.add(monkey);
		root.add(training);

		MenuOption system = new MenuOption(TRXTexts.Menu.SYSTEM);
		Action uploadTestAction = new ActionUploadTestServer(desktop, database);
		MenuOption uploadTest = new MenuOption(TRXTexts.Menu.UPLOAD_TEST, uploadTestAction);
		system.add(uploadTest);
		root.add(system);

		Action exitAction = new ActionExit(desktop);
		MenuOption exit = new MenuOption(TRXTexts.Menu.EXIT, exitAction);
		root.add(exit);

		MenuView menu = new MenuView(root);
		return menu;
	}

	/**
	 * Adds an empty view titled View-nn to the active dock, to try the docks.
	 * Sample of the first stage, bound to Ctrl+N.
	 */
	private void addSampleView() {
		viewCount++;
		StringBuilder title = new StringBuilder();
		title.append("View-");
		if (viewCount < 10) {
			title.append("0");
		}
		title.append(viewCount);
		Label label = new Label(title.toString());
		StackPane content = new StackPane(label);
		View view = new View(title.toString(), content);
		DockManager docks = desktop.getDocks();
		docks.addView(view);
	}

	/**
	 * Closes the master session when the application ends: the engines and
	 * their connection pools.
	 */
	@Override
	public void stop() {
		Session session = Session.getMaster();
		session.close();
	}

	/**
	 * Opens the session: reads the connection file, creates each engine with its
	 * schemas and catalog providers, checks that the schemas exist, and adds the
	 * engine to the session. In the application database, the tables of the
	 * catalogs that don't exist are created. Then the session gets the system
	 * tables, in the schema TRX_SYS of the application database.
	 *
	 * @return Null if the session is open, or the reason why it can't be.
	 * @throws IOException  If the connection file can't be read, or an entry is
	 *                      missing or of a wrong type.
	 * @throws SQLException If the schemas or the tables of an engine can't be
	 *                      read, or a missing table can't be created.
	 */
	private String openSession() throws IOException, SQLException {
		Session session = Session.getMaster();
		File connectionFile = Files.findFileFromClassPath(CONNECTIONS);
		JSONObject file;
		try (Reader reader = new BufferedReader(new FileReader(connectionFile, StandardCharsets.UTF_8))) {
			file = JSONObject.parse(reader);
		}
		JSONArray connections = getArray(file, "connections");
		for (JSONEntry entry : connections) {
			if (!entry.isObject()) {
				throw new IOException("Connection file: every connection must be an object");
			}
			JSONObject cn = entry.getObject();
			String alias = getString(cn, "alias");
			String adapter = getString(cn, "adapter");
			DBEngine db = createEngine(adapter);
			String cnString = getString(cn, "connection");
			String user = getString(cn, "user");
			String password = getString(cn, "password");
			db.connectTo(cnString, user, password);
			JSONArray schemas = getArray(cn, "schemas");
			for (JSONEntry schema : schemas) {
				db.addSchema(schema.getString());
			}
			List<CatalogProvider> providers = createProviders(alias);
			for (CatalogProvider provider : providers) {
				db.getCatalog().addProvider(provider);
			}
			session.addDBEngine(alias, db);

			List<String> missing = db.getMissingSchemas();
			if (!missing.isEmpty()) {
				StringBuilder msg = new StringBuilder();
				msg.append("Database ");
				msg.append(alias);
				msg.append(", missing schemas: ");
				msg.append(String.join(", ", missing));
				return msg.toString();
			}
			// Only the application database: the CMA catalog must never create
			// tables in the CMA database.
			if (alias.equalsIgnoreCase(DB_MSFX)) {
				db.createMissingTables();
			}
		}
		session.setSystemTables(DB_MSFX, SCHEMA_SYS);
		// Until there is a login, the application runs with the administrator.
		session.setUser(Session.ADMIN);
		Log log = session.getLog();
		log.info(TRXApp.class.getName(), "Session opened");
		return null;
	}

	/**
	 * Creates the engine of an adapter.
	 *
	 * @param name The name of the adapter, a constant of
	 *             {@link DBEngine.Adapter}.
	 * @return The engine, not connected yet.
	 * @throws IOException If the name is not an adapter.
	 */
	private DBEngine createEngine(String name) throws IOException {
		DBEngine.Adapter adapter = null;
		for (DBEngine.Adapter a : DBEngine.Adapter.values()) {
			if (a.name().equals(name)) {
				adapter = a;
			}
		}
		if (adapter == null) {
			StringBuilder msg = new StringBuilder();
			msg.append("Connection file: unknown adapter ");
			msg.append(name);
			throw new IOException(msg.toString());
		}
		DBEngine db = switch (adapter) {
			case ORACLE:
				yield new DBEngineOracle();
			case SQLSERVER:
				yield new DBEngineSQLServer();
		};
		return db;
	}

	/**
	 * Creates the catalog providers of the engine of an alias. The application
	 * database gets the two providers of the library, that of the tables of the
	 * trading, in the schema TRX_DAT, and that of the system tables, in the schema
	 * TRX_SYS; the CMA database gets only the provider of the CMA tables.
	 *
	 * @param alias The alias of the engine.
	 * @return The providers, in the order the catalog asks them.
	 * @throws IOException If the alias is not one of the application.
	 */
	private List<CatalogProvider> createProviders(String alias) throws IOException {
		if (alias.equalsIgnoreCase(DB_MSFX)) {
			CatalogProvider trade = new CatalogProviderTrade(SCHEMA_DAT);
			CatalogProvider sys = new CatalogProviderSYS(SCHEMA_SYS);
			return List.of(trade, sys);
		}
		if (alias.equalsIgnoreCase(DB_CMA)) {
			CatalogProvider cma = new CatalogProviderCMA();
			return List.of(cma);
		}
		StringBuilder msg = new StringBuilder();
		msg.append("Connection file: unknown alias ");
		msg.append(alias);
		throw new IOException(msg.toString());
	}

	/**
	 * Returns a string entry of the connection file.
	 *
	 * @param obj The object that holds the entry.
	 * @param key The key of the entry.
	 * @return The string.
	 * @throws IOException If the entry is missing or not a string.
	 */
	private String getString(JSONObject obj, String key) throws IOException {
		JSONEntry entry = obj.get(key);
		if (entry == null || !entry.isString()) {
			StringBuilder msg = new StringBuilder();
			msg.append("Connection file: ");
			msg.append(key);
			msg.append(" missing or not a string");
			throw new IOException(msg.toString());
		}
		return entry.getString();
	}

	/**
	 * Returns an array entry of the connection file.
	 *
	 * @param obj The object that holds the entry.
	 * @param key The key of the entry.
	 * @return The array.
	 * @throws IOException If the entry is missing or not an array.
	 */
	private JSONArray getArray(JSONObject obj, String key) throws IOException {
		JSONEntry entry = obj.get(key);
		if (entry == null || !entry.isArray()) {
			StringBuilder msg = new StringBuilder();
			msg.append("Connection file: ");
			msg.append(key);
			msg.append(" missing or not an array");
			throw new IOException(msg.toString());
		}
		return entry.getArray();
	}
}
