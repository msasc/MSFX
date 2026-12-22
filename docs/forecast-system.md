# The forecast system: what we are building and how it works

A living document of what is known so far about the forecast system of plan
4.4: its purpose, the chain from Java to Python and back, the data, the
model, the training, the results and what they taught us. It is written for
a reader who knows the basics of neural networks (a network trained by
backpropagation, like the classic MNIST exercise) and wants to understand
this one. The decisions are recorded in the ADRs it links; the plan and its
next steps in [project-plan.md](project-plan.md), section 4.4.

## 1. The purpose

**A system that forecasts a curve from its own points** (ADR
[0032](adr/0032-forecast-of-a-curve-from-its-points.md)). The curve can be
the trend spine, a moving average or any other curve computed on the chart
data. The model sees the points of the curve as they were known at a bar
*t*, and forecasts the final curve: the values still provisional at *t* and
the bars after it. One series in, the same series out: no prices, no band.

The first scenario, fixed in code on both sides until the whole chain works:
EURUSD H01 of the test server, the trend spine of 377 bars, a context of 754
bars (twice the width) and a horizon of 94 bars (a quarter of it).

## 2. The chain

| Step | Where | What | State |
|---|---|---|---|
| 1. Export | Java, TRX > Training > Export the training data | the whole series and the curve, final and as known at each bar, to `datasets\curves` of the root of the training data | done |
| 2. Reading | Python, `msfx.data.curves`, `msfx.forecast.sets` | maps the files, checks them, gives the valid positions, cuts the sets | done |
| 3. Training | Python, `msfx.forecast.train`, launched from TRX > Training > Train a model | baselines, model, training, metrics, ONNX export | done, to improve |
| 4. Forecast on the chart | Java, ONNX Runtime, the chart's Tools > Forecast... | a click sets *t*, the forecast is drawn over the final curve, the periods of the training shaded | done |

Java owns the data and draws; Python only trains (ADR
[0001](adr/0001-java-and-python-modules.md)). The trained model comes back
as an ONNX file, run in Java without Python.

### Where it lives in the code (ADR [0033](adr/0033-organization-of-the-training-code.md))

The forecast is the first of several training **schemes** to come (tests of
it, reinforcement learning to trade, a portfolio). The Python code is
organized for them:

| Package | What |
|---|---|
| `msfx.launcher`, `msfx.schemes` | the commands TRX runs (ADR [0036](adr/0036-training-launched-from-trx.md)), and the closed list of the schemes by the kind of dataset they train on |
| `msfx.common` | what every scheme uses: the folders under the root of the training data, the run folder and its report, the ONNX export and its check, the progress told to TRX and the stop |
| `msfx.data` | one reader per kind of dataset: `curves` maps and checks a dataset of a curve; `manifests` reads the manifest of any kind |
| `msfx.forecast` | this scheme: `config`, `sets`, `baselines`, `model`, `schedule`, `train`, and `scheme`, what TRX launches |

The root of the training data (`F:\TRX_TRAIN` on this machine) is never
written in the code: TRX finds it in its class path and passes it to Python,
and the commands run by hand take `--root`.

A **run** is one training, leaving a folder in `runs\forecast` of the root;
an **experiment** is a set of runs varied and compared; a **model** is the
ONNX file and contract a run leaves, which Java, and later other schemes,
use.

## 3. The data

### The provisional values: why "as known at t" matters

The trend spine is centered: its value at a bar is a weighted average of the
188 bars before and the 188 after. At the last bar of a chart the bars after
do not exist yet, so the window is cut and the last 188 values are
**provisional**: they change as new bars come. A model that learned from the
final values of those bars would be looking at the future. So the dataset
keeps, for every bar *t*, the values of the curve **as they were known at
*t***, and the model is only given those.

### The dataset (ADR [0031](adr/0031-training-datasets.md))

A folder per export, never rewritten, `datasets\curves\EURUSD-H01-W377` in
the root of the training data:

| File | Content |
|---|---|
| `time.npy` | the start of each bar, UTC milliseconds; 147,487 bars without the empty slots |
| `bars.npy` | open, high, low, close |
| `spine.npy` | the final spine and σ, computed over the whole series |
| `prov_spine.npy` | at row *t*, the spine of bars *t*-187 to *t* as known at *t* |
| `prov_sigma.npy` | at row *t*, σ of bars *t*-375 to *t* as known at *t* |
| `manifest.json` | its kind (`curves`), how it was built, the files, what is final at *t*, the calendar cut |

Everything is computed by the chart's own `TrendSpine` in Java, so the model
and the chart see the same numbers. The export checks at every bar that the
values known at *t* equal the final ones where they must (spine at *t*-188,
σ at *t*-376), and the Python tests recompute the spine from its definition
and match Java to 1e-9. The export takes about 5 seconds. The prices and σ are kept
in the dataset, though the curve forecaster does not use them.

### The calendar cut

The bars are divided by date, never at random, because consecutive sets
share almost all their bars: mixed at random, the model would be tested on
near copies of what it learned.

| Period | Dates | Use |
|---|---|---|
| Training | to 2018 | the model learns from it |
| Validation | 2019 to 2021 | chooses when to stop and which version to keep |
| Test | from 2022 | measured once, at the end: the honest result |

A set whose target would use bars of the next period is dropped: a gap of
282 bars at each boundary (188 provisional + 94 horizon). Valid positions:
96,704 in training, 18,433 in validation, 30,563 in test.

Later, out of the first scenario: once the setup is decided, the final model
is trained on all the data; walk-forward validation (several cuts in
sequence) will show how fast a model ages; in production, a model in use and
a candidate retrained with new data, promoted when it does at least as well.

## 4. One example, a set

A set is a position *t*, an hour of the history (`forecast.sets.cut`):

- **Input**, `curve_known`: the curve of the 754 bars up to *t* as known at
  *t*: final up to *t*-188, provisional after.
- **Target**: the final curve of 282 bars, from *t*-187 to *t*+94: the 188
  provisional values corrected, and the 94 to come.

The three parameters: **w**, the width of the spine (377); **C**, the context,
the bars the model sees (754); **H**, the horizon, the bars forecast after
*t* (94).

## 5. The baselines (`msfx.forecast.baselines`)

Two forecasts without learning, to know whether the model adds anything:

- **B0**: the provisional curve as it is, then its last value held flat.
- **B1**: the provisional curve, then the slope of its last 10 values
  extended.

**Skill = 1 - error of the model / error of B0**, measured at each of the
282 target bars: 0 is as good as B0, positive is better, negative worse.

## 6. The model (`msfx.forecast.model.CurveForecaster`)

The same four steps as any network trained by backpropagation: forward,
loss, backward, update. What differs from an MNIST classifier: it predicts
numbers (regression, 282 of them), and its input is a sequence in time, read
by 1D convolutions.

**Normalization, inside the model.** The curve becomes the log of each value
relative to its value at *t*, divided by the **scale** of the set: the mean
absolute change of the log of the curve from one bar to the next over the
context. A move of 1 is one typical bar of that curve, in a calm year or a
volatile one, at any price level.

**The layers:**

| Layer | Shape per set | Weights |
|---|---|---|
| input | 1 channel x 754 bars | |
| 5 convolutions, kernel 7, stride 2, GELU | 32 x 377, 64 x 189, 64 x 95, 64 x 48, 64 x 24 | about 101,000 |
| flatten | 1,536 | |
| dense, GELU | 128 | 196,736 |
| output, started at zero | 282 corrections | 36,378 |

- A **1D convolution** is a small filter (7 weights per channel) that slides
  along the sequence and detects a local pattern wherever it occurs; each
  layer has several filters (channels). **Stride 2** halves the length at each
  layer, so deeper layers see longer stretches.
- **GELU** is the activation, a smooth ReLU, the role the sigmoid plays in a
  first network.
- **Corrections to B0.** The network outputs corrections, added to B0 in
  normalized units; the output layer starts at zero, so the untrained model
  is B0 exactly, and training only learns the differences.
- The result is converted back to prices **inside** the model, so the ONNX
  file takes the raw curve and returns prices: Java needs nothing around it.

## 7. The training (`msfx.forecast.train`)

- **Loss**: the squared error of each target bar, divided by B0's squared
  error at that bar, averaged: one minus the skill, so the far bars, with
  larger errors, do not dominate. B0's error is floored at a tenth of its
  mean: at the oldest target bars B0 is almost exact, and dividing by almost
  zero would make those bars dominate.
- **Batches** of 256 positions drawn at random; an epoch is a pass over all
  the training positions, about 380 batches.
- **Backward**: `loss.backward()` is backpropagation, done automatically by
  PyTorch through every operation of the forward pass.
- **AdamW**: keeps a running average of each weight's gradient (momentum),
  gives each weight its own step size, and pulls the weights slightly towards
  zero (weight decay). The learning rate starts at 0.001 and decreases along
  a cosine.
- **Validation** four times per epoch on the validation period; the best
  version is kept, and training stops after 12 validations without
  improvement.
- **Run folder** in `runs\forecast` of the root, named after the moment, the
  dataset and the seed: settings, log, history, metrics bar by bar,
  `skill.png`, the weights, `model.onnx` and `model.json`, its contract,
  which stands alone: the series, the curve, input `curve_known` and output
  `forecast`, the periods of the dataset, the skill, and three test positions
  with their forecasts for Java to check. ONNX Runtime is run on 256 test
  sets and compared with PyTorch before the run ends.

On the GPU a run takes under a minute.

### Launched from TRX (ADR [0036](adr/0036-training-launched-from-trx.md))

Training > Train a model lists the datasets, proposes the settings of the
scheme for the one chosen (context 2w, horizon w/4, the rest the defaults),
validates them in Python, and opens the run in an execution view: the report
of the run in its console, and a bar of the training batches done.

- **The bar is the latest end.** The training stops when the validation has
  not improved in 12 validations, so its end is not known: the total is the
  batch where it would stop if the validation did not improve any more,
  revised at each validation. An improvement pushes the end further and the
  bar goes back; at the stop the total is exact.
- **Stop** ends the training at its next batch; the best version validated is
  measured and exported as at a normal end.
- Two runs at a time share the GPU; a third waits for a free place.

### On the chart (ADR [0037](adr/0037-forecast-on-the-chart.md))

The chart of a series lists the models trained on it, of the same server,
instrument and time frame: Tools > Forecast... in its menu. A click on a bar
*t* runs the model with ONNX Runtime in Java, without Python, and draws:

- the context, the 754 bars the model sees, lightly shaded, and a line at *t*;
- the curve the model was given, as known at *t*, dashed: computed by the
  chart's own trend spine on the bars up to *t*, the same values as the
  dataset, so the model sees on the chart what it was trained on;
- the final curve of the bars forecast, faint, to compare;
- the forecast, from *t*-187 to *t*+94; at the last bars it goes into the
  empty space after the last bar, where the chart can now be panned.

The periods of the training are shaded with their names: a forecast in the
training period proves nothing, the model learned those bars; only the test
period is honest. A check runs the whole chain: for the test positions of
the contract, Java computes the curve from QUOTES and finds the forecasts of
Python to 1e-7.

## 8. Results so far

| Skill against B0, test | Spine + σ from prices (first run) | Curve only (current) | B1 slope |
|---|---|---|---|
| at *t* | +0.23 | +0.20 | 0 |
| *t*+47 | +0.16 | +0.18 | +0.15 |
| *t*+94 | +0.09 | +0.11 | +0.13 |
| provisional part | +0.58 | +0.35 | 0 |
| future part | +0.16 | +0.17 | +0.12 |

- The future is forecast as well from the curve alone as with the prices.
- The prices helped the provisional part: the last bars, which will still
  pull the curve, are only fully visible in them.
- B1 is a fair competitor at the far end: beyond about *t*+60 it beats the
  model.

## 9. Lessons

- **Overfitting.** The training error keeps falling while the validation
  peaks early (at half an epoch) and then declines: the network memorizes
  the training history. The 96,000 positions overlap almost entirely and hold
  only a few thousand different situations, while the model has 334,000
  weights. The validation period detects it, and the best version is kept,
  so the test result is honest; reducing it is the next work: dropout, a
  smaller dense layer, more instruments.
- **One run is not a measure.** Two runs of the same code and seed gave
  +0.35 and +0.52 on the provisional part (+0.17 and +0.18 on the future):
  some operations of the GPU add in a varying order, and tiny differences
  lead to a different training. A change is judged on several runs, or with
  the deterministic operations of PyTorch, never on one run against another.
- **What the model is given decides what it can learn**, and it must match
  the purpose: a forecaster of curves sees only curves.
- **A skill relative to a near-perfect baseline explodes** where the baseline
  is near perfect; the loss needs a floor, and the picture is cut at -1. The
  summary of the provisional part is still a plain mean of that skill: in the
  first runs from TRX (2026-12-22), seed 0 gave -1.70 there on test while
  seed 1 gave +0.24, both near +0.17 to +0.20 on the future part. That
  summary needs the floor too, or another measure.
- **The chain is checked at every joint**: the export against itself, Python
  against an independent implementation, ONNX against PyTorch.

## 10. Next

- Improve the training, each change measured on validation, with several
  runs launched from TRX: dropout and a smaller dense layer, B1 as the base
  of the corrections, the other instruments of the test server.
- Look at forecasts on the chart, in the test period above all, and decide
  the refinements; later, forecasts along a range of bars and several models
  at a time.
- Open: whether to test neighbouring widths (144, 377), the rebuild of the
  daily bars from H01.
