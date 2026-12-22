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

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;

/**
 * A view placed in the docks of a {@link DockManager}: a title and a content.
 * The view is shown as a tab of a dock, or alone in its own window when it is
 * detached, and keeps its content, with its state, when it moves. First
 * stage, a sample.
 *
 * @author Miquel Sas
 */
public class View {

	/**
	 * The title, shown in the tab.
	 */
	private final String title;
	/**
	 * The content, in the tab while the view is in a dock, or in its own
	 * window while it is detached.
	 */
	private final Node content;
	/**
	 * The tab that shows the view in a dock.
	 */
	private final Tab tab = new Tab();
	/**
	 * The label of the tab, where a drag of the view starts.
	 */
	private final Label label;
	/**
	 * Whether the drag handlers have been installed by the manager.
	 */
	private boolean installed;

	/**
	 * @param title   The title.
	 * @param content The content.
	 * @throws NullPointerException If the title or the content is null.
	 */
	public View(String title, Node content) {
		this.title = Objects.requireNonNull(title, "Title can not be null");
		this.content = Objects.requireNonNull(content, "Content can not be null");
		label = new Label(title);
		tab.setGraphic(label);
		tab.setContent(content);
		tab.setUserData(this);
	}

	/**
	 * @return The title.
	 */
	public String getTitle() {
		return title;
	}

	/**
	 * @return The content.
	 */
	public Node getContent() {
		return content;
	}

	/**
	 * Sets whether the user can close the view, from the button of its tab or
	 * of its free window. Closable by default.
	 *
	 * @param closable True if the view can be closed.
	 */
	public void setClosable(boolean closable) {
		tab.setClosable(closable);
	}

	/**
	 * @return The tab that shows the view.
	 */
	Tab getTab() {
		return tab;
	}

	/**
	 * @return The label of the tab.
	 */
	Label getLabel() {
		return label;
	}

	/**
	 * @return Whether the drag handlers have been installed.
	 */
	boolean isInstalled() {
		return installed;
	}

	/**
	 * Marks the drag handlers as installed.
	 */
	void setInstalled() {
		installed = true;
	}

	/**
	 * @return The title, for debugging.
	 */
	@Override
	public String toString() {
		return title;
	}
}
