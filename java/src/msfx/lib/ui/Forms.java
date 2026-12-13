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
import javafx.event.EventHandler;
import javafx.scene.control.Control;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogEvent;
import javafx.scene.control.TextInputControl;

/**
 * The rules shared by the form dialogs. A form opens with the focus on its
 * first field and, if the field holds text, the text selected, so typing
 * replaces it. The focus is given once the dialog is shown, after JavaFX has
 * given it to its own choice, which would otherwise win.
 *
 * @author Miquel Sas
 */
public final class Forms {
	private Forms() { }

	/**
	 * Gives the focus to the first field of a form dialog when it is shown,
	 * with its text selected.
	 *
	 * @param dialog The dialog.
	 * @param first  The first field, a text field.
	 */
	public static void focusFirst(Dialog<?> dialog, TextInputControl first) {
		Runnable focus = () -> {
			first.requestFocus();
			first.selectAll();
		};
		onShown(dialog, focus);
	}

	/**
	 * Gives the focus to the first control of a form dialog when it is shown,
	 * a control without text to select, like a drop-down.
	 *
	 * @param dialog The dialog.
	 * @param first  The first control.
	 */
	public static void focusFirst(Dialog<?> dialog, Control first) {
		Runnable focus = () -> first.requestFocus();
		onShown(dialog, focus);
	}

	/**
	 * Runs an action once the dialog is shown, after the focus given by JavaFX.
	 *
	 * @param dialog The dialog.
	 * @param action The action.
	 */
	private static void onShown(Dialog<?> dialog, Runnable action) {
		EventHandler<DialogEvent> shown = event -> Platform.runLater(action);
		dialog.addEventHandler(DialogEvent.DIALOG_SHOWN, shown);
	}
}
