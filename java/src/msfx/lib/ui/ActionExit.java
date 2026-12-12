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

import javafx.application.Platform;

/**
 * Exits the application: JavaFX closes the windows and calls the stop method
 * of the application, which closes the session. First stage, without asking
 * for confirmation.
 *
 * @author Miquel Sas
 */
public class ActionExit extends Action {

	/**
	 * @param desktop The desktop.
	 */
	public ActionExit(Desktop desktop) {
		super(desktop);
	}

	/**
	 * Exits the application.
	 */
	@Override
	protected void perform() {
		Platform.exit();
	}
}
