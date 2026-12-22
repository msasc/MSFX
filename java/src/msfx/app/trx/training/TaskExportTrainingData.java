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
import msfx.lib.db.DBEngine;
import msfx.lib.task.Task;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.ui.chart.indicators.IndicatorData;
import msfx.lib.ui.chart.indicators.TrendSpine;
import msfx.lib.util.Dates;
import msfx.lib.util.NumPy;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;
import msfx.lib.util.json.JSONWriter;

/**
 * Exports the data of the first training scenario (plan 4.4) to a dataset
 * folder that the training in Python reads: the hourly bars of EURUSD of the
 * test server, without the empty slots, and the trend spine of 377 bars with
 * its deviation σ, final over the whole series and as known at each bar. The
 * scenario is fixed in the constants of this class until the rules to vary
 * it are set.
 * <p>
 * The folder, named after the instrument, the time frame and the width, in the
 * datasets of a curve of the root of the training data (see
 * {@link TrainingFolders}), holds these files, the bar <i>i</i> being row
 * <i>i</i> of each array:
 * <ul>
 * <li><b>time.npy</b>: int64 (n), the start of each bar, UTC milliseconds.</li>
 * <li><b>bars.npy</b>: float64 (n, 4), open, high, low and close.</li>
 * <li><b>spine.npy</b>: float64 (n, 2), the final spine and σ, computed over the
 * whole series.</li>
 * <li><b>prov_spine.npy</b>: float32 (n, 188), at row <i>t</i> the spine of bars
 * <i>t</i>-187 to <i>t</i> as known at <i>t</i>, oldest first.</li>
 * <li><b>prov_sigma.npy</b>: float32 (n, 376), at row <i>t</i> the σ of bars
 * <i>t</i>-375 to <i>t</i> as known at <i>t</i>, oldest first.</li>
 * <li><b>manifest.json</b>: its kind, curves, how the dataset was built, the
 * files, the bars where the values are final, and the calendar cut in
 * training, validation and test.</li>
 * </ul>
 * At bar <i>t</i>, the spine of the bars up to <i>t</i>-188 and the σ of the bars
 * up to <i>t</i>-376 are already final: the values of the provisional files are
 * the only ones known at <i>t</i> that differ from the final ones. The
 * provisional values before the first bar are NaN.
 * <p>
 * The values as known at a bar are computed by the same trend spine as the
 * chart, on the bars up to it, enough of them that the window is cut only at
 * the bar. As a check, the values at bars <i>t</i>-188 (spine) and <i>t</i>-376
 * (σ), computed with the bars up to <i>t</i>, must be equal to the final ones;
 * the export fails if any differs. The bars are computed in parallel. The
 * steps are written to the console of the execution and to the log.
 * <p>
 * A dataset is never rewritten, so a training run can always be repeated from
 * the dataset it names: if the folder exists, the export fails, and the folder
 * must be removed by hand to export again.
 *
 * @author Miquel Sas
 */
public class TaskExportTrainingData extends Task {

	/**
	 * The version of the layout of the dataset, written in the manifest.
	 */
	private static final int FORMAT = 1;
	/**
	 * The kind of the dataset, a curve: the folder of the datasets of the kind
	 * in the root of the training data (ADR 0033), and the kind written in the
	 * manifest, the reader Python maps it with.
	 */
	private static final String KIND = "curves";
	/**
	 * The code of the server, the test server.
	 */
	private static final String SERVER_ID = "TD";
	/**
	 * The code of the instrument.
	 */
	private static final String INSTRUMENT_ID = "EURUSD";
	/**
	 * The code of the time frame.
	 */
	private static final String TIME_FRAME_ID = "H01";
	/**
	 * The period of the trend spine, the bars of its window.
	 */
	private static final int SPINE_PERIOD = 377;
	/**
	 * The deviations of the band of the trend spine: σ is the distance from the
	 * spine to the upper line divided by them.
	 */
	private static final double DEVIATIONS = 2.0;
	/**
	 * The last day of the training period, included.
	 */
	private static final LocalDate TRAINING_END = LocalDate.of(2018, 12, 31);
	/**
	 * The last day of the validation period, included; the test period follows
	 * it up to the last bar.
	 */
	private static final LocalDate VALIDATION_END = LocalDate.of(2021, 12, 31);
	/**
	 * The share of the bars after which the progress is written again.
	 */
	private static final int PROGRESS_STEPS = 10;

	/**
	 * The engine of the application database.
	 */
	private final DBEngine db;

	/**
	 * @param db The engine of the application database.
	 */
	public TaskExportTrainingData(DBEngine db) {
		super(true);
		this.db = db;
	}

	/**
	 * @return The name of the dataset folder, like EURUSD-H01-W377.
	 */
	static String getDatasetName() {
		StringBuilder name = new StringBuilder();
		name.append(INSTRUMENT_ID);
		name.append("-");
		name.append(TIME_FRAME_ID);
		name.append("-W");
		name.append(SPINE_PERIOD);
		return name.toString();
	}

	/**
	 * @return The dataset folder.
	 * @throws FileNotFoundException If the root of the training data is not in
	 *                               the class path.
	 */
	static File getDatasetFolder() throws FileNotFoundException {
		String name = getDatasetName();
		File datasets = TrainingFolders.getDatasets(KIND);
		File folder = new File(datasets, name);
		return folder;
	}

	/**
	 * Reads the bars, computes the spine and σ, final and as known at each bar,
	 * checks them and writes the dataset.
	 *
	 * @throws IOException  If the root of the training data is not in the class
	 *                      path, the folder exists or a file can not be
	 *                      written.
	 * @throws SQLException If the quotes can not be read, or there are none.
	 */
	@Override
	public void execute() throws IOException, SQLException {
		File folder = getDatasetFolder();
		if (folder.exists()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The dataset exists, remove it to export again: ");
			msg.append(folder);
			throw new IOException(msg.toString());
		}
		long start = System.nanoTime();

		QuotesBarSource source = new QuotesBarSource(db, SERVER_ID, INSTRUMENT_ID, TIME_FRAME_ID);
		BarSequence sequence = readBars(source);
		int size = sequence.size();
		long period = source.getPeriod().toMillis();
		StringBuilder read = new StringBuilder();
		read.append(size);
		read.append(" bars read");
		progress(read.toString(), start);

		TrendSpine spine = new TrendSpine(SPINE_PERIOD, true, DEVIATIONS);
		IndicatorData finals = new IndicatorData(spine.getLineCount(), size);
		spine.compute(sequence, finals);
		progress("Final spine computed", start);

		int spineTail = spine.getProvisionalBars(0);
		int sigmaTail = spine.getProvisionalBars(1);
		float[] provSpine = new float[size * spineTail];
		float[] provSigma = new float[size * sigmaTail];
		Arrays.fill(provSpine, Float.NaN);
		Arrays.fill(provSigma, Float.NaN);
		AtomicLong mismatches = new AtomicLong();
		AtomicInteger done = new AtomicInteger();
		int progressStep = Math.max(1, size / PROGRESS_STEPS);
		IntConsumer knownAt = t -> {
			if (shouldCancel()) {
				return;
			}
			boolean same = computeKnownAt(spine, sequence, finals, t, provSpine, provSigma);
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
		if (shouldCancel()) {
			setCancelled();
			return;
		}
		if (mismatches.get() > 0) {
			StringBuilder msg = new StringBuilder();
			msg.append("The values known at ");
			msg.append(mismatches.get());
			msg.append(" bars differ from the final ones where they must be equal");
			throw new IllegalStateException(msg.toString());
		}

		if (!folder.mkdirs()) {
			StringBuilder msg = new StringBuilder();
			msg.append("The dataset folder can not be created: ");
			msg.append(folder);
			throw new IOException(msg.toString());
		}
		long[] times = new long[size];
		double[] prices = new double[size * 4];
		double[] spineValues = new double[size * 2];
		for (int i = 0; i < size; i++) {
			times[i] = Slots.timeOf(sequence.getSlot(i), period);
			prices[i * 4] = sequence.getOpen(i);
			prices[i * 4 + 1] = sequence.getHigh(i);
			prices[i * 4 + 2] = sequence.getLow(i);
			prices[i * 4 + 3] = sequence.getClose(i);
			double curve = finals.get(0, i);
			double upper = finals.get(1, i);
			spineValues[i * 2] = curve;
			spineValues[i * 2 + 1] = (upper - curve) / DEVIATIONS;
		}
		File timeFile = new File(folder, "time.npy");
		NumPy.writeInt64(timeFile, times, size);
		File barsFile = new File(folder, "bars.npy");
		NumPy.writeFloat64(barsFile, prices, size, 4);
		File spineFile = new File(folder, "spine.npy");
		NumPy.writeFloat64(spineFile, spineValues, size, 2);
		File provSpineFile = new File(folder, "prov_spine.npy");
		NumPy.writeFloat32(provSpineFile, provSpine, size, spineTail);
		File provSigmaFile = new File(folder, "prov_sigma.npy");
		NumPy.writeFloat32(provSigmaFile, provSigma, size, sigmaTail);
		JSONObject manifest = createManifest(source, times, spine);
		File manifestFile = new File(folder, "manifest.json");
		writeManifest(manifestFile, manifest);
		StringBuilder written = new StringBuilder();
		written.append("Dataset written to ");
		written.append(folder);
		progress(written.toString(), start);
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
			msg.append(INSTRUMENT_ID);
			msg.append(" ");
			msg.append(TIME_FRAME_ID);
			msg.append(" in server ");
			msg.append(SERVER_ID);
			throw new SQLException(msg.toString());
		}
		long period = source.getPeriod().toMillis();
		long firstSlot = Slots.slotOf(firstTime, period);
		long lastSlot = Slots.slotOf(lastTime, period);
		int slots = (int) (lastSlot - firstSlot + 1);
		Bars all = new Bars(period, firstSlot, slots);
		source.readBars(all);
		BarSequence sequence = new BarSequence(all);
		return sequence;
	}

	/**
	 * Computes the spine and σ as known at a bar, on the bars up to it, and keeps
	 * the provisional ones, those of the last bars of each line. The bars taken
	 * are those that the oldest σ kept needs, its fits and their windows, and
	 * one more, so that the check bars, t-188 for the spine and t-376 for σ,
	 * are computed with their whole windows too.
	 *
	 * @param spine     The trend spine.
	 * @param sequence  The bars of the series.
	 * @param finals    The final values.
	 * @param t         The index of the bar.
	 * @param provSpine The provisional spine, by bar and offset.
	 * @param provSigma The provisional σ, by bar and offset.
	 * @return False if a check bar differs from its final value, after the bars
	 *         at the start of the series, whose windows are cut there.
	 */
	private static boolean computeKnownAt(TrendSpine spine, BarSequence sequence, IndicatorData finals, int t,
			float[] provSpine, float[] provSigma) {
		int spineTail = spine.getProvisionalBars(0);
		int sigmaTail = spine.getProvisionalBars(1);
		// The bars from t - sigmaTail, the check bar of sigma, to t: index k is
		// the bar t - sigmaTail + k, and t itself is the last one.
		int count = sigmaTail + 1;
		IndicatorData data = spine.computeKnownAt(sequence, t, count);
		int last = count - 1;
		for (int k = 0; k < spineTail; k++) {
			int index = last - (spineTail - 1 - k);
			double curve = data.get(0, index);
			provSpine[t * spineTail + k] = (float) curve;
		}
		for (int k = 0; k < sigmaTail; k++) {
			int index = last - (sigmaTail - 1 - k);
			double curve = data.get(0, index);
			double upper = data.get(1, index);
			double sigma = (upper - curve) / DEVIATIONS;
			provSigma[t * sigmaTail + k] = (float) sigma;
		}
		// The check bars need their whole windows: from the start of the series
		// on, the first bar of a window is cut.
		int window = spine.getBarsBack() + sigmaTail + 1;
		if (t < window - 1) {
			return true;
		}
		double spineKnown = data.get(0, last - spineTail);
		double spineFinal = finals.get(0, t - spineTail);
		double upperKnown = data.get(1, last - sigmaTail);
		double upperFinal = finals.get(1, t - sigmaTail);
		boolean same = spineKnown == spineFinal && upperKnown == upperFinal;
		return same;
	}

	/**
	 * Creates the manifest of the dataset.
	 *
	 * @param source The source of the quotes.
	 * @param times  The start times of the bars.
	 * @param spine  The trend spine.
	 * @return The manifest.
	 */
	private static JSONObject createManifest(QuotesBarSource source, long[] times, TrendSpine spine) {
		int size = times.length;
		int spineTail = spine.getProvisionalBars(0);
		int sigmaTail = spine.getProvisionalBars(1);
		JSONObject manifest = new JSONObject();
		manifest.put("format", FORMAT);
		manifest.put("kind", KIND);
		manifest.put("name", getDatasetName());
		manifest.put("created", Instant.now().toString());

		JSONObject series = new JSONObject();
		series.put("server", SERVER_ID);
		series.put("instrument", INSTRUMENT_ID);
		series.put("timeFrame", TIME_FRAME_ID);
		series.put("periodMillis", source.getPeriod().toMillis());
		series.put("priceDecimals", source.getPriceDecimals());
		series.put("prices", "mid");
		series.put("blanks", "removed: the bars that exist, one after another");
		series.put("bars", size);
		series.put("firstBar", timeText(times[0]));
		series.put("lastBar", timeText(times[size - 1]));
		manifest.put("series", series);

		JSONObject indicator = new JSONObject();
		indicator.put("name", "TrendSpine");
		indicator.put("period", SPINE_PERIOD);
		indicator.put("halfWidth", spineTail);
		indicator.put("price", "mean of open, high, low and close");
		indicator.put("kernel", "Gaussian, deviation a sixth of the window, cut at the ends of the series");
		indicator.put("sigma", "weighted deviation of the residuals against the spine over the window");
		indicator.put("bandDeviations", DEVIATIONS);
		manifest.put("indicator", indicator);

		JSONObject finals = new JSONObject();
		finals.put("spineFrom", spineTail);
		finals.put("spineTo", size - 1 - spineTail);
		finals.put("sigmaFrom", sigmaTail);
		finals.put("sigmaTo", size - 1 - sigmaTail);
		finals.put("note", "bars whose final values have their whole window, both ends included");
		manifest.put("final", finals);

		JSONObject knownAt = new JSONObject();
		knownAt.put("spineFinalUpTo", offsetText(spineTail));
		knownAt.put("sigmaFinalUpTo", offsetText(sigmaTail));
		knownAt.put("note", "at bar t, the spine and sigma of later bars are those of the provisional files");
		manifest.put("knownAt", knownAt);

		JSONArray files = new JSONArray();
		files.add(file("time.npy", "int64", "[n]", "start of each bar, UTC milliseconds since the epoch"));
		files.add(file("bars.npy", "float64", "[n, 4]", "open, high, low and close"));
		files.add(file("spine.npy", "float64", "[n, 2]", "final spine and sigma"));
		files.add(provisionalFile("prov_spine.npy", "spine", spineTail));
		files.add(provisionalFile("prov_sigma.npy", "sigma", sigmaTail));
		manifest.put("files", files);

		int validationStart = firstIndexAfter(times, TRAINING_END);
		int testStart = firstIndexAfter(times, VALIDATION_END);
		JSONObject cut = new JSONObject();
		cut.put("training", period(timeText(times[0]), TRAINING_END.toString(), 0, validationStart));
		cut.put("validation", period(TRAINING_END.plusDays(1).toString(), VALIDATION_END.toString(), validationStart,
				testStart));
		cut.put("test", period(VALIDATION_END.plusDays(1).toString(), timeText(times[size - 1]), testStart, size));
		cut.put("note", "by the date of the bar; a set whose target reaches the next period is dropped by the run");
		manifest.put("cut", cut);
		return manifest;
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
	 * @param name The name of a provisional file.
	 * @param line The name of its line, spine or sigma.
	 * @param tail The number of provisional bars of the line.
	 * @return The entry of the file in the manifest.
	 */
	private static JSONObject provisionalFile(String name, String line, int tail) {
		StringBuilder shape = new StringBuilder();
		shape.append("[n, ");
		shape.append(tail);
		shape.append("]");
		StringBuilder description = new StringBuilder();
		description.append(line);
		description.append(" of bars ");
		description.append(offsetText(tail - 1));
		description.append(" to t as known at t, oldest first, NaN before the first bar");
		JSONObject file = file(name, "float32", shape.toString(), description.toString());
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
	 * @param times The start times of the bars, ascending.
	 * @param day   A day.
	 * @return The index of the first bar after the day, or the number of bars.
	 */
	private static int firstIndexAfter(long[] times, LocalDate day) {
		LocalDateTime next = day.plusDays(1).atStartOfDay();
		long limit = Dates.toEpochMilli(next);
		int found = Arrays.binarySearch(times, limit);
		int index = found >= 0 ? found : -found - 1;
		return index;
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
	 * Writes a step of the export with the seconds since the start to the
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
