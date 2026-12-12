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

import javafx.event.ActionEvent;
import javafx.event.EventHandler;

/**
 * An action of the desktop, launched from the menu, a button or a menu item.
 * The subclass writes the work in {@link #perform()} and lets its exceptions
 * pass: {@link #execute()} catches them and the desktop reports them, in the
 * session log and in a dialog. The work catches an exception only where
 * continuing makes sense. Long work is submitted to a task pool and the action
 * returns.
 * <p>
 * The action is also the handler of the controls that launch it, so the same
 * object is set on a button or a menu item with <code>setOnAction</code>.
 * First stage, a skeleton.
 *
 * @author Miquel Sas
 */
public abstract class Action implements EventHandler<ActionEvent> {

	/**
	 * The desktop.
	 */
	private final Desktop desktop;

	/**
	 * @param desktop The desktop.
	 * @throws NullPointerException If the desktop is null.
	 */
	protected Action(Desktop desktop) {
		this.desktop = Objects.requireNonNull(desktop, "Desktop can not be null");
	}

	/**
	 * @return The desktop.
	 */
	protected Desktop getDesktop() {
		return desktop;
	}

	/**
	 * The work of the action, on the JavaFX thread.
	 *
	 * @throws Exception If the work fails; it is reported by
	 *                   {@link #execute()}.
	 */
	protected abstract void perform() throws Exception;

	/**
	 * Performs the action and reports any exception it throws, checked or not,
	 * in the session log and in a dialog. An interrupted action sets the
	 * interrupted flag again before it is reported.
	 */
	public final void execute() {
		try {
			perform();
		} catch (InterruptedException exc) {
			Thread.currentThread().interrupt();
			desktop.report(getClass().getName(), exc);
		} catch (Exception exc) {
			desktop.report(getClass().getName(), exc);
		}
	}

	/**
	 * Executes the action, when a button or a menu item fires it.
	 *
	 * @param event The action event, not used.
	 */
	@Override
	public final void handle(ActionEvent event) {
		execute();
	}
}
