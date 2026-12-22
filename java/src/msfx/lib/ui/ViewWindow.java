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

import java.util.List;

import javafx.application.Platform;
import javafx.beans.binding.BooleanBinding;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * The free window of a detached view, out of any tab pane: an undecorated
 * window with a thin bar of its own, the title, a button to maximize or
 * restore and a button to close, disabled while the view is not closable, and
 * the content of the view below.
 * <p>
 * The window moves itself when its title is dragged, so the manager follows
 * the mouse and the release. Released over a dock of the frame, the view
 * returns there; anywhere else, the window stays where it was moved. A double
 * click on the title maximizes or restores it. Maximized, it covers the
 * visual bounds of its screen, without the task bar. First stage, a sample.
 *
 * @author Miquel Sas
 */
class ViewWindow {

	/**
	 * Style of the root, a thin border around the window.
	 */
	private static final String ROOT_STYLE = "-fx-border-color: derive(-fx-base, -35%); -fx-border-width: 1;";
	/**
	 * Style of the bar.
	 */
	private static final String BAR_STYLE = "-fx-background-color: derive(-fx-base, -8%);";
	/**
	 * Style of the buttons of the bar.
	 */
	private static final String BUTTON_STYLE = "-fx-background-color: transparent; -fx-padding: 2 8 2 8;";
	/**
	 * Text of the maximize button.
	 */
	private static final String MAXIMIZE = "□";
	/**
	 * Text of the restore button.
	 */
	private static final String RESTORE = "❐";

	/**
	 * The manager of the docks.
	 */
	private final DockManager manager;
	/**
	 * The view.
	 */
	private final View view;
	/**
	 * The window.
	 */
	private final Stage stage = new Stage(StageStyle.UNDECORATED);
	/**
	 * The root of the scene: the bar and the content of the view.
	 */
	private final VBox root = new VBox();
	/**
	 * The button to maximize or restore.
	 */
	private final Button maximize = new Button(MAXIMIZE);
	/**
	 * Whether the window is maximized.
	 */
	private boolean maximized;
	/**
	 * The bounds to restore, while maximized.
	 */
	private Rectangle2D restoreBounds;
	/**
	 * Horizontal distance from the left of the window to the mouse when the
	 * move started.
	 */
	private double offsetX;
	/**
	 * Vertical distance from the top of the window to the mouse when the move
	 * started.
	 */
	private double offsetY;

	/**
	 * Creates the window and moves the content of the view into it.
	 *
	 * @param manager The manager of the docks.
	 * @param view    The view.
	 * @param width   The width of the scene.
	 * @param height  The height of the scene.
	 */
	ViewWindow(DockManager manager, View view, double width, double height) {
		this.manager = manager;
		this.view = view;
		Label title = new Label(view.getTitle());
		StackPane titleArea = new StackPane(title);
		titleArea.setAlignment(Pos.CENTER_LEFT);
		titleArea.setPadding(new Insets(3, 8, 3, 8));
		HBox.setHgrow(titleArea, Priority.ALWAYS);
		EventHandler<MouseEvent> pressed = event -> mousePressed(event);
		titleArea.setOnMousePressed(pressed);
		EventHandler<MouseEvent> dragged = event -> mouseDragged(event);
		titleArea.setOnMouseDragged(dragged);
		EventHandler<MouseEvent> released = event -> mouseReleased(event);
		titleArea.setOnMouseReleased(released);
		EventHandler<MouseEvent> clicked = event -> mouseClicked(event);
		titleArea.setOnMouseClicked(clicked);

		maximize.setStyle(BUTTON_STYLE);
		maximize.setFocusTraversable(false);
		EventHandler<ActionEvent> maximizeAction = event -> toggleMaximized();
		maximize.setOnAction(maximizeAction);
		Button close = new Button("✕");
		close.setStyle(BUTTON_STYLE);
		close.setFocusTraversable(false);
		EventHandler<ActionEvent> closeAction = event -> manager.windowClosed(this);
		close.setOnAction(closeAction);
		BooleanBinding notClosable = view.getTab().closableProperty().not();
		close.disableProperty().bind(notClosable);

		HBox bar = new HBox(titleArea, maximize, close);
		bar.setAlignment(Pos.CENTER_LEFT);
		bar.setStyle(BAR_STYLE);

		Node content = view.getContent();
		view.getTab().setContent(null);
		VBox.setVgrow(content, Priority.ALWAYS);
		root.getChildren().addAll(bar, content);
		root.setStyle(ROOT_STYLE);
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
	 * @return The view.
	 */
	View getView() {
		return view;
	}

	/**
	 * Returns the content to the tab of the view and closes the window. The
	 * window is closed once the current event has ended, since it may be the
	 * release of its own move.
	 */
	void release() {
		Node content = view.getContent();
		root.getChildren().remove(content);
		view.getTab().setContent(content);
		Runnable close = () -> stage.close();
		Platform.runLater(close);
	}

	/**
	 * Maximizes the window to the visual bounds of its screen, or restores its
	 * bounds.
	 */
	private void toggleMaximized() {
		if (maximized) {
			stage.setX(restoreBounds.getMinX());
			stage.setY(restoreBounds.getMinY());
			stage.setWidth(restoreBounds.getWidth());
			stage.setHeight(restoreBounds.getHeight());
			maximized = false;
			maximize.setText(MAXIMIZE);
			return;
		}
		restoreBounds = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
		List<Screen> screens = Screen.getScreensForRectangle(restoreBounds);
		Screen screen = screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
		Rectangle2D bounds = screen.getVisualBounds();
		stage.setX(bounds.getMinX());
		stage.setY(bounds.getMinY());
		stage.setWidth(bounds.getWidth());
		stage.setHeight(bounds.getHeight());
		maximized = true;
		maximize.setText(RESTORE);
	}

	/**
	 * Starts a move of the window.
	 *
	 * @param event The mouse event.
	 */
	private void mousePressed(MouseEvent event) {
		if (event.getButton() != MouseButton.PRIMARY) {
			return;
		}
		offsetX = event.getScreenX() - stage.getX();
		offsetY = event.getScreenY() - stage.getY();
		event.consume();
	}

	/**
	 * Moves the window with the mouse, restoring it first if it is maximized,
	 * and tells the manager where the mouse is.
	 *
	 * @param event The mouse event.
	 */
	private void mouseDragged(MouseEvent event) {
		if (event.getButton() != MouseButton.PRIMARY) {
			return;
		}
		if (maximized) {
			double ratio = offsetX / stage.getWidth();
			toggleMaximized();
			offsetX = stage.getWidth() * ratio;
		}
		double screenX = event.getScreenX();
		double screenY = event.getScreenY();
		stage.setX(screenX - offsetX);
		stage.setY(screenY - offsetY);
		manager.windowMoved(this, screenX, screenY);
		event.consume();
	}

	/**
	 * Ends a move of the window: the manager places the view in the dock under
	 * the mouse, if any.
	 *
	 * @param event The mouse event.
	 */
	private void mouseReleased(MouseEvent event) {
		if (event.getButton() != MouseButton.PRIMARY || event.isStillSincePress()) {
			return;
		}
		double screenX = event.getScreenX();
		double screenY = event.getScreenY();
		manager.windowReleased(this, screenX, screenY);
		event.consume();
	}

	/**
	 * Maximizes or restores the window on a double click.
	 *
	 * @param event The mouse event.
	 */
	private void mouseClicked(MouseEvent event) {
		if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 2 || !event.isStillSincePress()) {
			return;
		}
		toggleMaximized();
		event.consume();
	}
}
