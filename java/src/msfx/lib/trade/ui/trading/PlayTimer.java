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
package msfx.lib.trade.ui.trading;

import java.util.List;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.util.Duration;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.trade.TradeTexts;

/**
 * What plays the images one after another, with its two controls: the button that
 * plays or pauses, and the delay between two images, that can be changed while it
 * plays. Shared by the player and by the view where a person trades.
 *
 * @author Miquel Sas
 */
final class PlayTimer {

	/**
	 * The delays offered, in milliseconds.
	 */
	private static final List<Integer> DELAYS = List.of(1, 2, 5, 10, 20, 50, 100, 200, 500);
	/**
	 * The delay at the start, in milliseconds.
	 */
	private static final Integer DELAY = 200;
	/**
	 * The space between the label and the delay.
	 */
	private static final double GAP = 8;

	/**
	 * The timer.
	 */
	private final Timeline timeline = new Timeline();
	/**
	 * What shows the next image.
	 */
	private final Runnable next;
	/**
	 * The button that plays or pauses.
	 */
	private final Button button = new Button();
	/**
	 * The delay between two images.
	 */
	private final ComboBox<Integer> delay = new ComboBox<>();
	/**
	 * The delay with its label.
	 */
	private final HBox delayBox;
	/**
	 * Whether it is playing.
	 */
	private boolean playing;

	/**
	 * @param next What shows the next image, called at each delay. It pauses when
	 *             there are no more.
	 */
	PlayTimer(Runnable next) {
		this.next = next;
		EventHandler<ActionEvent> toggled = event -> setPlaying(!playing);
		prepare(button, PlayerIcons.play(), TradeTexts.Player.PLAY, toggled);
		delay.getItems().setAll(DELAYS);
		delay.setValue(DELAY);
		EventHandler<ActionEvent> delayChanged = event -> setDelay();
		delay.setOnAction(delayChanged);
		Session session = Session.getMaster();
		String delayText = session.getString(TradeTexts.Player.DELAY);
		delayBox = new HBox(GAP, new Label(delayText), delay);
		delayBox.setAlignment(Pos.CENTER_LEFT);
		timeline.setCycleCount(Timeline.INDEFINITE);
		setDelay();
	}

	/**
	 * Prepares a button with an icon.
	 *
	 * @param button The button.
	 * @param icon   The icon.
	 * @param hint   The text of its tooltip.
	 * @param action What it does.
	 */
	static void prepare(Button button, Node icon, Text hint, EventHandler<ActionEvent> action) {
		Session session = Session.getMaster();
		String text = session.getString(hint);
		button.setGraphic(icon);
		button.setTooltip(new Tooltip(text));
		button.setOnAction(action);
	}

	/**
	 * @return The button that plays or pauses.
	 */
	Button getButton() {
		return button;
	}

	/**
	 * @return The delay with its label.
	 */
	HBox getDelayBox() {
		return delayBox;
	}

	/**
	 * @return Whether it is playing.
	 */
	boolean isPlaying() {
		return playing;
	}

	/**
	 * Plays or pauses.
	 *
	 * @param playing True to play.
	 */
	void setPlaying(boolean playing) {
		if (this.playing == playing) {
			return;
		}
		this.playing = playing;
		Session session = Session.getMaster();
		Node icon = playing ? PlayerIcons.pause() : PlayerIcons.play();
		Text hint = playing ? TradeTexts.Player.PAUSE : TradeTexts.Player.PLAY;
		String text = session.getString(hint);
		button.setGraphic(icon);
		button.getTooltip().setText(text);
		if (playing) {
			timeline.playFromStart();
		} else {
			timeline.stop();
		}
	}

	/**
	 * Sets the delay chosen to the timer, going on if it plays.
	 */
	private void setDelay() {
		timeline.stop();
		Duration interval = Duration.millis(delay.getValue());
		EventHandler<ActionEvent> tick = event -> next.run();
		KeyFrame frame = new KeyFrame(interval, tick);
		timeline.getKeyFrames().setAll(frame);
		if (playing) {
			timeline.playFromStart();
		}
	}
}
