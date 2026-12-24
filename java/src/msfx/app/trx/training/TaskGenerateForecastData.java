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

import msfx.app.trx.chart.QuotesBarSource;
import msfx.app.trx.chart.Series;
import msfx.lib.db.DBEngine;
import msfx.lib.task.Task;
import msfx.lib.ui.chart.Bars;
import msfx.lib.ui.chart.Slots;
import msfx.lib.ui.chart.indicators.BarSequence;
import msfx.lib.util.Dates;
import msfx.lib.util.NumPy;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;
import msfx.lib.util.json.JSONWriter;

/**
 * Generates the training data of the forecast (plan 4.4), a dataset folder that
 * the training in Python reads: the bars of a series chosen, an instrument of a
 * server in a time frame, without the empty slots. The averages are not in it:
 * the closes are enough to train any of them, chosen when the training is
 * launched (ADR 0040).
 * <p>
 * The calendar cut is by shares of the bars of the series: 70 % for training,
 * 15 % for validation and the rest for test, each boundary moved back to the
 * first bar of its UTC day, so a period never splits a day. Each series gets
 * its own dates: two instruments with different histories are tested on
 * different years.
 * <p>
 * The folder, named after the server, the instrument and the time frame, like
 * TD-EURUSD-H01, goes in the datasets of prices of the root of the training
 * data (see {@link TrainingFolders}). It holds these files, the bar <i>i</i>
 * being row <i>i</i> of the arrays:
 * <ul>
 * <li><b>time.npy</b>: int64 (n), the start of each bar, UTC milliseconds.</li>
 * <li><b>bars.npy</b>: float64 (n, 4), open, high, low and close.</li>
 * <li><b>manifest.json</b>: its kind, the series, the files, and the calendar
 * cut in training, validation and test.</li>
 * </ul>
 * The steps are written to the console of the execution and to the log.
 * <p>
 * A dataset is never rewritten, so a training run can always be repeated from
 * the dataset it names: if the folder exists, the generation fails, and the
 * folder must be removed by hand to generate it again.
 *
 * @author Miquel Sas
 */
public class TaskGenerateForecastData extends Task {

	/**
	 * The version of the layout of the dataset, written in the manifest.
	 */
	private static final int FORMAT = 1;
	/**
	 * The kind of the dataset: its folder in the root of the training data (ADR
	 * 0033), also written in the manifest.
	 */
	private static final String KIND = "prices";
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
	 * The engine of the application database.
	 */
	private final DBEngine db;
	/**
	 * The series, an instrument of a server in a time frame.
	 */
	private final Series series;

	/**
	 * @param db     The engine of the application database.
	 * @param series The series, an instrument of a server in a time frame.
	 */
	public TaskGenerateForecastData(DBEngine db, Series series) {
		super(true);
		this.db = db;
		this.series = series;
	}

	/**
	 * @param series The series, an instrument of a server in a time frame.
	 * @return The name of the dataset folder, like TD-EURUSD-H01.
	 */
	public static String getDatasetName(Series series) {
		StringBuilder name = new StringBuilder();
		name.append(series.serverId());
		name.append("-");
		name.append(series.instrumentId());
		name.append("-");
		name.append(series.timeFrameId());
		return name.toString();
	}

	/**
	 * @param series The series, an instrument of a server in a time frame.
	 * @return The dataset folder.
	 * @throws FileNotFoundException If the root of the training data is not in
	 *                               the class path.
	 */
	public static File getDatasetFolder(Series series) throws FileNotFoundException {
		String name = getDatasetName(series);
		File datasets = TrainingFolders.getDatasets(KIND);
		File folder = new File(datasets, name);
		return folder;
	}

	/**
	 * Reads the bars and writes the dataset.
	 *
	 * @throws IOException  If the root of the training data is not in the class
	 *                      path, the folder exists or a file can not be
	 *                      written.
	 * @throws SQLException If the quotes can not be read, or there are none.
	 */
	@Override
	public void execute() throws IOException, SQLException {
		File folder = getDatasetFolder(series);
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
		JSONObject manifest = createManifest(source, times);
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
	 * Creates the manifest of the dataset.
	 *
	 * @param source The source of the quotes.
	 * @param times  The start times of the bars.
	 * @return The manifest.
	 */
	private JSONObject createManifest(QuotesBarSource source, long[] times) {
		int size = times.length;
		JSONObject manifest = new JSONObject();
		manifest.put("format", FORMAT);
		manifest.put("kind", KIND);
		manifest.put("name", getDatasetName(series));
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
