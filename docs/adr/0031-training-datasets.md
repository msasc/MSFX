# 0031. Training datasets: whole series in NumPy files, cut by Python

- Date: 2026-12-20
- Status: Accepted; the datasets of a curve moved to `datasets\curves` and
  their reading split between `data.curves` and `forecast.sets` by
  [0033](0033-organization-of-the-training-code.md); format 2, the curve of
  any indicator of the chart chosen at the export and no σ, and the series
  chosen with a cut by shares of its bars, see the notes of 2026-12-23 at the
  end

## Context

The first training path (plan 4.4) forecasts the trend spine: the model sees
the bars up to a bar *t* and the spine as it was known at *t*, and its target
is the final spine and its deviation σ from half a window before *t* to a
horizon after it. Java owns the data, the bars in `QUOTES` and the indicators,
and Python trains ([0001](0001-java-and-python-modules.md)). The format of the
exchange was an open question. The first scenario is fixed by the author:
EURUSD H01 of the test server, a spine of 377 bars with a band of 2σ, a
context of 754 bars and a horizon of 94. Later tests will vary the width, the
context, the horizon and the instrument, and the training sets of one export
overlap almost entirely: set *t* and set *t*+1 share all but one bar.

## Decision

- **A dataset is a folder of files** under `F:\TRX_TRAIN\datasets`, named
  after the instrument, the time frame and the width (`EURUSD-H01-W377`),
  **never rewritten**: a run names its dataset and can always be repeated. To
  export again, the folder is removed by hand.
- **The whole series, not the sets.** Bar *i* is row *i* of every array: the
  times (`time.npy`, int64 UTC milliseconds), the prices (`bars.npy`, float64
  open, high, low, close), the final spine and σ (`spine.npy`, float64), and
  the values as known at each bar (`prov_spine.npy`, `prov_sigma.npy`). A set
  is a position *t*: Python cuts the context and the target from the mapped
  files, and the context and the horizon are settings of each run, so other
  contexts and horizons need no new export.
- **The bars without the empty slots**, one after another, as the indicators
  compute them ([0023](0023-chart-indicators.md)); the jump across a weekend
  stays in the data.
- **Java computes every value**, with the same `TrendSpine` as the chart:
  the final values over the whole series, and at each bar *t* the values as
  known at *t*, on the bars up to *t*. Only the last half window of the spine
  (188 bars) and the last window of σ (376, since σ needs the fits of its own
  window) differ from the final ones at *t*; earlier values are final, so the
  provisional files hold only those tails, in float32 (330 MB for EURUSD
  H01). The export checks, at every bar, that the values known at *t* of bars
  *t*-188 (spine) and *t*-376 (σ) equal the final ones, which proves the
  window computed is enough.
- **NumPy format**, written by `util.NumPy` without libraries: a short header
  and the raw elements, little-endian, aligned to 64 bytes so Python maps the
  files instead of reading them.
- **A JSON manifest** says how the dataset was built: the series, the
  indicator and its parameters, the files with their types and shapes, the
  bars whose final values have their whole window, what is final at *t*, and
  the **calendar cut**: training to 2018, validation 2019 to 2021, test from
  2022, by the date of the bar, with the index of the first bar of each
  period. A set whose target reaches the next period is dropped by the run.
- **The first scenario is fixed in constants** of the export task
  (`app.trx.training.TaskExportTrainingData`), launched from the Training
  folder of the TRX menu; the action will offer the choices of the export when
  the rules to vary it are set.

## Alternatives considered

- **The sets written by Java**, one row per position with its context and
  target: hundreds of times the data, since consecutive sets overlap, and an
  export per context and horizon.
- **The spine computed again in Python**: a second implementation that must
  match the chart, where the forecast is drawn; one implementation keeps the
  training and the chart identical.
- **Only the final spine exported**, the values known at *t* left out: the
  final values of the last half window use bars after *t*, so a model fed
  with them would see the future.
- **CSV or Parquet**: CSV is large and slow to parse; Parquet needs a library
  in Java for no gain over raw arrays that Python maps.
- **The provisional values in float64**: twice the size, for a precision the
  model does not use; the prices and the final values keep float64.
- **A dataset rewritten in place**: runs could no longer be repeated from the
  dataset they name.

## Consequences

- A training run reads any context and horizon from one export; a new width,
  instrument or time frame is a new export, a new folder.
- The export of EURUSD H01 (147,487 bars) takes a few seconds, the values
  known at each bar computed in parallel.
- How the trained models come back to Java stays open until step 4 of the
  plan (ONNX recommended); the evaluation settings, the final training on all
  the data, walk-forward validation and the versions of the models in
  production are later steps.

## Note, 2026-12-23: the curve chosen at the export, format 2

- **The curve is chosen at the export**: a kind of indicator of the chart,
  from its closed list (`IndicatorKind`: the trend spine or the simple moving
  average for now), and its period, in a dialog before the export
  (`app.trx.training.ExportDialog`). The series and the calendar cut stay
  fixed in the task until a second instrument comes.
- **The name tells the server and the curve**: `TD-EURUSD-H01-TS377`,
  `TD-EURUSD-H01-SMA377`, since the models are foreseen per instrument and
  server (plan 4.4).
- **σ is dropped.** Since [0032](0032-forecast-of-a-curve-from-its-points.md)
  the forecast uses the curve alone, and σ as known at each bar was two thirds
  of the dataset (211 of 325 MB) with nothing reading it. A scheme that needs
  the band will export it, as its own kind or a later format, when its work
  starts ([0033](0033-organization-of-the-training-code.md)).
- **The files of format 2**: `time.npy`, `bars.npy`, `curve.npy` (the final
  curve, float64, NaN where the indicator has no value yet), and
  `prov_curve.npy` only when the indicator has provisional bars. The moving
  average looks only back: its value at *t* is already final, so its dataset
  has no provisional file, and its forecast starts at *t*+1. The manifest
  tells the kind, the period, the provisional bars and the bars back and
  ahead of the indicator, and the first and last bars whose final curve has
  its whole window.
- **The check of the export** compares the value known at *t* of bar
  *t* - tail with the final one, up to a relative 1e-12: the running sum of
  the moving average, summed from the first bar of the series for the final
  curve and from its window for the known one, differs in the last bits. The
  trend spine stays exactly equal. Python checks the oldest provisional value
  in units of the mean change of the curve per bar (at most one; 0.17 for the
  spine of 377).
- The trend spine of 377 bars is now 118 MB, the moving average 7 MB. The
  datasets of format 1 must be exported again.

## Note, 2026-12-23: the series chosen, the cut by shares of its bars

- **The series is chosen** in the dialog of the generation, server,
  instrument and time frame, linked as in the chart's chooser
  (`app.trx.chart.SeriesFields`, shared by both), before the curve and its
  period. Only the time frames of minutes and hours are offered: the daily
  bars of the test server are UTC days with a short bar every Sunday, waiting
  for their rebuild from the hourly bars, and the weekly ones come after.
- **The cut is by shares of the bars of each series**, the author's decision:
  70 % for training, 15 % for validation, the rest for test, each boundary
  moved back to the first bar of its UTC day so a period never splits a day.
  The manifest keeps the dates and the first bar of each period, and tells
  the rule. Every series gets a balanced training, the indexes of the test
  server (from 2013) as much as the pairs (from 2003).
- **Considered and not chosen**: the same dates for every series, today's
  (training to 2018, validation to 2021) or moved for the shortest history
  (training to 2021, validation to 2023). They keep the test years equal
  across instruments; with the shares, EURUSD H01 is tested from 2023-05 and
  SP500 M30 from 2025-02.
- **Consequences to keep in sight**: a skill compared across instruments mixes
  the instrument with the market of its test years; and when models of
  several instruments are combined, as the portfolio plan foresees, one
  instrument may have trained on the years another is tested on (correlated
  markets leak), and the test of the combination can only start after every
  model's validation. The plan's earlier "same calendar cut for every
  instrument" is superseded for now; the question comes back with the
  combination of models.
- **Renamed**: the export of the training data is now the generation of the
  forecast training data (Training > Generate forecast training data;
  `ActionGenerateForecastData`, `TaskGenerateForecastData`,
  `ForecastDataDialog`): the data of the forecast scheme, each scheme with
  its own generation ([0033](0033-organization-of-the-training-code.md)).
  "Export" above is kept as history.
- No guard yet for a dataset too large for one Java array or the heap (M05
  with a long period), nor for a series with a period without bars: the
  author's decision, to come back if a case shows it.

## Note, 2026-12-24: the averages, datasets of a kind of their own

- The averages that look only back (SMA, EMA, WMA, LSMA, with their
  smoothing) are generated as datasets of kind `averages`, format 1, in
  `datasets\averages`, for the scheme of
  [0039](0039-forecast-of-an-average-from-the-closes.md). They add
  `weights.npy`, the weight of each close of the window, the bar itself first,
  and the smoothing in the manifest and in the name (`TD-EURUSD-H01-WMA55S5`).
- The kind `curves` is now that of the trend spine. The datasets of the moving
  average made before stay valid.
- The generation checks at every bar that the weights and the closes give the
  curve. The tolerance depends on the kind: the running sums of the WMA and
  the LSMA drift by rounding (3e-11 at 147,000 bars), and the EMA has weights
  only over its window.
- **Replaced the same day by one dataset of prices per series**, kind
  `prices`, the average given with the training:
  [0040](0040-one-dataset-of-prices.md). The kind `averages` is no longer
  generated or read.

## Note, 2026-12-24: only prices

The datasets of kind `curves`, those of the trend spine, are no longer
generated or read ([0041](0041-no-training-of-the-trend-spine.md)). What is
left of this decision: a folder per series never rewritten, NumPy files and a
manifest, and the calendar cut by shares.
