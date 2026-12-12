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
package msfx.lib.ui;

import java.util.Objects;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.log.Log;
import msfx.lib.util.Strings;

/**
 * The desktop of an application: the frame, with the docks of the views, and
 * the place where the exceptions of the JavaFX thread are reported. The
 * exceptions of the actions come through {@link #report(String, Exception)};
 * the rest, thrown by listeners, cell factories or handlers that are not
 * actions, come through the uncaught exception handler that the desktop sets
 * on the JavaFX thread. First stage, a skeleton.
 *
 * @author Miquel Sas
 */
public class Desktop {

	/**
	 * The key of the header of the dialog that reports an exception.
	 */
	private static final String ERROR_HEADER_KEY = "ui.desktop.error_header";
	/**
	 * The English header of the dialog that reports an exception.
	 */
	private static final String ERROR_HEADER = "The operation has failed";

	/**
	 * The frame, the main window.
	 */
	private final Stage frame;
	/**
	 * The manager of the docks of the frame and the detached windows.
	 */
	private final DockManager docks;

	/**
	 * Creates the desktop on the frame, with the docks of the views, and sets
	 * the uncaught exception handler of the JavaFX thread.
	 *
	 * @param stage  The frame, the main window.
	 * @param width  The width of the scene of the frame.
	 * @param height The height of the scene of the frame.
	 * @throws NullPointerException  If the stage is null.
	 * @throws IllegalStateException If it is not called on the JavaFX thread.
	 */
	public Desktop(Stage stage, double width, double height) {
		frame = Objects.requireNonNull(stage, "Stage can not be null");
		boolean fxThread = Platform.isFxApplicationThread();
		if (!fxThread) {
			throw new IllegalStateException("The desktop must be created on the JavaFX thread");
		}
		docks = new DockManager(stage, width, height);
		Thread.UncaughtExceptionHandler handler = (thread, exc) -> uncaught(exc);
		Thread.currentThread().setUncaughtExceptionHandler(handler);
	}

	/**
	 * @return The frame, the main window.
	 */
	public Stage getFrame() {
		return frame;
	}

	/**
	 * @return The manager of the docks.
	 */
	public DockManager getDocks() {
		return docks;
	}

	/**
	 * Reports an exception: writes it to the session log and shows it in a
	 * dialog, with the stack trace in an expandable area. The dialog is not
	 * waited for, so that it can be shown also during a layout. Called on the
	 * JavaFX thread.
	 *
	 * @param source Where the exception comes from, normally a class name.
	 * @param exc    The exception.
	 */
	public void report(String source, Exception exc) {
		String message = exc.getMessage();
		if (message == null) {
			message = exc.getClass().getSimpleName();
		}
		Session session = Session.getMaster();
		Log log = session.getLog();
		log.error(source, message, exc);

		String header = session.getString(ERROR_HEADER_KEY, ERROR_HEADER);
		String stackTrace = Strings.getStackTrace(exc);
		TextArea trace = new TextArea(stackTrace);
		trace.setEditable(false);
		Alert alert = new Alert(Alert.AlertType.ERROR);
		alert.initOwner(frame);
		alert.setTitle(frame.getTitle());
		alert.setHeaderText(header);
		alert.setContentText(message);
		alert.getDialogPane().setExpandableContent(trace);
		alert.show();
	}

	/**
	 * The uncaught exception handler of the JavaFX thread. An exception is
	 * reported as those of the actions; an error is only written to the log,
	 * since showing a dialog may fail with it.
	 *
	 * @param exc The exception or error.
	 */
	private void uncaught(Throwable exc) {
		if (exc instanceof Exception exception) {
			report(Desktop.class.getName(), exception);
			return;
		}
		Session session = Session.getMaster();
		Log log = session.getLog();
		log.error(Desktop.class.getName(), "Error on the JavaFX thread", exc);
	}
}
