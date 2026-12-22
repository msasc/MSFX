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
package msfx.lib.ui.task;

import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import msfx.lib.app.LibTexts;
import msfx.lib.app.Session;
import msfx.lib.app.Text;
import msfx.lib.task.ConsoleLines;
import msfx.lib.task.Execution;
import msfx.lib.task.ExecutionState;
import msfx.lib.task.Snapshot;
import msfx.lib.task.TaskGroup;
import msfx.lib.task.TaskPool;
import msfx.lib.ui.Desktop;
import msfx.lib.ui.DockManager;
import msfx.lib.ui.View;
import msfx.lib.util.Dates;
import msfx.lib.util.Strings;

/**
 * The view of a long execution: a group of tasks, prepared to run in a pool,
 * followed from the start to the end. One view per execution, docked like any
 * view, so several executions are several tabs. Three bands:
 * <ul>
 * <li>At the top, a form with the progress: the state and the message, the bar
 * and the work done over the total, the start, the elapsed and pending
 * durations and the expected end, and the cause of a failure.</li>
 * <li>In the middle, the console: the lines the tasks write, the last 10,000,
 * in a list that draws only the lines shown. It follows the last line, unless
 * the user scrolls up, and follows it again when the user scrolls back to the
 * end. When the execution fails, the stack trace of the failure is added at the
 * end.</li>
 * <li>At the bottom, the buttons, enabled by the state: Start submits the
 * group, once; Stop asks the execution to stop, and the tasks end at their
 * next check; Close closes the view, before the start or once ended.</li>
 * </ul>
 * While the execution runs, a timer takes a snapshot and reads the new lines of
 * the console a few times per second, and stops at the end. The view can not
 * be closed while it runs, from the button of its tab or of its free window.
 *
 * @author Miquel Sas
 */
public class ExecutionView extends View {

	/**
	 * The interval of the refresh while the execution runs, in milliseconds.
	 */
	private static final double REFRESH_MILLIS = 250;
	/**
	 * The number of lines kept by the console of the view, as many as the console
	 * of the execution keeps.
	 */
	private static final int CONSOLE_LINES = 10000;
	/**
	 * The format of the times of the form.
	 */
	private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
	/**
	 * The text of a value not known.
	 */
	private static final String NO_VALUE = "—";
	/**
	 * The style of the form: a little space around its fields.
	 */
	private static final String FORM_STYLE = "-fx-padding: 8 10 8 10;";
	/**
	 * The style of the labels of the form, a little fainter than their values.
	 */
	private static final String LABEL_STYLE = "-fx-text-fill: -fx-mid-text-color;";
	/**
	 * The style of the console: a fixed width font, so that the columns the tasks
	 * write are aligned.
	 */
	private static final String CONSOLE_STYLE = "-fx-font-family: 'Monospaced'; -fx-font-size: 12px;";
	/**
	 * The style of the bar of the buttons, a bit darker than the background of
	 * the view.
	 */
	private static final String BAR_STYLE = "-fx-background-color: derive(-fx-background, -6%); -fx-padding: 6 10 6 10;";
	/**
	 * The minimum width of the bar of the progress, which takes the width of its
	 * column.
	 */
	private static final double PROGRESS_WIDTH = 220;
	/**
	 * The minimum width of the buttons, so that they are all equal.
	 */
	private static final double BUTTON_WIDTH = 80;
	/**
	 * The horizontal space between the columns of the form and between the
	 * buttons.
	 */
	private static final double GAP = 8;
	/**
	 * The vertical space between the rows of the form.
	 */
	private static final double ROW_GAP = 4;
	/**
	 * The extra space between the two halves of the form.
	 */
	private static final double HALF_GAP = 24;

	/**
	 * The manager of the docks, to close the view.
	 */
	private final DockManager docks;
	/**
	 * The pool that runs the group.
	 */
	private final TaskPool pool;
	/**
	 * The group of tasks executed.
	 */
	private final TaskGroup group;
	/**
	 * The execution, null until the start.
	 */
	private Execution execution;
	/**
	 * The number of the next line of the console to read.
	 */
	private long nextLine;
	/**
	 * The timer that refreshes the view while the execution runs.
	 */
	private final Timeline timer = new Timeline();
	/**
	 * The format of the work, with the separators of the locale of the session.
	 */
	private final NumberFormat workFormat;

	/**
	 * The value of the state.
	 */
	private final Label state = new Label();
	/**
	 * The value of the message.
	 */
	private final Label message = new Label();
	/**
	 * The bar of the progress.
	 */
	private final ProgressBar bar = new ProgressBar(0);
	/**
	 * The percentage of the work done, beside the bar.
	 */
	private final Label percent = new Label();
	/**
	 * The value of the work done over the total.
	 */
	private final Label work = new Label();
	/**
	 * The value of the start time.
	 */
	private final Label startTime = new Label();
	/**
	 * The value of the elapsed duration.
	 */
	private final Label elapsed = new Label();
	/**
	 * The value of the pending duration.
	 */
	private final Label pending = new Label();
	/**
	 * The label of the end time: expected until the end, then the actual end.
	 */
	private final Label endLabel = new Label();
	/**
	 * The value of the end time.
	 */
	private final Label endTime = new Label();
	/**
	 * The label of the failure, shown only when the execution failed.
	 */
	private final Label failureLabel = new Label();
	/**
	 * The value of the failure, the class and the message of the exception.
	 */
	private final Label failure = new Label();
	/**
	 * The console, the lines written by the tasks.
	 */
	private final ListView<String> console = new ListView<>();
	/**
	 * The button that starts the execution.
	 */
	private final Button start = new Button();
	/**
	 * The button that asks the execution to stop.
	 */
	private final Button stop = new Button();
	/**
	 * The button that closes the view.
	 */
	private final Button close = new Button();

	/**
	 * Creates the view of a group of tasks, prepared to be executed in a pool
	 * when the user presses Start. The title of the view is the title of the
	 * group.
	 *
	 * @param desktop The desktop, whose docks hold the view.
	 * @param pool    The pool that will run the group.
	 * @param group   The group of tasks, not submitted yet.
	 */
	public ExecutionView(Desktop desktop, TaskPool pool, TaskGroup group) {
		super(group.getTitle(), new BorderPane());
		this.docks = desktop.getDocks();
		this.pool = pool;
		this.group = group;
		Session session = Session.getMaster();
		Locale locale = session.getLocale();
		workFormat = NumberFormat.getIntegerInstance(locale);

		BorderPane layout = (BorderPane) getContent();
		GridPane form = createForm();
		layout.setTop(form);
		console.setStyle(CONSOLE_STYLE);
		console.setFocusTraversable(false);
		layout.setCenter(console);
		HBox buttons = createButtons();
		layout.setBottom(buttons);

		EventHandler<ActionEvent> tick = event -> refresh();
		javafx.util.Duration interval = javafx.util.Duration.millis(REFRESH_MILLIS);
		KeyFrame frame = new KeyFrame(interval, tick);
		timer.getKeyFrames().add(frame);
		timer.setCycleCount(Timeline.INDEFINITE);

		showReady();
	}

	/**
	 * Creates the form of the progress, in two halves: the state, the message,
	 * the bar and the work at the left; the times at the right; the failure
	 * below, across both, only when the execution failed.
	 *
	 * @return The form.
	 */
	private GridPane createForm() {
		GridPane form = new GridPane();
		form.setStyle(FORM_STYLE);
		form.setHgap(GAP);
		form.setVgap(ROW_GAP);

		// The labels never shrink: a long message gives up its width, not them.
		ColumnConstraints leftLabels = new ColumnConstraints();
		leftLabels.setMinWidth(Region.USE_PREF_SIZE);
		ColumnConstraints leftValues = new ColumnConstraints();
		leftValues.setHgrow(Priority.ALWAYS);
		leftValues.setMinWidth(PROGRESS_WIDTH + GAP);
		ColumnConstraints rightLabels = new ColumnConstraints();
		rightLabels.setHalignment(HPos.LEFT);
		rightLabels.setMinWidth(Region.USE_PREF_SIZE);
		// As wide as a time from the start, so that the right half does not move
		// when the dashes become times.
		ColumnConstraints rightValues = new ColumnConstraints();
		LocalDateTime sampleTime = LocalDateTime.of(2000, 12, 28, 20, 58, 58);
		String sample = TIME_FORMAT.format(sampleTime);
		javafx.scene.text.Text sampleText = new javafx.scene.text.Text(sample);
		double timeWidth = sampleText.getLayoutBounds().getWidth();
		rightValues.setMinWidth(timeWidth);
		form.getColumnConstraints().addAll(leftLabels, leftValues, rightLabels, rightValues);

		// The message and the bar take the width of their column, up to the right
		// half: a long message is cut only there, and the bar never gets shorter
		// than its minimum.
		message.setMaxWidth(Double.MAX_VALUE);
		bar.setMinWidth(PROGRESS_WIDTH);
		bar.setMaxWidth(Double.MAX_VALUE);
		HBox.setHgrow(bar, Priority.ALWAYS);
		// As wide as the widest percentage, so that the bar keeps its length when
		// the percentage appears or grows.
		javafx.scene.text.Text widestPercent = new javafx.scene.text.Text("100 %");
		double percentWidth = widestPercent.getLayoutBounds().getWidth();
		percent.setMinWidth(percentWidth);
		HBox progress = new HBox(GAP, bar, percent);
		progress.setAlignment(Pos.CENTER_LEFT);

		addField(form, LibTexts.Execution.STATE, 0, state);
		addField(form, LibTexts.Execution.MESSAGE, 1, message);
		addField(form, LibTexts.Execution.PROGRESS, 2, progress);
		addField(form, LibTexts.Execution.WORK, 3, work);

		Session session = Session.getMaster();
		addRightField(form, LibTexts.Execution.START_TIME, 0, startTime);
		addRightField(form, LibTexts.Execution.ELAPSED, 1, elapsed);
		addRightField(form, LibTexts.Execution.PENDING, 2, pending);
		String endText = session.getString(LibTexts.Execution.EXPECTED_END);
		endLabel.setText(endText);
		endLabel.setStyle(LABEL_STYLE);
		GridPane.setMargin(endLabel, new Insets(0, 0, 0, HALF_GAP));
		form.add(endLabel, 2, 3);
		form.add(endTime, 3, 3);

		String failureText = session.getString(LibTexts.Execution.FAILURE);
		failureLabel.setText(failureText);
		failureLabel.setStyle(LABEL_STYLE);
		form.add(failureLabel, 0, 4);
		form.add(failure, 1, 4, 3, 1);
		failureLabel.managedProperty().bind(failureLabel.visibleProperty());
		failure.managedProperty().bind(failure.visibleProperty());
		failureLabel.setVisible(false);
		failure.setVisible(false);
		return form;
	}

	/**
	 * Adds a field to the left half of the form: its label and its value.
	 *
	 * @param form  The form.
	 * @param text  The text of the label.
	 * @param row   The row.
	 * @param value The value.
	 */
	private static void addField(GridPane form, Text text, int row, Node value) {
		Label label = createLabel(text);
		form.add(label, 0, row);
		form.add(value, 1, row);
	}

	/**
	 * Adds a field to the right half of the form, a little apart from the left
	 * one: its label and its value.
	 *
	 * @param form  The form.
	 * @param text  The text of the label.
	 * @param row   The row.
	 * @param value The value.
	 */
	private static void addRightField(GridPane form, Text text, int row, Node value) {
		Label label = createLabel(text);
		GridPane.setMargin(label, new Insets(0, 0, 0, HALF_GAP));
		form.add(label, 2, row);
		form.add(value, 3, row);
	}

	/**
	 * Creates a label of the form.
	 *
	 * @param text The text.
	 * @return The label.
	 */
	private static Label createLabel(Text text) {
		Session session = Session.getMaster();
		String string = session.getString(text);
		Label label = new Label(string);
		label.setStyle(LABEL_STYLE);
		return label;
	}

	/**
	 * Creates the bar of the buttons, at the right: Start, Stop and Close.
	 *
	 * @return The bar.
	 */
	private HBox createButtons() {
		Session session = Session.getMaster();
		String startText = session.getString(LibTexts.Execution.START);
		start.setText(startText);
		EventHandler<ActionEvent> startAction = event -> start();
		start.setOnAction(startAction);
		String stopText = session.getString(LibTexts.Execution.STOP);
		stop.setText(stopText);
		EventHandler<ActionEvent> stopAction = event -> stop();
		stop.setOnAction(stopAction);
		String closeText = session.getString(LibTexts.Execution.CLOSE);
		close.setText(closeText);
		EventHandler<ActionEvent> closeAction = event -> docks.closeView(this);
		close.setOnAction(closeAction);
		for (Button button : List.of(start, stop, close)) {
			button.setMinWidth(BUTTON_WIDTH);
		}

		Region space = new Region();
		HBox.setHgrow(space, Priority.ALWAYS);
		HBox buttons = new HBox(GAP, space, start, stop, close);
		buttons.setAlignment(Pos.CENTER_RIGHT);
		buttons.setStyle(BAR_STYLE);
		return buttons;
	}

	/**
	 * Submits the group to the pool, once, and starts the timer that follows
	 * the execution.
	 */
	private void start() {
		if (execution != null) {
			return;
		}
		execution = pool.submit(group);
		refresh();
		timer.play();
	}

	/**
	 * Asks the execution to stop. The tasks end at their next check, and the
	 * view follows the execution until it ends.
	 */
	private void stop() {
		if (execution == null) {
			return;
		}
		execution.requestCancel();
		refresh();
	}

	/**
	 * Shows the view of an execution not started yet: only Start and Close.
	 */
	private void showReady() {
		Session session = Session.getMaster();
		String readyText = session.getString(LibTexts.Execution.STATE_READY);
		state.setText(readyText);
		message.setText("");
		percent.setText("");
		work.setText(NO_VALUE);
		startTime.setText(NO_VALUE);
		elapsed.setText(NO_VALUE);
		pending.setText(NO_VALUE);
		endTime.setText(NO_VALUE);
		start.setDisable(false);
		stop.setDisable(true);
		close.setDisable(false);
		setClosable(true);
	}

	/**
	 * Refreshes the view from a snapshot of the execution and the new lines of
	 * the console, read after the snapshot: once the snapshot has ended, the
	 * console has all its lines. At the end, stops the timer and adds the stack
	 * trace of the failure, if any, to the console.
	 */
	private void refresh() {
		Snapshot snapshot = execution.getSnapshot();
		ConsoleLines read = execution.getConsole(nextLine);
		nextLine = read.nextLine();
		List<String> lines = new ArrayList<>(read.lines());
		// The trace goes with the last lines, in one append: the console decides
		// whether to follow the end on the lines it has laid out.
		boolean ended = snapshot.hasEnded();
		Exception exc = snapshot.getFailure();
		if (ended && exc != null) {
			String trace = Strings.getStackTrace(exc);
			String[] traceLines = trace.split("\\R");
			List<String> traceList = Arrays.asList(traceLines);
			lines.addAll(traceList);
		}
		appendLines(lines);
		showSnapshot(snapshot);
		if (ended) {
			timer.stop();
		}
	}

	/**
	 * Shows the values of a snapshot in the form and enables the buttons by its
	 * state.
	 *
	 * @param snapshot The snapshot.
	 */
	private void showSnapshot(Snapshot snapshot) {
		Session session = Session.getMaster();
		boolean ended = snapshot.hasEnded();
		boolean cancelRequested = snapshot.isCancelRequested();
		ExecutionState executionState = snapshot.getState();
		Text stateText = getStateText(executionState, cancelRequested);
		String stateString = session.getString(stateText);
		state.setText(stateString);
		String messageText = snapshot.getMessage();
		message.setText(messageText);

		showWork(snapshot);

		LocalDateTime startValue = snapshot.getStartTime();
		String startText = formatTime(startValue);
		startTime.setText(startText);
		Duration elapsedValue = snapshot.getElapsedDuration();
		String elapsedText = formatDuration(elapsedValue);
		elapsed.setText(elapsedText);
		Duration pendingValue = snapshot.getPendingDuration();
		String pendingText = formatDuration(pendingValue);
		pending.setText(pendingText);
		Text endText;
		if (ended) {
			endText = LibTexts.Execution.ENDED;
		} else {
			endText = LibTexts.Execution.EXPECTED_END;
		}
		String endString = session.getString(endText);
		endLabel.setText(endString);
		LocalDateTime endValue = snapshot.getExpectedEndTime();
		String endTimeText = formatTime(endValue);
		endTime.setText(endTimeText);

		Exception exc = snapshot.getFailure();
		boolean failed = (exc != null);
		failureLabel.setVisible(failed);
		failure.setVisible(failed);
		if (failed) {
			String failureText = formatFailure(exc);
			failure.setText(failureText);
		}

		start.setDisable(true);
		stop.setDisable(ended || cancelRequested);
		close.setDisable(!ended);
		setClosable(ended);
	}

	/**
	 * Shows the work of a snapshot: the bar, the percentage and the work done
	 * over the total. Indeterminate, the bar moves without a value until the end,
	 * and then it is full. Determinate, the counting and the processing each fill
	 * the bar with their own work. A stop or a failure leaves the bar where it
	 * was.
	 *
	 * @param snapshot The snapshot.
	 */
	private void showWork(Snapshot snapshot) {
		boolean ended = snapshot.hasEnded();
		ExecutionState executionState = snapshot.getState();
		boolean succeeded = (executionState == ExecutionState.SUCCEEDED);
		boolean indeterminate = snapshot.isIndeterminate();
		if (indeterminate) {
			double progress;
			if (!ended) {
				progress = ProgressBar.INDETERMINATE_PROGRESS;
			} else if (succeeded) {
				progress = 1;
			} else {
				progress = 0;
			}
			bar.setProgress(progress);
			percent.setText("");
			work.setText(NO_VALUE);
			return;
		}
		long done = snapshot.getWorkDone();
		long total = snapshot.getTotalWork();
		double fraction = 0;
		if (total > 0) {
			fraction = Math.min(1.0, (double) done / total);
		}
		if (ended && succeeded) {
			fraction = 1;
		}
		bar.setProgress(fraction);
		long percentValue = Math.round(fraction * 100);
		StringBuilder percentText = new StringBuilder();
		percentText.append(percentValue);
		percentText.append(" %");
		percent.setText(percentText.toString());
		String doneText = workFormat.format(done);
		String totalText = workFormat.format(total);
		StringBuilder workText = new StringBuilder();
		workText.append(doneText);
		workText.append(" / ");
		workText.append(totalText);
		work.setText(workText.toString());
	}

	/**
	 * Returns the text of the state shown: the state of the execution, or
	 * stopping from a cancel request until the end.
	 *
	 * @param executionState  The state of the execution.
	 * @param cancelRequested True if a cancel was requested.
	 * @return The text.
	 */
	private static Text getStateText(ExecutionState executionState, boolean cancelRequested) {
		Text text = switch (executionState) {
			case COUNTING:
			case RUNNING:
				if (cancelRequested) {
					yield LibTexts.Execution.STATE_STOPPING;
				}
				if (executionState == ExecutionState.COUNTING) {
					yield LibTexts.Execution.STATE_COUNTING;
				}
				yield LibTexts.Execution.STATE_RUNNING;
			case SUCCEEDED:
				yield LibTexts.Execution.STATE_SUCCEEDED;
			case CANCELLED:
				yield LibTexts.Execution.STATE_CANCELLED;
			case FAILED:
				yield LibTexts.Execution.STATE_FAILED;
		};
		return text;
	}

	/**
	 * Adds lines to the end of the console, dropping the oldest beyond its limit.
	 * If the last line was shown before, the console scrolls to show the new
	 * last line; if the user had scrolled up, it stays where it is.
	 *
	 * @param lines The lines.
	 */
	private void appendLines(List<String> lines) {
		if (lines.isEmpty()) {
			return;
		}
		boolean following = isShowingEnd();
		ObservableList<String> items = console.getItems();
		items.addAll(lines);
		int excess = items.size() - CONSOLE_LINES;
		if (excess > 0) {
			items.remove(0, excess);
		}
		// Scrolled by the list, not by its flow: the list updates the number of
		// cells of the flow before, so the new last line can be reached.
		if (following) {
			int last = items.size() - 1;
			console.scrollTo(last);
		}
	}

	/**
	 * Tells whether the console shows its last line, or has not been shown yet.
	 *
	 * @return True if the last line is shown.
	 */
	private boolean isShowingEnd() {
		VirtualFlow<?> flow = getFlow();
		if (flow == null) {
			return true;
		}
		IndexedCell<?> cell = flow.getLastVisibleCell();
		if (cell == null) {
			return true;
		}
		int index = cell.getIndex();
		int size = console.getItems().size();
		return index >= size - 1;
	}

	/**
	 * Returns the flow of the cells of the console, which tells the lines shown.
	 *
	 * @return The flow, or null if the console has no skin yet.
	 */
	private VirtualFlow<?> getFlow() {
		Node node = console.lookup(".virtual-flow");
		if (node instanceof VirtualFlow<?> flow) {
			return flow;
		}
		return null;
	}

	/**
	 * Writes a time of the form.
	 *
	 * @param time The time, or null.
	 * @return The text, or the mark of no value if the time is null.
	 */
	private static String formatTime(LocalDateTime time) {
		if (time == null) {
			return NO_VALUE;
		}
		String text = TIME_FORMAT.format(time);
		return text;
	}

	/**
	 * Writes a duration of the form.
	 *
	 * @param duration The duration, or null.
	 * @return The text, or the mark of no value if the duration is null.
	 */
	private static String formatDuration(Duration duration) {
		if (duration == null) {
			return NO_VALUE;
		}
		String text = Dates.toHMS(duration);
		return text;
	}

	/**
	 * Writes the cause of a failure: the class of the exception and its message.
	 *
	 * @param exc The exception.
	 * @return The text.
	 */
	private static String formatFailure(Exception exc) {
		StringBuilder text = new StringBuilder();
		text.append(exc.getClass().getSimpleName());
		String excMessage = exc.getMessage();
		if (excMessage != null) {
			text.append(": ");
			text.append(excMessage);
		}
		return text.toString();
	}
}
