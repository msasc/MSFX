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
package msfx.app.trx.training;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.chart.Series;
import msfx.lib.db.DBEngine;
import msfx.lib.task.Task;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.Indicator;
import msfx.lib.ui.chart.indicators.IndicatorData;
import msfx.lib.ui.chart.indicators.IndicatorKind;
import msfx.lib.util.Dates;
import msfx.lib.util.NumPy;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;
import msfx.lib.util.json.JSONWriter;

/**
 * Generates the training data of the forecast schemes (plan 4.4), a dataset
 * folder that the training in Python reads: the bars of a series chosen, an
 * instrument of a server in a time frame, without the empty slots, and, if the
 * content chosen has one (see {@link DatasetContent}), a curve of the chart:
 * the trend spine of a period, final over the whole series and as known at each
 * bar. The averages that look only back are not in the dataset: the closes are
 * enough to train any of them.
 * <p>
 * The calendar cut is by shares of the bars of the series: 70 % for training,
 * 15 % for validation and the rest for test, each boundary moved back to the
 * first bar of its UTC day, so a period never splits a day. Each series gets
 * its own dates: two instruments with different histories are tested on
 * different years.
 * <p>
 * The folder, named after the server, the instrument, the time frame and the
 * code of the curve if any, like TD-EURUSD-H01 or TD-EURUSD-H01-TS377, goes in
 * the datasets of its kind of the root of the training data (see
 * {@link TrainingFolders}): prices or curves. It holds these files, the bar
 * <i>i</i> being row <i>i</i> of the arrays:
 * <ul>
 * <li><b>time.npy</b>: int64 (n), the start of each bar, UTC milliseconds.</li>
 * <li><b>bars.npy</b>: float64 (n, 4), open, high, low and close.</li>
 * <li><b>curve.npy</b>, only with a curve: float64 (n), the final curve,
 * computed over the whole series.</li>
 * <li><b>prov_curve.npy</b>, only with a curve: float32 (n, tail), the
 * provisional bars of the curve, like the 188 of a trend spine of 377: at row
 * <i>t</i> the curve of bars <i>t</i> - tail + 1 to <i>t</i> as known at
 * <i>t</i>, oldest first.</li>
 * <li><b>manifest.json</b>: its kind, how the dataset was built, the files, the
 * bars where the curve is final, and the calendar cut in training, validation
 * and test.</li>
 * </ul>
 * At bar <i>t</i>, the curve of the bars up to <i>t</i> - tail is already
 * final: the values of the provisional file are the only ones known at
 * <i>t</i> that differ from the final ones. The provisional values before the
 * first bar are NaN.
 * <p>
 * The values as known at a bar are computed by the same indicator as the
 * chart, on the bars up to it, enough of them that the window is cut only at
 * the bar (see {@link Indicator#computeKnownAt}). As a check, the value at bar
 * <i>t</i> - tail, computed with the bars up to <i>t</i>, must be equal to the
 * final one, up to the rounding; the generation fails if any differs. The bars
 * are computed in parallel. The steps are written to the console of the
 * execution and to the log.
 * <p>
 * A dataset is never rewritten, so a training run can always be repeated from
 * the dataset it names: if the folder exists, the generation fails, and the
 * folder must be removed by hand to generate it again.
 *
 * @author Miquel Sas
 */
public class TaskGenerateForecastData extends Task {

	/**
	 * The version of the layout of a dataset of a curve, written in the manifest:
	 * 2 has the curve of any indicator and no σ.
	 */
	private static final int FORMAT_CURVES = 2;
	/**
	 * The version of the layout of a dataset of prices, written in the manifest.
	 */
	private static final int FORMAT_PRICES = 1;
	/**
	 * The share of the bars of the training period, from the first bar.
	 */
	private static final double TRAINING_SHARE = 0.70;
	/**
	 * The share of the bars of the validation period, after the training; the
	 * test period has the rest, up to the last bar.
	 */
	private static final double VALIDATION_SHARE = 0.15;
	/**
	 * The share of the bars after which the progress is written again.
	 */
	private static final int PROGRESS_STEPS = 10;
	/**
	 * The largest relative difference allowed in the check between the value
	 * known at a bar and the final one, the rounding.
	 */
	private static final double CHECK_TOLERANCE = 1e-12;
	/**
	 * How the trend spine is computed, in English, for the manifest.
	 */
	private static final String SPINE_DEFINITION = "a centered Gaussian fit of the mean of the bar, cut at the ends";

	/**
	 * A curve computed over the series.
	 *
	 * @param indicator   The indicator.
	 * @param finals      Its final values.
	 * @param provisional Its values as known at each bar, by bar and offset.
	 */
	private record Curve(Indicator indicator, IndicatorData finals, float[] provisional) {
	}

	/**
	 * The engine of the application database.
	 */
	private final DBEngine db;
	/**
	 * The series, an instrument of a server in a time frame.
	 */
	private final Series series;
	/**
	 * What the dataset holds.
	 */
	private final DatasetContent content;
	/**
	 * The period of the curve, ignored without one.
	 */
	private final int period;

	/**
	 * @param db      The engine of the application database.
	 * @param series  The series, an instrument of a server in a time frame.
	 * @param content What the dataset holds.
	 * @param period  The period of the curve, already validated, ignored without
	 *                one.
	 */
	public TaskGenerateForecastData(DBEngine db, Series series, DatasetContent content, int period) {
		super(true);
		this.db = db;
		this.series = series;
		this.content = content;
		this.period = period;
	}

	/**
	 * @param series  The series, an instrument of a server in a time frame.
	 * @param content What the dataset holds.
	 * @param period  The period of the curve, ignored without one.
	 * @return The name of the dataset folder, like TD-EURUSD-H01 or
	 *         TD-EURUSD-H01-TS377.
	 */
	public static String getDatasetName(Series series, DatasetContent content, int period) {
		StringBuilder name = new StringBuilder();
		name.append(series.serverId());
		name.append("-");
		name.append(series.instrumentId());
		name.append("-");
		name.append(series.timeFrameId());
		if (content.hasCurve()) {
			String code = TrainingCurves.getCode(IndicatorKind.TREND_SPINE, period, 1);
			name.append("-");
			name.append(code);
		}
		return name.toString();
	}

	/**
	 * @param series  The series, an instrument of a server in a time frame.
	 * @param content What the dataset holds.
	 * @param period  The period of the curve, ignored without one.
	 * @return The dataset folder.
	 * @throws FileNotFoundException If the root of the training data is not in
	 *                               the class path.
	 */
	public static File getDatasetFolder(Series series, DatasetContent content, int period)
			throws FileNotFoundException {
		String name = getDatasetName(series, content, period);
		String kind = content.getKind();
		File datasets = TrainingFolders.getDatasets(kind);
		File folder = new File(datasets, name);
		return folder;
	}

	/**
	 * Reads the bars, computes the curve if the dataset has one, and writes the
	 * dataset.
	 *
	 * @throws IOException  If the root of the training data is not in the class
	 *                      path, the folder exists or a file can not be
	 *                      written.
	 * @throws SQLException If the quotes can not be read, or there are none.
	 */
	@Override
	public void execute() throws IOException, SQLException {
		File folder = getDatasetFolder(series, content, period);
		if (folder.exists()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The dataset exists, remove it to generate it again: ");
			msg.append(folder);
			throw new IOException(msg.toString());
		}
		long start = System.nanoTime();

		String serverId = series.serverId();
		String instrumentId = series.instrumentId();
		String timeFrameId = series.timeFrameId();
		QuotesBarSource source = new QuotesBarSource(db, serverId, instrumentId, timeFrameId);
		BarSequence sequence = readBars(source);
		int size = sequence.size();
		long periodMillis = source.getPeriod().toMillis();
		StringBuilder read = new StringBuilder();
		read.append(size);
		read.append(" bars read");
		progress(read.toString(), start);

		Curve curve = null;
		if (content.hasCurve()) {
			curve = computeCurve(sequence, start);
			if (shouldCancel()) {
				setCancelled();
				return;
			}
		}

		if (!folder.mkdirs()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The dataset folder can not be created: ");
			msg.append(folder);
			throw new IOException(msg.toString());
		}
		long[] times = new long[size];
		double[] prices = new double[size * 4];
		for (int i = 0; i < size; i++) {
			times[i] = Slots.timeOf(sequence.getSlot(i), periodMillis);
			prices[i * 4] = sequence.getOpen(i);
			prices[i * 4 + 1] = sequence.getHigh(i);
			prices[i * 4 + 2] = sequence.getLow(i);
			prices[i * 4 + 3] = sequence.getClose(i);
		}
		File timeFile = new File(folder, "time.npy");
		NumPy.writeInt64(timeFile, times, size);
		File barsFile = new File(folder, "bars.npy");
		NumPy.writeFloat64(barsFile, prices, size, 4);
		if (curve != null) {
			writeCurve(folder, curve, size);
		}
		JSONObject manifest = createManifest(source, times, curve);
		File manifestFile = new File(folder, "manifest.json");
		writeManifest(manifestFile, manifest);
		StringBuilder written = new StringBuilder();
		written.append("Dataset written to ");
		written.append(folder);
		progress(written.toString(), start);
	}

	/**
	 * Computes the trend spine, final and as known at each bar, and checks that
	 * both agree where the known one is already final.
	 *
	 * @param sequence The bars of the series.
	 * @param start    The start of the generation, for the progress.
	 * @return The curve, incomplete if the task has been cancelled.
	 * @throws IllegalStateException If the values known at any bar differ from
	 *                               the final ones where they must be equal.
	 */
	private Curve computeCurve(BarSequence sequence, long start) {
		int size = sequence.size();
		Indicator curve = TrainingCurves.create(IndicatorKind.TREND_SPINE, period, 1);
		IndicatorData finals = new IndicatorData(curve.getLineCount(), size);
		curve.compute(sequence, finals);
		progress("Final curve computed", start);

		int tail = curve.getProvisionalBars(0);
		float[] provisional = new float[size * tail];
		Arrays.fill(provisional, Float.NaN);
		AtomicLong mismatches = new AtomicLong();
		AtomicInteger done = new AtomicInteger();
		int progressStep = Math.max(1, size / PROGRESS_STEPS);
		IntConsumer knownAt = t -> {
			if (shouldCancel()) {
				return;
			}
			boolean same = computeKnownAt(curve, sequence, finals, t, provisional);
			if (!same) {
				mismatches.incrementAndGet();
			}
			int count = done.incrementAndGet();
			if (count % progressStep == 0) {
				StringBuilder msg = new StringBuilder();
				msg.append("Values as known at each bar: ");
				msg.append(count * 100L / size);
				msg.append("%");
				progress(msg.toString(), start);
			}
		};
		// In the common pool: a parallel stream runs in the pool of the thread
		// that starts it, and the pool of the task has a single thread.
		IntStream bars = IntStream.range(0, size);
		Runnable allBars = () -> bars.parallel().forEach(knownAt);
		ForkJoinPool common = ForkJoinPool.commonPool();
		ForkJoinTask<?> job = common.submit(allBars);
		job.join();
		if (mismatches.get() > 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("The values known at ");
			msg.append(mismatches.get());
			msg.append(" bars differ from the final ones, where they must be equal");
			throw new IllegalStateException(msg.toString());
		}
		Curve computed = new Curve(curve, finals, provisional);
		return computed;
	}

	/**
	 * Writes the arrays of the curve.
	 *
	 * @param folder The folder of the dataset.
	 * @param curve  The curve.
	 * @param size   The number of bars.
	 * @throws IOException If a file can not be written.
	 */
	private static void writeCurve(File folder, Curve curve, int size) throws IOException {
		double[] values = new double[size];
		for (int i = 0; i < size; i++) {
			values[i] = curve.finals().get(0, i);
		}
		File curveFile = new File(folder, "curve.npy");
		NumPy.writeFloat64(curveFile, values, size);
		int tail = curve.indicator().getProvisionalBars(0);
		File provisionalFile = new File(folder, "prov_curve.npy");
		NumPy.writeFloat32(provisionalFile, curve.provisional(), size, tail);
	}

	/**
	 * Reads all the bars of the series, without the empty slots.
	 *
	 * @param source The source of the quotes.
	 * @return The sequence of the bars.
	 * @throws SQLException If the quotes can not be read, or there are none.
	 */
	private BarSequence readBars(QuotesBarSource source) throws SQLException {
		long firstTime = source.getFirstTime();
		long lastTime = source.getLastTime();
		if (firstTime < 0 || lastTime < 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("There are no quotes of ");
			msg.append(series.instrumentId());
			msg.append(" ");
			msg.append(series.timeFrameId());
			msg.append(" in server ");
			msg.append(series.serverId());
			throw new SQLException(msg.toString());
		}
		long periodMillis = source.getPeriod().toMillis();
		long firstSlot = Slots.slotOf(firstTime, periodMillis);
		long lastSlot = Slots.slotOf(lastTime, periodMillis);
		int slots = (int) (lastSlot - firstSlot + 1);
		Bars all = new Bars(periodMillis, firstSlot, slots);
		source.readBars(all);
		BarSequence sequence = new BarSequence(all);
		return sequence;
	}

	/**
	 * Computes the curve as known at a bar, on the bars up to it, and keeps the
	 * provisional values, those of its last bars. The bars taken are those of
	 * the tail and one more, the check bar t - tail, so that it is computed
	 * with its whole window too.
	 *
	 * @param curve       The indicator of the curve.
	 * @param sequence    The bars of the series.
	 * @param finals      The final values.
	 * @param t           The index of the bar.
	 * @param provisional The provisional curve, by bar and offset.
	 * @return False if the check bar differs from its final value, after the
	 *         bars at the start of the series, whose windows are cut there.
	 */
	private static boolean computeKnownAt(Indicator curve, BarSequence sequence, IndicatorData finals, int t,
			float[] provisional) {
		int tail = curve.getProvisionalBars(0);
		// The bars from t - tail, the check bar, to t: index k is the bar t - tail
		// + k, and t itself is the last one.
		int count = tail + 1;
		IndicatorData data = curve.computeKnownAt(sequence, t, count);
		int last = count - 1;
		for (int k = 0; k < tail; k++) {
			int index = last - (tail - 1 - k);
			double value = data.get(0, index);
			provisional[t * tail + k] = (float) value;
		}
		// The check bar needs its whole window: from the start of the series on,
		// the first bar of a window is cut, or has no value.
		int window = curve.getBarsBack() + tail + 1;
		if (t < window - 1) {
			return true;
		}
		double known = data.get(0, last - tail);
		double value = finals.get(0, t - tail);
		double difference = Math.abs(known - value);
		boolean same = difference <= CHECK_TOLERANCE * Math.abs(value);
		return same;
	}

	/**
	 * Creates the manifest of the dataset.
	 *
	 * @param source The source of the quotes.
	 * @param times  The start times of the bars.
	 * @param curve  The curve, or null without one.
	 * @return The manifest.
	 */
	private JSONObject createManifest(QuotesBarSource source, long[] times, Curve curve) {
		int size = times.length;
		JSONObject manifest = new JSONObject();
		manifest.put("format", curve != null ? FORMAT_CURVES : FORMAT_PRICES);
		manifest.put("kind", content.getKind());
		manifest.put("name", getDatasetName(series, content, period));
		manifest.put("created", Instant.now().toString());

		JSONObject described = new JSONObject();
		described.put("server", series.serverId());
		described.put("instrument", series.instrumentId());
		described.put("timeFrame", series.timeFrameId());
		described.put("periodMillis", source.getPeriod().toMillis());
		described.put("priceDecimals", source.getPriceDecimals());
		described.put("prices", "mid");
		described.put("blanks", "removed: the bars that exist, one after another");
		described.put("bars", size);
		described.put("firstBar", timeText(times[0]));
		described.put("lastBar", timeText(times[size - 1]));
		manifest.put("series", described);

		JSONArray files = new JSONArray();
		files.add(file("time.npy", "int64", "[n]", "start of each bar, UTC milliseconds since the epoch"));
		files.add(file("bars.npy", "float64", "[n, 4]", "open, high, low and close"));
		if (curve != null) {
			describeCurve(manifest, files, curve.indicator(), size);
		}
		manifest.put("files", files);

		int validationStart = boundary(times, TRAINING_SHARE);
		int testStart = boundary(times, TRAINING_SHARE + VALIDATION_SHARE);
		LocalDateTime validationTime = Dates.fromEpochMilli(times[validationStart]);
		LocalDateTime testTime = Dates.fromEpochMilli(times[testStart]);
		LocalDate validationDay = validationTime.toLocalDate();
		LocalDate testDay = testTime.toLocalDate();
		String validationFrom = validationDay.toString();
		String trainingTo = validationDay.minusDays(1).toString();
		String testFrom = testDay.toString();
		String validationTo = testDay.minusDays(1).toString();
		JSONObject cut = new JSONObject();
		cut.put("training", period(timeText(times[0]), trainingTo, 0, validationStart));
		cut.put("validation", period(validationFrom, validationTo, validationStart, testStart));
		cut.put("test", period(testFrom, timeText(times[size - 1]), testStart, size));
		cut.put("rule", shareRule());
		cut.put("note", "by the date of the bar; a set whose target reaches the next period is dropped by the run");
		manifest.put("cut", cut);
		return manifest;
	}

	/**
	 * Describes the curve in the manifest: its indicator, the bars where it is
	 * final, what is known at each bar, and its files.
	 *
	 * @param manifest The manifest.
	 * @param files    The entries of the files of the dataset, added to.
	 * @param curve    The indicator of the curve.
	 * @param size     The number of bars.
	 */
	private void describeCurve(JSONObject manifest, JSONArray files, Indicator curve, int size) {
		int tail = curve.getProvisionalBars(0);
		int back = curve.getBarsBack();
		int ahead = curve.getBarsAhead();
		IndicatorKind kind = IndicatorKind.TREND_SPINE;
		JSONObject indicator = new JSONObject();
		indicator.put("kind", kind.name());
		indicator.put("name", kind.getName().english());
		indicator.put("period", period);
		indicator.put("provisionalBars", tail);
		indicator.put("barsBack", back);
		indicator.put("barsAhead", ahead);
		indicator.put("definition", SPINE_DEFINITION);
		manifest.put("indicator", indicator);

		JSONObject finals = new JSONObject();
		finals.put("curveFrom", back);
		finals.put("curveTo", size - 1 - ahead);
		finals.put("note", "bars whose final values have their whole window, both ends included");
		manifest.put("final", finals);

		JSONObject knownAt = new JSONObject();
		knownAt.put("curveFinalUpTo", offsetText(tail));
		knownAt.put("note", "at bar t, the curve of later bars is that of the provisional file");
		manifest.put("knownAt", knownAt);

		files.add(file("curve.npy", "float64", "[n]", "final curve"));
		files.add(provisionalFile(tail));
	}

	/**
	 * Returns the first bar of a period of the cut: the bar at a share of the
	 * bars, moved back to the first bar of its UTC day.
	 *
	 * @param times The start times of the bars, ascending.
	 * @param share The share of the bars before the period.
	 * @return The index of the first bar of the period.
	 */
	private static int boundary(long[] times, double share) {
		int index = (int) (times.length * share);
		LocalDateTime time = Dates.fromEpochMilli(times[index]);
		LocalDateTime dayStart = time.toLocalDate().atStartOfDay();
		long startMillis = Dates.toEpochMilli(dayStart);
		int found = Arrays.binarySearch(times, startMillis);
		int first = found >= 0 ? found : -found - 1;
		return first;
	}

	/**
	 * @return The rule of the cut, in English, for the manifest.
	 */
	private static String shareRule() {
		long training = Math.round(TRAINING_SHARE * 100);
		long validation = Math.round(VALIDATION_SHARE * 100);
		long test = 100 - training - validation;
		StringBuilder rule = new StringBuilder();
		rule.append("shares of the bars, ");
		rule.append(training);
		rule.append(" / ");
		rule.append(validation);
		rule.append(" / ");
		rule.append(test);
		rule.append(" %, each boundary moved back to the first bar of its UTC day");
		return rule.toString();
	}

	/**
	 * @param name        The name of a file.
	 * @param dtype       The type of its elements.
	 * @param shape       Its shape.
	 * @param description What it holds.
	 * @return The entry of the file in the manifest.
	 */
	private static JSONObject file(String name, String dtype, String shape, String description) {
		JSONObject file = new JSONObject();
		file.put("name", name);
		file.put("dtype", dtype);
		file.put("shape", shape);
		file.put("description", description);
		return file;
	}

	/**
	 * @param tail The number of provisional bars of the curve.
	 * @return The entry of the provisional file in the manifest.
	 */
	private static JSONObject provisionalFile(int tail) {
		StringBuilder shape = new StringBuilder();
		shape.append("[n, ");
		shape.append(tail);
		shape.append("]");
		StringBuilder description = new StringBuilder();
		description.append("curve of bars ");
		description.append(offsetText(tail - 1));
		description.append(" to t as known at t, oldest first, NaN before the first bar");
		JSONObject file = file("prov_curve.npy", "float32", shape.toString(), description.toString());
		return file;
	}

	/**
	 * @param offset A number of bars.
	 * @return The bar that number of bars before bar t, like t - 188.
	 */
	private static String offsetText(int offset) {
		StringBuilder text = new StringBuilder();
		text.append("t - ");
		text.append(offset);
		return text.toString();
	}

	/**
	 * @param from      The first day or time of the period.
	 * @param to        The last day or time of the period.
	 * @param fromIndex The index of its first bar.
	 * @param toIndex   The index after its last bar.
	 * @return The entry of a period of the cut in the manifest.
	 */
	private static JSONObject period(String from, String to, int fromIndex, int toIndex) {
		JSONObject period = new JSONObject();
		period.put("from", from);
		period.put("to", to);
		period.put("fromIndex", fromIndex);
		period.put("toIndex", toIndex);
		return period;
	}

	/**
	 * @param millis A time, UTC milliseconds since the epoch.
	 * @return The time in ISO format, in UTC.
	 */
	private static String timeText(long millis) {
		Instant instant = Instant.ofEpochMilli(millis);
		String text = instant.toString();
		return text;
	}

	/**
	 * Writes the manifest, readable, in UTF-8.
	 *
	 * @param file     The file.
	 * @param manifest The manifest.
	 * @throws IOException If the file can not be written.
	 */
	private static void writeManifest(File file, JSONObject manifest) throws IOException {
		JSONWriter writer = new JSONWriter(true);
		try (FileOutputStream stream = new FileOutputStream(file);
				Writer out = new BufferedWriter(new OutputStreamWriter(stream, StandardCharsets.UTF_8))) {
			writer.write(out, manifest);
		}
	}

	/**
	 * Writes a step of the generation with the seconds since the start to the
	 * console of the execution and to the log, and notifies it as the message of
	 * the progress.
	 *
	 * @param step  The step.
	 * @param start The start, from {@link System#nanoTime()}.
	 */
	private void progress(String step, long start) {
		long seconds = (System.nanoTime() - start) / 1000000000L;
		StringBuilder msg = new StringBuilder();
		msg.append(step);
		msg.append(" (");
		msg.append(seconds);
		msg.append(" s)");
		String text = msg.toString();
		notifyConsole(text);
		getLog().info(getClass().getName(), text);
		notifyMessage(text);
	}
}
