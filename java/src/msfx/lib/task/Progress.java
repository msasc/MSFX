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
package msfx.lib.task;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The progress of an execution, notified by the pool and the tasks, and read
 * by the user interface through {@link Execution#getSnapshot()}. It is
 * internal to the package: the user interface sees only the {@link Snapshot}.
 * <p>
 * <b>Phases.</b> One progress covers the whole execution of a group, in two
 * phases. The pool starts it when the group is submitted. While counting, the
 * pool notifies the number of tasks to count as the total work and one step
 * per task counted. When the counting ends, the pool switches it to the
 * processing, with the sum of the totals of the tasks as the total work and
 * the work done back to zero; from then on, the tasks notify their work, and a
 * task that revises its total changes the total by the difference. The last
 * task to end ends it. A group with nothing to count switches to the
 * processing right after the start.
 * <p>
 * <b>State.</b> The state of the execution follows from the phase: COUNTING
 * until the switch, RUNNING from it. The end is notified with the final
 * state, resolved from the states of the tasks, and from then on the message
 * tells it: "Execution succeeded", "Execution failed" or "Execution was
 * cancelled".
 * <p>
 * <b>Determinate or not.</b> Whether the total work is known is fixed on
 * creation, because it must be known before the execution starts. An
 * indeterminate progress does not count, notifies no work and has no
 * estimates until it ends.
 * <p>
 * <b>Validation.</b> The start, the switch to the processing and the end are
 * notified once each and in order, and the work only on a determinate
 * progress, with positive values.
 * <p>
 * <b>Estimates.</b> They are given only while processing, with a total work
 * and some work done: the rate of the processing projects the time pending,
 * and the estimated duration is the elapsed one, the counting included, plus
 * the pending one. While counting there are none: an estimate of the counting
 * would read as the end of the whole execution.
 * <p>
 * <b>Threads.</b> The values are held in atomic fields, so any thread can
 * notify and any thread can take a snapshot. A snapshot reads the values one
 * by one: it may mix values notified just before and just after it is taken,
 * and the following snapshot is up to date. For a display polled at regular
 * intervals this is harmless, and it keeps the notify methods, called inside
 * the work, free of locks and allocations.
 * <p>
 * <b>Clocks.</b> The times are taken from the wall clock, to show them. The
 * durations are measured with the monotonic clock, {@link System#nanoTime()},
 * so that a jump of the wall clock, on a daylight saving change or when the
 * system clock is adjusted, does not spoil them.
 * <p>
 * <b>Console.</b> The progress also keeps the console of the execution, the
 * lines its tasks write, in any phase. It is read apart from the snapshot,
 * from a line number, see {@link Console}.
 *
 * @author Miquel Sas
 */
final class Progress {

	/**
	 * A point in time taken with both clocks at once: the wall clock, to show it,
	 * and the monotonic clock, to measure durations. The wall clock can jump, on a
	 * daylight saving change or when the system clock is adjusted, while
	 * {@link System#nanoTime()} only moves forward, so durations measured with it
	 * are always right. Both are held in one object so that they are set and read
	 * together.
	 *
	 * @param time  The wall clock time, to show.
	 * @param nanos The monotonic time, only meaningful to subtract another one.
	 */
	private record Mark(LocalDateTime time, long nanos) {
		/**
		 * Takes the mark of the current time.
		 *
		 * @return The mark.
		 */
		private static Mark now() {
			LocalDateTime time = LocalDateTime.now();
			long nanos = System.nanoTime();
			return new Mark(time, nanos);
		}
	}

	/**
	 * The end of the execution: its mark and its final state, held in one object
	 * so that a snapshot sees both or neither.
	 *
	 * @param mark  The end mark.
	 * @param state The final state.
	 */
	private record End(Mark mark, ExecutionState state) {
	}

	/**
	 * The message of an execution that succeeded.
	 */
	private static final String SUCCEEDED_MESSAGE = "Execution succeeded";
	/**
	 * The message of an execution that failed.
	 */
	private static final String FAILED_MESSAGE = "Execution failed";
	/**
	 * The message of an execution that was cancelled.
	 */
	private static final String CANCELLED_MESSAGE = "Execution was cancelled";

	/**
	 * The title of the execution, copied to every snapshot.
	 */
	private final String title;
	/**
	 * Tells whether the total work is unknown. Fixed on creation, because it must
	 * be known before the execution starts: an indeterminate progress notifies no
	 * total and no work, and has no estimates.
	 */
	private final boolean indeterminate;
	/**
	 * The start mark, null until the start is notified. Set only once, with a
	 * compare and set.
	 */
	private final AtomicReference<Mark> start = new AtomicReference<>();
	/**
	 * The mark of the switch to the processing, null while counting. Set only
	 * once, with a compare and set.
	 */
	private final AtomicReference<Mark> processing = new AtomicReference<>();
	/**
	 * The end mark with the final state, null until the end is notified. Set only
	 * once, with a compare and set.
	 */
	private final AtomicReference<End> end = new AtomicReference<>();
	/**
	 * The work done, the sum of the increases notified in the current phase. Zero
	 * on creation and on the switch to the processing, always zero for an
	 * indeterminate progress.
	 */
	private final AtomicLong workDone = new AtomicLong();
	/**
	 * The total work of the current phase. Zero until notified, and always zero
	 * for an indeterminate progress.
	 */
	private final AtomicLong totalWork = new AtomicLong();
	/**
	 * The last message notified, empty on creation. It may hold a null notified,
	 * shown as empty in the snapshot.
	 */
	private final AtomicReference<String> message = new AtomicReference<>("");
	/**
	 * The console, the lines written by the tasks.
	 */
	private final Console console = new Console();

	/**
	 * Creates a progress, determinate or not.
	 *
	 * @param title         The title of the execution.
	 * @param indeterminate True if the total work is unknown: then no total and no
	 *                      work can be notified.
	 */
	Progress(String title, boolean indeterminate) {
		this.title = title;
		this.indeterminate = indeterminate;
	}

	/**
	 * Tells whether the total work is unknown, so that the classes of the package
	 * can skip the notifications of work it does not accept.
	 *
	 * @return True if the progress is indeterminate.
	 */
	boolean isIndeterminate() {
		return indeterminate;
	}

	/**
	 * Tells whether the progress has switched to the processing, so that the
	 * tasks notify their work and their messages only then, and not while they
	 * are counted.
	 *
	 * @return True if the progress is processing, or has ended after processing.
	 */
	boolean isProcessing() {
		Mark mark = processing.get();
		return mark != null;
	}

	/**
	 * Notifies the start of the execution, when it is submitted. A progress is
	 * started only once: the start mark is set with a compare and set, so it can
	 * not be started twice nor by two threads at a time.
	 *
	 * @throws IllegalStateException If the progress has already been started.
	 */
	void notifyStart() {
		Mark now = Mark.now();
		boolean first = start.compareAndSet(null, now);
		if (!first) {
			throw new IllegalStateException("The progress has already been started");
		}
	}

	/**
	 * Notifies the switch from the counting to the processing, once the total
	 * work is known. The work done goes back to zero and the total work is set,
	 * before the mark of the switch, so that a snapshot that sees the processing
	 * sees its values: one taken in between shows them as still counting, which
	 * has no estimates.
	 *
	 * @param totalWork The total work of the processing, zero if unknown, as for
	 *                  an indeterminate progress or a total counted as zero.
	 * @throws IllegalStateException    If the progress has not been started, has
	 *                                  already switched, or is indeterminate and
	 *                                  receives a total.
	 * @throws IllegalArgumentException If the total work is negative.
	 */
	void notifyProcessing(long totalWork) {
		boolean started = (start.get() != null);
		if (!started) {
			throw new IllegalStateException("The progress has not been started");
		}
		boolean switched = (processing.get() != null);
		if (switched) {
			throw new IllegalStateException("The progress is already processing");
		}
		if (totalWork < 0) {
			throw new IllegalArgumentException("The total work can not be negative");
		}
		if (indeterminate && totalWork > 0) {
			throw new IllegalStateException("Not supported for an indeterminate progress");
		}
		this.workDone.set(0);
		this.totalWork.set(totalWork);
		Mark now = Mark.now();
		boolean first = processing.compareAndSet(null, now);
		if (!first) {
			throw new IllegalStateException("The progress is already processing");
		}
	}

	/**
	 * Notifies the end of the execution, after all its tasks have ended, with its
	 * final state. A progress is ended only once, and only after it has been
	 * started: the end is set with a compare and set, so it can not be ended
	 * twice nor by two threads at a time, and an end before the start would give
	 * negative durations.
	 *
	 * @param state The final state: SUCCEEDED, FAILED or CANCELLED.
	 * @throws IllegalArgumentException If the state is not a final one.
	 * @throws IllegalStateException    If the progress has not been started, or
	 *                                  has already been ended.
	 */
	void notifyEnd(ExecutionState state) {
		boolean isFinal = switch (state) {
			case COUNTING:
			case RUNNING:
				yield false;
			case SUCCEEDED:
			case FAILED:
			case CANCELLED:
				yield true;
		};
		if (!isFinal) {
			throw new IllegalArgumentException("The end needs a final state");
		}
		boolean started = (start.get() != null);
		if (!started) {
			throw new IllegalStateException("The progress has not been started");
		}
		Mark now = Mark.now();
		End endNow = new End(now, state);
		boolean first = end.compareAndSet(null, endNow);
		if (!first) {
			throw new IllegalStateException("The progress has already been ended");
		}
	}

	/**
	 * Notifies the message that describes the current work. A null message is
	 * shown as an empty string in the snapshot.
	 *
	 * @param message The message.
	 */
	void notifyMessage(String message) {
		this.message.set(message);
	}

	/**
	 * Notifies the total work of the counting, the number of tasks to count. The
	 * total of the processing is notified with {@link #notifyProcessing(long)}.
	 *
	 * @param totalWork The total work, greater than zero.
	 * @throws IllegalStateException    If the progress is indeterminate.
	 * @throws IllegalArgumentException If the total work is not greater than zero.
	 */
	void notifyTotalWork(long totalWork) {
		if (indeterminate) {
			throw new IllegalStateException("Not supported for an indeterminate progress");
		}
		if (totalWork <= 0) {
			throw new IllegalArgumentException("The total work must be greater than zero");
		}
		this.totalWork.set(totalWork);
	}

	/**
	 * Notifies an increase of the work done in the current phase.
	 *
	 * @param workIncrease The increase, greater than zero.
	 * @throws IllegalStateException    If the progress is indeterminate.
	 * @throws IllegalArgumentException If the increase is not greater than zero.
	 */
	void notifyWorkIncrease(long workIncrease) {
		if (indeterminate) {
			throw new IllegalStateException("Not supported for an indeterminate progress");
		}
		if (workIncrease <= 0) {
			throw new IllegalArgumentException("The work increase must be greater than zero");
		}
		this.workDone.addAndGet(workIncrease);
	}

	/**
	 * Revises the total work of the processing, when a task revises its own: the
	 * total changes by the difference between the new total of the task and the
	 * one it had.
	 *
	 * @param difference The difference, positive or negative.
	 * @throws IllegalStateException If the progress is indeterminate or not
	 *                               processing: while counting, the total is the
	 *                               number of tasks to count.
	 */
	void reviseTotalWork(long difference) {
		if (indeterminate) {
			throw new IllegalStateException("Not supported for an indeterminate progress");
		}
		boolean switched = (processing.get() != null);
		if (!switched) {
			throw new IllegalStateException("The total work is revised only while processing");
		}
		this.totalWork.addAndGet(difference);
	}

	/**
	 * Notifies one unit of work done in the current phase.
	 *
	 * @throws IllegalStateException If the progress is indeterminate.
	 */
	void notifyStep() {
		notifyWorkIncrease(1);
	}

	/**
	 * Writes a line to the console, from any thread and in any phase, without
	 * blocking. A null line is written as an empty one.
	 *
	 * @param line The line.
	 */
	void notifyConsole(String line) {
		console.write(line);
	}

	/**
	 * Reads the lines of the console from a number on, see
	 * {@link Console#read(long)}.
	 *
	 * @param fromLine The number of the first line to read, zero the first time.
	 * @return The lines, with the number to ask in the next read.
	 * @throws IllegalArgumentException If the number is negative or beyond the
	 *                                  lines written.
	 */
	ConsoleLines getConsole(long fromLine) {
		ConsoleLines lines = console.read(fromLine);
		return lines;
	}

	/**
	 * Takes a snapshot of the progress: the values notified, and the durations and
	 * estimates derived from them. It does not block and it can be called from
	 * any thread, so the user interface can poll it at its own pace.
	 * <p>
	 * The values are read one by one, without a lock: a snapshot may mix values
	 * notified just before and just after it is taken, and the following one is
	 * up to date. The marks are each read once, so the snapshot is consistent
	 * with them.
	 * <p>
	 * The estimates are linear on the processing alone: the time elapsed since
	 * the switch to the processing, scaled by the fraction of work pending to
	 * work done, gives the pending duration; the estimated duration is the
	 * elapsed one plus the pending one, the counting included. With more work
	 * done than the total, the pending duration is zero.
	 *
	 * @return A new snapshot, never null.
	 */
	Snapshot getSnapshot() {

		Snapshot snapshot = new Snapshot();

		// What is known before the start is always set, so that a snapshot taken
		// before the start tells the truth about it.
		Mark markCurrent = Mark.now();
		snapshot.title = title;
		snapshot.currentTime = markCurrent.time();
		// A null message notified is shown as an empty one.
		String currentMessage = message.get();
		if (currentMessage == null) {
			currentMessage = "";
		}
		snapshot.message = currentMessage;
		snapshot.workDone = workDone.get();
		snapshot.totalWork = totalWork.get();
		snapshot.indeterminate = indeterminate;

		// The marks are read once each, because they can be set while the snapshot
		// is being built. Not started: no times and no durations. The state is
		// COUNTING, as it is from the creation until the start, which is notified
		// before the submit returns.
		Mark markStart = start.get();
		Mark markProcessing = processing.get();
		End endRead = end.get();
		boolean ended = (endRead != null);
		ExecutionState state;
		if (ended) {
			state = endRead.state();
		} else if (markProcessing != null) {
			state = ExecutionState.RUNNING;
		} else {
			state = ExecutionState.COUNTING;
		}
		snapshot.state = state;
		if (markStart == null) {
			return snapshot;
		}

		snapshot.startTime = markStart.time();
		Mark markEnd = null;
		if (ended) {
			markEnd = endRead.mark();
			snapshot.endTime = markEnd.time();
			// Once ended, the message tells the final state, in place of the last one
			// notified.
			snapshot.message = getFinalMessage(state);
		}

		// Durations are measured on the monotonic clock, never on the wall clock.
		// Once ended, the snapshot is frozen at the end: the durations are measured
		// up to it instead of up to the current time.
		Mark markReference;
		if (ended) {
			markReference = markEnd;
		} else {
			markReference = markCurrent;
		}
		long elapsedNanos = markReference.nanos() - markStart.nanos();
		snapshot.elapsedDuration = Duration.ofNanos(elapsedNanos);

		// Ended: the estimates are the actual values, also for an indeterminate
		// progress, because the duration is known.
		if (ended) {
			snapshot.estimatedDuration = snapshot.elapsedDuration;
			snapshot.pendingDuration = Duration.ZERO;
			snapshot.expectedEndTime = snapshot.endTime;
			return snapshot;
		}

		if (snapshot.indeterminate) {
			return snapshot;
		}

		// While counting there are no estimates: an estimate of the counting would
		// read as the end of the whole execution.
		if (markProcessing == null) {
			return snapshot;
		}

		// The estimate needs a total to compare with and some work done to know the
		// rate. Without them it is unknown, and the estimate fields stay null.
		boolean estimable = (snapshot.totalWork > 0 && snapshot.workDone > 0);
		if (!estimable) {
			return snapshot;
		}

		// Linear estimate on the processing alone, so that the time spent counting
		// does not enter the rate: the time elapsed processing, scaled by the work
		// pending over the work done. Computed in double on milliseconds, because
		// the arithmetic of Duration works on nanoseconds and can overflow with a
		// large total.
		long processingNanos = markCurrent.nanos() - markProcessing.nanos();
		Duration processingDuration = Duration.ofNanos(processingNanos);
		long processingMillis = processingDuration.toMillis();
		long workPending = snapshot.totalWork - snapshot.workDone;
		// Overrun: with more work done than the total, nothing is pending. The work
		// is not over until the end is notified, so the pending stays at zero.
		if (workPending < 0) {
			workPending = 0;
		}
		double pending = (double) processingMillis * workPending / snapshot.workDone;
		long pendingMillis = (long) pending;

		snapshot.pendingDuration = Duration.ofMillis(pendingMillis);
		snapshot.estimatedDuration = snapshot.elapsedDuration.plus(snapshot.pendingDuration);
		// The expected end is projected from the current wall clock time, not from
		// the start time, so that a jump of the wall clock since the start does not
		// move it.
		snapshot.expectedEndTime = snapshot.currentTime.plus(snapshot.pendingDuration);

		return snapshot;
	}

	/**
	 * Returns the message that tells the final state of an ended execution.
	 *
	 * @param state The final state.
	 * @return The message.
	 * @throws IllegalArgumentException If the state is not a final one.
	 */
	private static String getFinalMessage(ExecutionState state) {
		String finalMessage = switch (state) {
			case COUNTING:
			case RUNNING:
				throw new IllegalArgumentException("Not a final state");
			case SUCCEEDED:
				yield SUCCEEDED_MESSAGE;
			case FAILED:
				yield FAILED_MESSAGE;
			case CANCELLED:
				yield CANCELLED_MESSAGE;
		};
		return finalMessage;
	}
}
