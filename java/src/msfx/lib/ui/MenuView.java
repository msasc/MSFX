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

import javafx.event.EventHandler;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.Callback;
import msfx.lib.app.Session;

/**
 * The view of the tree menu: the options of a root folder, the root not
 * shown, with their texts in the language of the session. Enter or a double
 * click on an option executes its action. The tab of the view can't be
 * closed. First stage, a skeleton: no search yet.
 *
 * @author Miquel Sas
 */
public class MenuView extends View {

	/**
	 * The key of the title.
	 */
	private static final String TITLE_KEY = "ui.menu.title";
	/**
	 * The English title.
	 */
	private static final String TITLE = "Menu";

	/**
	 * A cell of the tree, that shows the text of the option in the language of
	 * the session.
	 */
	private static class OptionCell extends TreeCell<MenuOption> {

		/**
		 * Creates the cell.
		 */
		OptionCell() {
		}

		/**
		 * Shows the text of the option, or nothing in an empty cell.
		 *
		 * @param option The option.
		 * @param empty  Whether the cell is empty.
		 */
		@Override
		protected void updateItem(MenuOption option, boolean empty) {
			super.updateItem(option, empty);
			if (empty || option == null) {
				setText(null);
				return;
			}
			Session session = Session.getMaster();
			String text = session.getString(option.getKey(), option.getText());
			setText(text);
		}
	}

	/**
	 * The tree.
	 */
	private final TreeView<MenuOption> tree;

	/**
	 * Creates the view of the options of a root folder.
	 *
	 * @param root The root folder, not shown.
	 */
	public MenuView(MenuOption root) {
		this(getTitleText(), new TreeView<>(), root);
	}

	/**
	 * Creates the view on its tree.
	 *
	 * @param title The title.
	 * @param tree  The tree, the content of the view.
	 * @param root  The root folder, not shown.
	 */
	private MenuView(String title, TreeView<MenuOption> tree, MenuOption root) {
		super(title, tree);
		this.tree = tree;
		getTab().setClosable(false);

		TreeItem<MenuOption> rootItem = createItem(root);
		tree.setRoot(rootItem);
		tree.setShowRoot(false);
		Callback<TreeView<MenuOption>, TreeCell<MenuOption>> cellFactory = view -> new OptionCell();
		tree.setCellFactory(cellFactory);

		EventHandler<KeyEvent> keyPressed = event -> keyPressed(event);
		tree.setOnKeyPressed(keyPressed);
		EventHandler<MouseEvent> mouseClicked = event -> mouseClicked(event);
		tree.setOnMouseClicked(mouseClicked);
	}

	/**
	 * @return The title in the language of the session.
	 */
	private static String getTitleText() {
		Session session = Session.getMaster();
		String title = session.getString(TITLE_KEY, TITLE);
		return title;
	}

	/**
	 * Creates the item of an option, and those of its options if it is a
	 * folder, expanded.
	 *
	 * @param option The option.
	 * @return The item.
	 */
	private TreeItem<MenuOption> createItem(MenuOption option) {
		TreeItem<MenuOption> item = new TreeItem<>(option);
		for (MenuOption child : option.getOptions()) {
			TreeItem<MenuOption> childItem = createItem(child);
			item.getChildren().add(childItem);
		}
		item.setExpanded(true);
		return item;
	}

	/**
	 * Executes the selected option on Enter.
	 *
	 * @param event The key event.
	 */
	private void keyPressed(KeyEvent event) {
		if (event.getCode() != KeyCode.ENTER) {
			return;
		}
		event.consume();
		executeSelected();
	}

	/**
	 * Executes the selected option on a double click with the primary button.
	 *
	 * @param event The mouse event.
	 */
	private void mouseClicked(MouseEvent event) {
		if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 2) {
			return;
		}
		executeSelected();
	}

	/**
	 * Executes the action of the selected option, if it is not a folder.
	 */
	private void executeSelected() {
		TreeItem<MenuOption> item = tree.getSelectionModel().getSelectedItem();
		if (item == null) {
			return;
		}
		MenuOption option = item.getValue();
		if (option.isFolder()) {
			return;
		}
		Action action = option.getAction();
		action.execute();
	}
}
