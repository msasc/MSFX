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
package msfx.app.trx.action;

import javafx.scene.control.Alert;
import javafx.stage.Stage;
import msfx.lib.app.Session;
import msfx.lib.ui.Action;
import msfx.lib.ui.Desktop;

/**
 * Shows a sample message, to try the menu and the actions. First stage, a
 * sample.
 *
 * @author Miquel Sas
 */
public class ActionSampleMessage extends Action {

	/**
	 * The key of the message.
	 */
	private static final String MESSAGE_KEY = "trx.sample.message";
	/**
	 * The English message.
	 */
	private static final String MESSAGE = "This is a sample message, shown by an action of the menu.";

	/**
	 * @param desktop The desktop.
	 */
	public ActionSampleMessage(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Shows the message in a dialog and waits until it is closed.
	 */
	@Override
	protected void perform() {
		Session session = Session.getMaster();
		String message = session.getString(MESSAGE_KEY, MESSAGE);
		Stage frame = getDesktop().getFrame();
		Alert alert = new Alert(Alert.AlertType.INFORMATION);
		alert.initOwner(frame);
		alert.setTitle(frame.getTitle());
		alert.setHeaderText(null);
		alert.setContentText(message);
		alert.showAndWait();
	}
}
