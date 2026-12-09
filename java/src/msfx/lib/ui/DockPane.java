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
import java.util.List;

import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.StackPane;

/**
 * The content of the frame: a tree of split panes whose leaves are docks. The root is a single dock or a split pane. The parent of a node in
 * the tree is searched from the root, since the scene graph parent of an item
 * of a split pane is an internal node of its skin. First stage, a sample.
 *
 * @author Miquel Sas
 */
public class DockPane extends StackPane {

	/**
	 * The root of the tree, a dock or a split pane.
	 */
	private Node root;

	/**
	 * @param dock The first dock, the root of the tree.
	 */
	DockPane(Dock dock) {
		setRoot(dock);
	}

	/**
	 * @param root The new root of the tree.
	 */
	private void setRoot(Node root) {
		this.root = root;
		getChildren().setAll(root);
	}

	/**
	 * @return The root of the tree, a dock or a split pane.
	 */
	Node getRoot() {
		return root;
	}

	/**
	 * @param node A node of the tree.
	 * @return Whether the node is in the tree.
	 */
	boolean contains(Node node) {
		return node == root || findParent(root, node) != null;
	}

	/**
	 * @return The first dock of the tree, searched depth first.
	 */
	Dock getFirstDock() {
		Node node = root;
		while (node instanceof SplitPane split) {
			node = split.getItems().get(0);
		}
		return (Dock) node;
	}

	/**
	 * @return The docks of the tree, depth first.
	 */
	List<Dock> getDocks() {
		List<Dock> docks = new ArrayList<>();
		collectDocks(root, docks);
		return docks;
	}

	/**
	 * Splits a dock and places a new dock at one side.
	 *
	 * @param target The dock split.
	 * @param added  The new dock.
	 * @param zone   The side of the new dock, not the centre.
	 */
	void split(Dock target, Dock added, Dock.Zone zone) {
		Orientation orientation = switch (zone) {
			case LEFT:
			case RIGHT:
				yield Orientation.HORIZONTAL;
			case TOP:
			case BOTTOM:
				yield Orientation.VERTICAL;
			case CENTER:
				throw new IllegalArgumentException("The centre does not split a dock");
		};
		boolean first = (zone == Dock.Zone.LEFT || zone == Dock.Zone.TOP);
		SplitPane split = new SplitPane();
		split.setOrientation(orientation);
		/* The target leaves its place first: a node has only one parent. */
		replace(target, split);
		if (first) {
			split.getItems().addAll(added, target);
		} else {
			split.getItems().addAll(target, added);
		}
		split.setDividerPositions(0.5);
	}

	/**
	 * Removes a dock that is not the root, and replaces a split pane left with
	 * a single item by that item.
	 *
	 * @param dock The dock.
	 */
	void remove(Dock dock) {
		SplitPane parent = findParent(root, dock);
		if (parent == null) {
			return;
		}
		parent.getItems().remove(dock);
		if (parent.getItems().size() == 1) {
			Node only = parent.getItems().get(0);
			parent.getItems().clear();
			replace(parent, only);
		}
	}

	/**
	 * Replaces a node of the tree by another, in the same place and keeping
	 * the dividers of its parent.
	 *
	 * @param old         The node replaced.
	 * @param replacement The new node.
	 */
	private void replace(Node old, Node replacement) {
		SplitPane parent = findParent(root, old);
		if (parent == null) {
			setRoot(replacement);
			return;
		}
		double[] dividers = parent.getDividerPositions();
		int index = parent.getItems().indexOf(old);
		parent.getItems().set(index, replacement);
		parent.setDividerPositions(dividers);
	}

	/**
	 * @param node   The node where the search starts.
	 * @param target The node searched.
	 * @return The split pane that holds the target as an item, or null if the
	 *         target is the root or is not in the tree.
	 */
	private static SplitPane findParent(Node node, Node target) {
		if (!(node instanceof SplitPane split)) {
			return null;
		}
		for (Node item : split.getItems()) {
			if (item == target) {
				return split;
			}
			SplitPane parent = findParent(item, target);
			if (parent != null) {
				return parent;
			}
		}
		return null;
	}

	/**
	 * @param node  The node where the search starts.
	 * @param docks The list where the docks are added, depth first.
	 */
	private static void collectDocks(Node node, List<Dock> docks) {
		if (node instanceof SplitPane split) {
			for (Node item : split.getItems()) {
				collectDocks(item, docks);
			}
		} else {
			docks.add((Dock) node);
		}
	}
}
