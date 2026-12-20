# 0031. Training datasets: whole series in NumPy files, cut by Python

- Date: 2026-12-20
- Status: Accepted; the datasets of a curve moved to `datasets\curves` and
  their reading split between `data.curves` and `forecast.sets` by
  [0033](0033-organization-of-the-training-code.md)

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
