# 0037. The forecast on the chart, models back from Python as ONNX

- Date: 2026-12-22
- Status: Accepted; contracts of format 3, the curve of any indicator of the
  chart, see the note of 2026-12-23 at the end; amended by
  [0043](0043-models-on-any-series.md): every model on any series, the periods
  of the training not shaded

## Context

Step 4 of the chain of plan 4.4: the models trained in Python (ADR 0032,
0036) must be looked at on the chart, to see what they forecast and start the
refinements. How the trained models come back from Python was an open
question, ONNX recommended. The chart belongs to the library; the models, the
runs and their files to TRX.

## Decision

**Models come back as ONNX files, run in Java with ONNX Runtime**, on the
CPU, the same version as the Python module (1.32.0), whose jar is installed in
`java/lib/onnxruntime`, out of Git like JavaFX. The Python export already
checks the file against PyTorch with ONNX Runtime; the contract of the model,
`model.json`, now stands alone (format 2): the series (server, instrument,
time frame), the curve and its period, context, tail and horizon, the periods
of the dataset with their first and last bar, the skill on validation and
test, and three check samples, test positions with the forecasts of ONNX
Runtime.

**The chart forecasts through narrow interfaces** (`lib.ui.chart.forecast`):
`ForecastModels` lists the models of the series of a chart and opens one;
`Forecaster` runs it on a batch of curves. The application gives the chart
its models; TRX implements them with `ModelCatalog` (the runs of the forecast
scheme in the root of the training data, contracts of format 2 of the same
server, instrument and time frame, the newest first, a session per model kept
for every chart) and `OnnxForecaster`. The library never sees ONNX or the
folders.

**The forecast at a bar chosen with a click.** Tools > Forecast... in the menu
of the chart lists the models, with their context and horizon, the dates of
their periods and their test skill, and installs a forecast layer, one at a
time; its tool waits for clicks, a press and release without moving, while a
drag still pans; Esc ends the tool and the forecast stays. At the bar t the
chart computes the curve as known at t with its own indicator, on the bars up
to t (`Indicator.computeKnownAt`, also used by the export, identical to the
byte), runs the model, and draws:

- the periods of the training shaded across the pane, each in the color of
  its role with its name (training, validation, test), if chosen in the
  dialog: at a glance, the bars the model learned;
- the context lightly shaded, and a line at t;
- the curve the model was given, dashed;
- the final curve of the bars forecast, faint, to compare;
- the forecast, from t - tail + 1 to t + horizon.

A bar too close to the start for the context says so in the hint of the
toolbar. The computation is apart from JavaFX (`Forecast`), so a check runs
the whole chain: Java computes the curve of the check samples from QUOTES,
runs the model and finds the forecasts of Python, to the rounding of float32.

**The pan goes into the future** (amends ADR 0021). The space at the right of
the plot band becomes the minimum: a drag to the left goes past the last bar,
opening empty space, until the last bar reaches the left edge of the band. A
forecast at a bar near the end goes into that space, on the next slots of the
time frame one by one, so their dates are approximate across weekends and
nights. The scroll bar keeps the series as its range and stays at the end in
that space. A zoom without empty space after the last bar opens none, and a
resize keeps the last bar where it was from the right edge.

## Alternatives considered

- **Files of forecasts written by Python** for fixed ranges: no forecast at an
  arbitrary bar, and a file per range.
- **Python as a service** called by the chart: a process to keep alive, and
  Python at run time, against ADR 0001.
- **Everything in TRX**, the chart opened to the application (public layers,
  menu entries and tools from outside): an extension point against the closed
  design of the library. The forecast of a curve is a notion of the chart; the
  training stays in TRX.
- **Models of the same instrument from any server**: each provider builds its
  bars differently; a model is shown only on its own series.
- **The period of t written in the hint** instead of the shading: works at any
  zoom, but the shading shows at a glance how much of the history the model
  learned.
- **The scroll bar over the future space too**: it would mix data and empty
  space, with a thumb that changes with the zoom.

## Consequences

- `ChartView` takes the models of its series (`ForecastModels.none()`
  without any); `ChartPane` has tools (pan, ruler, forecast) with one hint.
- Contracts of format 1 are not listed: the runs are trained again, about
  20 seconds each.
- The first model opened takes a couple of seconds, loading ONNX Runtime, on
  the JavaFX thread.
- Later: forecasts along a range of bars, several forecasts at a time to
  compare models, the end of the series with real sessions.

## Note, 2026-12-23: the curve of any indicator, contracts of format 3

- The contract names the curve by the kind of its indicator in the closed
  list of the chart (`IndicatorKind`, like `TREND_SPINE` or `SMA`) and its
  period, and adds the factors of the context and the horizon ([0036](0036-training-launched-from-trx.md));
  `ModelCatalog` lists only contracts of format 3 and creates the curve of any
  kind the chart knows, without the band (`TrainingCurves`).
- A curve that looks only back, like the moving average, has no provisional
  bars: the model is given the final curve up to t and its forecast starts at
  t + 1; the dialog shows a dash for its skill over the provisional bars.
- Contracts of format 2 are no longer listed: their datasets are of format 1
  ([0031](0031-training-datasets.md)), exported and trained again.

## Note, 2026-12-24: the closes in, a range out

- A forecaster receives a `ForecastInput` (the curve as known at t, the
  closes and the time of the bar t) and returns `ForecastValues` (the line,
  and its low and high ends if the model has them), drawn as a shaded area
  that takes part in the fit of the price scale.
- `ModelCatalog` lists the models of both schemes, each with its own format of
  contract: 3 for `forecast`, 1 for `averages`
  ([0039](0039-forecast-of-an-average-from-the-closes.md)).
- The dialog adds the test skill against the price held, and the coverage and
  the gain of the range, with a dash for what a model does not have.

Later the same day the scheme `forecast` was removed
([0041](0041-no-training-of-the-trend-spine.md)): the catalog lists only the
models of `averages`, a model is given the closes and the time, and the forecast
always starts at *t* + 1, without provisional bars.
