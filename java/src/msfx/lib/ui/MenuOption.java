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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * An option of the tree menu: a folder that holds other options, or an
 * option that launches an action. The key identifies the option and is the
 * key of its text in the localized strings; the text given is the English
 * default. First stage, a skeleton.
 *
 * @author Miquel Sas
 */
public class MenuOption {

	/**
	 * The key, also the key of the text in the localized strings.
	 */
	private final String key;
	/**
	 * The English text.
	 */
	private final String text;
	/**
	 * The action, or null for a folder.
	 */
	private final Action action;
	/**
	 * The options of a folder.
	 */
	private final List<MenuOption> options = new ArrayList<>();

	/**
	 * Creates a folder.
	 *
	 * @param key  The key.
	 * @param text The English text.
	 * @throws NullPointerException If the key or the text is null.
	 */
	public MenuOption(String key, String text) {
		this.key = Objects.requireNonNull(key, "Key can not be null");
		this.text = Objects.requireNonNull(text, "Text can not be null");
		this.action = null;
	}

	/**
	 * Creates an option that launches an action.
	 *
	 * @param key    The key.
	 * @param text   The English text.
	 * @param action The action.
	 * @throws NullPointerException If the key, the text or the action is null.
	 */
	public MenuOption(String key, String text, Action action) {
		this.key = Objects.requireNonNull(key, "Key can not be null");
		this.text = Objects.requireNonNull(text, "Text can not be null");
		this.action = Objects.requireNonNull(action, "Action can not be null");
	}

	/**
	 * Adds an option to this folder.
	 *
	 * @param option The option.
	 * @throws NullPointerException  If the option is null.
	 * @throws IllegalStateException If this option is not a folder.
	 */
	public void add(MenuOption option) {
		Objects.requireNonNull(option, "Option can not be null");
		if (!isFolder()) {
			throw new IllegalStateException("Options can only be added to a folder");
		}
		options.add(option);
	}

	/**
	 * @return The key.
	 */
	public String getKey() {
		return key;
	}

	/**
	 * @return The English text.
	 */
	public String getText() {
		return text;
	}

	/**
	 * @return The action, or null for a folder.
	 */
	public Action getAction() {
		return action;
	}

	/**
	 * @return The options of a folder, not modifiable.
	 */
	public List<MenuOption> getOptions() {
		return Collections.unmodifiableList(options);
	}

	/**
	 * @return Whether the option is a folder.
	 */
	public boolean isFolder() {
		return action == null;
	}

	/**
	 * @return The key, for debugging.
	 */
	@Override
	public String toString() {
		return key;
	}
}
