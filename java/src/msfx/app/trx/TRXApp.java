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

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

/**
 * The trading application. It opens the main window, empty for now.
 * <p>
 * JavaFX is launched from the module path: the launch configuration runs it
 * with <code>--module-path java/lib/javafx/lib --add-modules
 * javafx.controls</code>. Launched from the classpath, an application class
 * fails with "JavaFX runtime components are missing".
 *
 * @author Miquel Sas
 */
public class TRXApp extends Application {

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
	 * Opens the main window, on the JavaFX thread. Closing it ends the
	 * application.
	 *
	 * @param stage The main window, given by JavaFX.
	 */
	@Override
	public void start(Stage stage) {
		BorderPane root = new BorderPane();
		Scene scene = new Scene(root, WIDTH, HEIGHT);
		stage.setTitle(TITLE);
		stage.setScene(scene);
		stage.show();
	}
}
