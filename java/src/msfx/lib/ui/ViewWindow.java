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
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * The window of a detached view: the system title bar, a strip with the title
 * and a button to return the view to the frame, and the content of the view.
 * The strip is dragged to a dock of the frame to place the view there, since
 * JavaFX gets no events while a window is moved by its system title bar.
 * First stage, a sample.
 *
 * @author Miquel Sas
 */
class ViewWindow {

	/**
	 * Style of the strip.
	 */
	private static final String STRIP_STYLE =
			"-fx-background-color: derive(-fx-base, -8%); -fx-border-color: derive(-fx-base, -25%); -fx-border-width: 0 0 1 0;";

	/**
	 * The view.
	 */
	private final View view;
	/**
	 * The window.
	 */
	private final Stage stage = new Stage();
	/**
	 * The root of the scene: the strip and the content of the view.
	 */
	private final VBox root = new VBox();
	/**
	 * The strip, where a drag of the view starts.
	 */
	private final HBox strip = new HBox();

	/**
	 * Creates the window and moves the content of the view into it.
	 *
	 * @param manager The manager of the docks.
	 * @param view    The view.
	 * @param width   The width of the scene.
	 * @param height  The height of the scene.
	 */
	ViewWindow(DockManager manager, View view, double width, double height) {
		this.view = view;
		Label grip = new Label("☰");
		Label title = new Label(view.getTitle());
		Region filler = new Region();
		HBox.setHgrow(filler, Priority.ALWAYS);
		Button back = new Button("Return to frame");
		back.setFocusTraversable(false);
		EventHandler<ActionEvent> backAction = event -> manager.returnToFrame(view);
		back.setOnAction(backAction);
		strip.getChildren().addAll(grip, title, filler, back);
		strip.setAlignment(Pos.CENTER_LEFT);
		strip.setSpacing(6);
		strip.setPadding(new Insets(2, 4, 2, 6));
		strip.setStyle(STRIP_STYLE);

		Node content = view.getContent();
		view.getTab().setContent(null);
		VBox.setVgrow(content, Priority.ALWAYS);
		root.getChildren().addAll(strip, content);
		Scene scene = new Scene(root, width, height);
		stage.setTitle(view.getTitle());
		stage.setScene(scene);
	}

	/**
	 * @return The window.
	 */
	Stage getStage() {
		return stage;
	}

	/**
	 * @return The strip, where a drag of the view starts.
	 */
	HBox getStrip() {
		return strip;
	}

	/**
	 * Returns the content to the tab of the view and closes the window, without
	 * the close request that closes the view. The window is closed once the
	 * current event has ended, since it may be the drop of a drag started in
	 * this window.
	 */
	void release() {
		Node content = view.getContent();
		root.getChildren().remove(content);
		view.getTab().setContent(content);
		Runnable close = () -> stage.close();
		Platform.runLater(close);
	}
}
