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
 * The progress of a work, notified by those who do it and followed by the user
 * interface.
 * <p>
 * <b>Scope.</b> A progress covers one task or a group of tasks. Its start and
 * end are notified once each, before and after all the executions it covers.
 * In between, the work notifies the total work, the work done and a message
 * that describes what is being done.
 * <p>
 * <b>Determinate or not.</b> Whether the total work is known is fixed on
 * creation, because it must be known before the execution starts. A
 * determinate progress notifies a total work and the work done, and has
 * estimates of the duration. An indeterminate one notifies only the message,
 * and has no estimates until it ends.
 * <p>
 * <b>Writing.</b> The notify methods are package-private: only the classes of
 * the package write a progress. They validate what they receive: the start and
 * the end are notified once and in order, and the work only on a determinate
 * progress, with positive values.
 * <p>
 * <b>Reading.</b> The user interface polls {@link #getSnapshot()} at its own
 * pace. Each call returns a new {@link Snapshot} with the values notified and
 * the durations and estimates derived from them. Nothing is pushed to the
 * reader.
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
 *
 * @author Miquel Sas
 */
public class Progress {

	/**
	 * The values of a progress at a point in time, taken by
	 * {@link Progress#getSnapshot()}. It is a copy that is not updated: to follow
	 * the progress, a new snapshot is taken.
	 * <p>
	 * Before the start, it holds only the values already known: the current
	 * time, the message, the work and whether the progress is indeterminate.
	 * While running, the elapsed duration is measured up to the current time and
	 * the estimates are projected linearly from the fraction of work done. Once
	 * ended, it is frozen at the end: the elapsed duration is measured up to the
	 * end time and the estimates are the actual values.
	 */
	public static class Snapshot {
		/**
		 * The time when the progress started, null if it has not started.
		 */
		private LocalDateTime startTime;
		/**
		 * The time when the snapshot was taken.
		 */
		private LocalDateTime currentTime;
		/**
		 * The time when the progress ended, null if it has not ended.
		 */
		private LocalDateTime endTime;
		/**
		 * The time when the progress is expected to end, the end time once ended,
		 * null if it can not be estimated.
		 */
		private LocalDateTime expectedEndTime;
		/**
		 * The last message notified, empty if none or null.
		 */
		private String message;
		/**
		 * The work done when the snapshot was taken.
		 */
		private long workDone;
		/**
		 * The total work, zero if not notified.
		 */
		private long totalWork;
		/**
		 * True if the total work of the progress is unknown.
		 */
		private boolean indeterminate;
		/**
		 * The duration from the start to the current time, or to the end time once
		 * ended, null if the progress has not started.
		 */
		private Duration elapsedDuration;
		/**
		 * The estimated duration of the whole progress, the actual one once ended,
		 * null if it can not be estimated.
		 */
		private Duration estimatedDuration;
		/**
		 * The duration estimated to be pending until the end, zero once ended,
		 * null if it can not be estimated.
		 */
		private Duration pendingDuration;

		/**
		 * Returns the time when the progress started.
		 *
		 * @return The start time, or null if the progress has not started.
		 */
		public LocalDateTime getStartTime() {
			return startTime;
		}

		/**
		 * Returns the time when the snapshot was taken.
		 *
		 * @return The current time.
		 */
		public LocalDateTime getCurrentTime() {
			return currentTime;
		}

		/**
		 * Returns the time when the progress ended.
		 *
		 * @return The end time, or null if the progress has not ended.
		 */
		public LocalDateTime getEndTime() {
			return endTime;
		}

		/**
		 * Tells whether the progress has ended. Once ended, the snapshot is frozen
		 * at the end time and the estimates are the actual values.
		 *
		 * @return True if the progress has ended.
		 */
		public boolean hasEnded() {
			return endTime != null;
		}

		/**
		 * Returns the time when the progress is expected to end, the end time once
		 * ended.
		 *
		 * @return The expected end time, or null if it can not be estimated yet: no
		 *         total work or no work done.
		 */
		public LocalDateTime getExpectedEndTime() {
			return expectedEndTime;
		}

		/**
		 * Returns the last message notified.
		 *
		 * @return The message, empty if none was notified or it was null, never
		 *         null.
		 */
		public String getMessage() {
			return message;
		}

		/**
		 * Returns the work done when the snapshot was taken.
		 *
		 * @return The work done, always zero for an indeterminate progress.
		 */
		public long getWorkDone() {
			return workDone;
		}

		/**
		 * Returns the total work to do.
		 *
		 * @return The total work, zero if not notified yet, always zero for an
		 *         indeterminate progress.
		 */
		public long getTotalWork() {
			return totalWork;
		}

		/**
		 * Tells whether the progress is indeterminate, that is, whether its total
		 * work is unknown. An indeterminate progress has no work and no estimates
		 * until it ends.
		 *
		 * @return True if the progress is indeterminate.
		 */
		public boolean isIndeterminate() {
			return indeterminate;
		}

		/**
		 * Returns the duration elapsed from the start to the current time, or to the
		 * end time once ended.
		 *
		 * @return The elapsed duration, or null if the progress has not started.
		 */
		public Duration getElapsedDuration() {
			return elapsedDuration;
		}

		/**
		 * Returns the estimated duration of the whole progress, the actual duration
		 * once ended. It is never shorter than the elapsed duration.
		 *
		 * @return The estimated duration, or null if it can not be estimated yet: no
		 *         total work or no work done.
		 */
		public Duration getEstimatedDuration() {
			return estimatedDuration;
		}

		/**
		 * Returns the duration estimated to be pending until the end, zero once
		 * ended. It is never negative.
		 *
		 * @return The pending duration, or null if it can not be estimated yet: no
		 *         total work or no work done.
		 */
		public Duration getPendingDuration() {
			return pendingDuration;
		}
	}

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
	 * The start mark, null until the start is notified. Set only once, with a
	 * compare and set.
	 */
	private final AtomicReference<Mark> start = new AtomicReference<>();
	/**
	 * The end mark, null until the end is notified.
	 */
	private final AtomicReference<Mark> end = new AtomicReference<>();
	/**
	 * The work done, the sum of the increases notified. Zero on creation and
	 * always zero for an indeterminate progress.
	 */
	private final AtomicLong workDone = new AtomicLong();
	/**
	 * The total work, the last one notified. Zero until notified, and always
	 * zero for an indeterminate progress.
	 */
	private final AtomicLong totalWork = new AtomicLong();
	/**
	 * Tells whether the total work is unknown. Fixed on creation, because it must
	 * be known before the execution starts: an indeterminate progress notifies no
	 * total and no work, and has no estimates.
	 */
	private final boolean indeterminate;
	/**
	 * The last message notified, empty on creation. It may hold a null notified,
	 * shown as empty in the snapshot.
	 */
	private final AtomicReference<String> message = new AtomicReference<>("");

	/**
	 * Creates a progress, determinate or not.
	 *
	 * @param indeterminate True if the total work is unknown: then no total and no
	 *                      work can be notified.
	 */
	public Progress(boolean indeterminate) {
		this.indeterminate = indeterminate;
	}

	/**
	 * Notifies the start of the progress, before all the executions it covers. A
	 * progress is started only once: the start time is set with a compare and set,
	 * so it can not be started twice nor by two threads at a time. The rest of the
	 * values keep what they hold, the initial ones or those already notified.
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
	 * Notifies the end of the progress, after all the executions it covers. A
	 * progress is ended only once, and only after it has been started: the end
	 * mark is set with a compare and set, so it can not be ended twice nor by two
	 * threads at a time, and an end before the start would give negative
	 * durations.
	 *
	 * @throws IllegalStateException If the progress has not been started, or has
	 *                               already been ended.
	 */
	void notifyEnd() {
		boolean started = (start.get() != null);
		if (!started) {
			throw new IllegalStateException("The progress has not been started");
		}
		Mark now = Mark.now();
		boolean first = end.compareAndSet(null, now);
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
	 * Notifies the total work to do. It can be notified again if the total is
	 * revised during the work.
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
	 * Notifies an increase of the work done.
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
	 * Notifies one unit of work done.
	 *
	 * @throws IllegalStateException If the progress is indeterminate.
	 */
	void notifyStep() {
		notifyWorkIncrease(1);
	}

	/**
	 * Takes a snapshot of the progress: the values notified, and the durations and
	 * estimates derived from them. It does not block and it can be called from
	 * any thread, so the user interface can poll it at its own pace.
	 * <p>
	 * The values are read one by one, without a lock: a snapshot may mix values
	 * notified just before and just after it is taken, and the following one is
	 * up to date. The start and the end are each read once, so the snapshot is
	 * consistent with them.
	 * <p>
	 * The estimates are computed only for a determinate progress with a total
	 * work and some work done. They are linear: the elapsed duration scaled by
	 * the inverse of the fraction of work done. With more work done than the
	 * total, the estimated duration is floored at the elapsed one and the pending
	 * at zero.
	 *
	 * @return A new snapshot, never null.
	 */
	public Snapshot getSnapshot() {

		Snapshot snapshot = new Snapshot();

		// What is known before the start is always set, so that a snapshot taken
		// before the start tells the truth about it.
		Mark markCurrent = Mark.now();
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

		// The start mark is read once, because it can be set while the snapshot is
		// being built. Not started: no times and no durations.
		Mark markStart = start.get();
		if (markStart == null) {
			return snapshot;
		}

		// The end mark is read once, because it can be set while the snapshot is
		// being built. Once ended, the snapshot is frozen at the end: the durations
		// are measured up to it instead of up to the current time.
		Mark markEnd = end.get();
		boolean ended = (markEnd != null);

		snapshot.startTime = markStart.time();
		if (ended) {
			snapshot.endTime = markEnd.time();
		}

		// Durations are measured on the monotonic clock, never on the wall clock.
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

		// The estimate needs a total to compare with and some work done to know the
		// rate. Without them it is unknown, and the estimate fields stay null.
		boolean estimable = (snapshot.totalWork > 0 && snapshot.workDone > 0);
		if (!estimable) {
			return snapshot;
		}

		// Linear estimate: the elapsed time scaled by the inverse of the fraction
		// done. Computed in double on milliseconds, because the arithmetic of
		// Duration works on nanoseconds and can overflow with a large total.
		long elapsedMillis = snapshot.elapsedDuration.toMillis();
		double elapsed = (double) elapsedMillis;
		double estimated = elapsed * snapshot.totalWork / snapshot.workDone;
		long estimatedMillis = (long) estimated;

		// Overrun: with more work done than the total, the estimate falls below the
		// elapsed time. The work is not over until the end is notified, so the
		// estimate is floored at the elapsed time and the pending at zero.
		if (estimatedMillis < elapsedMillis) {
			estimatedMillis = elapsedMillis;
		}
		long pendingMillis = estimatedMillis - elapsedMillis;

		snapshot.estimatedDuration = Duration.ofMillis(estimatedMillis);
		snapshot.pendingDuration = Duration.ofMillis(pendingMillis);
		// The expected end is projected from the current wall clock time, not from
		// the start time, so that a jump of the wall clock since the start does not
		// move it.
		snapshot.expectedEndTime = snapshot.currentTime.plus(snapshot.pendingDuration);

		return snapshot;
	}
}
