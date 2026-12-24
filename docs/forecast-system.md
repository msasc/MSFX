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

**Since 2026-12-24 there are two schemes.** Sections 3 to 9 describe the first
one, `forecast`, that now serves the trend spine. The averages that look only
back (SMA, EMA, WMA, LSMA) have their own, `averages`, forecast from the
closes: section 11.

The first scenario: EURUSD H01 of the test server, the trend spine of 377
bars, and since 2026-12-23 the simple moving average of 377 too. **The width
of the curve is the main parameter**: the context and the horizon are factors
of it, 4 and 1.5, so 1508 and 566 bars (rounded half up). Until 2026-12-22
they were twice the width and a quarter of it, 754 and 94 bars.

## 2. The chain

| Step | Where | What | State |
|---|---|---|---|
| 1. Generation | Java, TRX > Training > Generate forecast training data | the whole series chosen: its prices, for the averages, to `datasets\prices` of the root of the training data, or with the trend spine, final and as known at each bar, to `datasets\curves` | done |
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
| `msfx.common` | what every scheme uses: the folders under the root of the training data, the run folder and its report, the schedule of a training, the ONNX export and its check, the progress told to TRX and the stop |
| `msfx.data` | one reader per kind of dataset: `curves` maps and checks a dataset of a curve, `prices` one of the prices of a series; `manifests` reads the manifest of any kind |
| `msfx.forecast` | the scheme of the curves: `config`, `sets`, `baselines`, `model`, `train`, and `scheme`, what TRX launches |
| `msfx.averages` | the scheme of the averages (section 11): `average` (the average of a run, its weights given by TRX), `config`, `sets`, `batches`, `model`, `measures`, `train`, `scheme` |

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

The moving average looks only back: its value at a bar is the mean of the
closes of the 377 bars up to it, final at once. It has no provisional bars,
and its forecast starts at *t*+1. It pays for it with a lag: its value at a
bar describes the prices about half a window earlier, so forecasting it 566
bars ahead is close to forecasting the spine about 378 bars ahead.

### The dataset (ADR [0031](adr/0031-training-datasets.md))

A folder per generation, never rewritten, in `datasets\curves` of the root
of the training data, named after the server, the series and the curve:
`TD-EURUSD-H01-TS377`, `TD-SP500-M30-TS377`. TRX > Training > Generate
forecast training data asks first for the series (server, instrument and time
frame, of minutes or hours for now) and the content: the trend spine with its
period, described here, or the prices alone, for the averages (section 11).
Until 2026-12-24 the simple moving average was generated this way too
(`TD-EURUSD-H01-SMA377`); its numbers below come from those datasets.

| File | Content |
|---|---|
| `time.npy` | the start of each bar, UTC milliseconds; 147,487 bars without the empty slots |
| `bars.npy` | open, high, low, close |
| `curve.npy` | the final curve, computed over the whole series |
| `prov_curve.npy` | only with provisional bars: at row *t*, the curve of bars *t*-187 to *t* as known at *t* |
| `manifest.json` | its kind (`curves`), how it was built (the indicator, its period, its provisional bars), the files, what is final at *t*, the calendar cut |

Everything is computed by the chart's own indicator in Java, so the model and
the chart see the same numbers. The generation checks at every bar that the
value known at *t* of bar *t*-188 (*t* for the moving average) equals the
final one, and the Python tests recompute both curves from their definitions
and match Java to 1e-9. It takes a couple of seconds on H01: 118 MB for the
spine, 7 MB for the moving average. Until 2026-12-22 the dataset also held σ,
the deviation around the spine, as known at each bar: two thirds of its size,
and nothing used it since the forecaster sees only the curve.

### The calendar cut

The bars are divided in time, never at random, because consecutive sets
share almost all their bars: mixed at random, the model would be tested on
near copies of what it learned. Each series is cut by **shares of its own
bars**, each boundary at the start of a day:

| Period | Share | EURUSD H01 | SP500 M30 | Use |
|---|---|---|---|---|
| Training | 70 % | 2003-05 to 2019-11 | 2013-10 to 2023-05 | the model learns from it |
| Validation | 15 % | 2019-11 to 2023-05 | 2023-05 to 2025-02 | chooses when to stop and which version to keep |
| Test | 15 % | from 2023-05 | from 2025-02 | measured once, at the end: the honest result |

Every series gets a balanced training, whatever its history. The price: the
instruments are tested on different years, so a skill compared across them
also compares their markets; and if models of several instruments are ever
combined, one may have trained on the years another is tested on. Until
2026-12-22 the cut was the same dates for all (training to 2018, validation
2019 to 2021, test from 2022).

A set whose target would use bars of the next period is dropped: its last
target bar, *t*+566, needs the 188 bars after it to be final, a gap of 754
bars at each boundary for the spine, 566 for the moving average. Valid
positions of the spine of EURUSD H01: 100,784 in training, 21,370 in
validation, 21,376 in test.

Later, out of the first scenario: once the setup is decided, the final model
is trained on all the data; walk-forward validation (several cuts in
sequence) will show how fast a model ages; in production, a model in use and
a candidate retrained with new data, promoted when it does at least as well.

## 4. One example, a set

A set is a position *t*, an hour of the history (`forecast.sets.cut`):

- **Input**, `curve_known`: the curve of the 1508 bars up to *t* as known at
  *t*: final up to *t*-188, provisional after.
- **Target**: the final curve of 754 bars, from *t*-187 to *t*+566: the 188
  provisional values corrected, and the 566 to come. For the moving average,
  566 bars, from *t*+1.

The three parameters: **w**, the width of the curve (377), the main one;
**C**, the context, the bars the model sees, 4w (1508); **H**, the horizon,
the bars forecast after *t*, 1.5w (566). The factors are the settings of a
run.

## 5. The baselines (`msfx.forecast.baselines`)

Two forecasts without learning, to know whether the model adds anything:

- **B0**: the provisional curve as it is, then its last value held flat.
- **B1**: the provisional curve, then the slope of its last 10 values
  extended.

**Skill = 1 - error of the model / error of B0**, measured at each of the
754 target bars: 0 is as good as B0, positive is better, negative worse. The
summary gives it at *t*, at a quarter, a half, three quarters and the whole
of the horizon (*t*+142, 283, 425, 566), and its mean over each part.

## 6. The model (`msfx.forecast.model.CurveForecaster`)

The same four steps as any network trained by backpropagation: forward,
loss, backward, update. What differs from an MNIST classifier: it predicts
numbers (regression, 754 of them), and its input is a sequence in time, read
by 1D convolutions.

**Normalization, inside the model.** The curve becomes the log of each value
relative to its value at *t*, divided by the **scale** of the set: the mean
absolute change of the log of the curve from one bar to the next over the
context. A move of 1 is one typical bar of that curve, in a calm year or a
volatile one, at any price level.

**The layers:**

| Layer | Shape per set | Weights |
|---|---|---|
| input | 1 channel x 1508 bars | |
| 5 convolutions, kernel 7, stride 2, GELU | 32 x 754, 64 x 377, 64 x 189, 64 x 95, 64 x 48 | 100,864 |
| flatten | 3,072 | |
| dense, GELU | 128 | 393,344 |
| output, started at zero | 754 corrections (566 for the moving average) | 97,266 |

591,474 weights in all (567,222 for the moving average); 334,000 with the
context of 754 and the horizon of 94.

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
  the training positions, about 373 batches.
- **Backward**: `loss.backward()` is backpropagation, done automatically by
  PyTorch through every operation of the forward pass.
- **AdamW**: keeps a running average of each weight's gradient (momentum),
  gives each weight its own step size, and pulls the weights slightly towards
  zero (weight decay). The learning rate starts at 0.001 and decreases along
  a cosine.
- **Validation** four times per epoch on the validation period; the best
  version is kept, and training stops after 12 validations without
  improvement.
- **The final measure** of the best version, bar by bar, on the three
  periods: the training period tells what the model learned of the bars it
  saw, validation and test how it does on bars it never learned. Read
  together: near zero on training too, the model can not learn the task from
  its input; high on training and near zero on the others, it memorizes.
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
scheme for the one chosen (context factor 4, horizon factor 1.5, the rest the
defaults), validates them in Python, which turns the factors into bars with
the width of the curve, and opens the run in an execution view: the report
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

- the context, the 1508 bars the model sees, lightly shaded, and a line at
  *t*;
- the curve the model was given, as known at *t*, dashed: computed by the
  chart's own indicator on the bars up to *t*, the same values as the
  dataset, so the model sees on the chart what it was trained on;
- the final curve of the bars forecast, faint, to compare;
- the forecast, from *t*-187 to *t*+566 (from *t*+1 for the moving average);
  at the last bars it goes into the empty space after the last bar, where
  the chart can now be panned.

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

With the context of 1508 and the horizon of 566 (2026-12-23, seed 0, one run
each, test):

| Skill against B0, test | Trend spine | Moving average |
|---|---|---|
| at *t* | +0.08 | (no provisional bars) |
| *t*+142 | -0.04 | +0.71 |
| *t*+283 | -0.07 | +0.49 |
| *t*+425 | -0.10 | +0.27 |
| *t*+566 | -0.12 | +0.17 |
| future part | -0.06 (B1 -0.05) | +0.50 (B1 +0.31) |

- The moving average is forecast well, as its lag predicted: much of its
  last windows is already known at *t*.
- The spine at this horizon is worse than holding it flat, after the best
  version at half an epoch; its provisional part falls far below B0 in the
  plain mean (-147), where B0 is almost exact. The long horizon of the spine
  needs work before its forecasts mean anything.
- Other series, with the cut by shares (seed 0, test, skill after *t*): the
  spine of EURJPY H01 −0.01 (B1 −0.10), of SP500 M30 +0.02 (B1 −0.16). Near
  the curve held, as with EURUSD: so far the difficulty looks like the
  horizon, not the instrument; one run each, to be confirmed with several
  seeds.
- The three periods measured (EURUSD H01, seed 0, skill after *t*):

  | Curve | Training | Validation | Test |
  |---|---|---|---|
  | Trend spine 377 | +0.13 | −0.05 | −0.04 |
  | Moving average 377 | +0.62 | +0.49 | +0.49 |

  The spine model learns a little of the bars it saw (its best version is
  at a quarter of an epoch) and none of it carries to later years; the
  moving average learns and generalizes. The provisional part of the spine
  is far below B0 even on training (−19.5 in the plain mean).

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

## 10. Conclusions of 2026-12-23: which curve to forecast

Reached in conversation with the author after looking at forecasts on the
chart. What was built from it since is in section 11.

### Why a forecast far from the bars it trained on is expected

A forecast in the training period can be far from the final curve, as in the
author's picture of EURUSD H01 (a model of the spine of 610 with the factors
5 and 2: a context of 3,050 bars and a horizon of 1,220). The reasons:

- **The model barely trained on any single position.** The best version comes
  at a quarter to half an epoch: most training positions passed through the
  model once or never. Early stopping keeps it from memorizing, on purpose.
- **It learns an average reaction, not the history.** About 600,000 weights
  for about 100,000 overlapping futures; with a squared error the best answer
  is the mean path of similar past situations: smooth, carrying the trend
  on, fading the bounces whose timing varies.
- **The newest part of the spine is provisional** at t, so a fresh turn is
  barely visible in the input; the prices show it half a window earlier.
- **The end of the context is blurred** by the convolutions, which halve the
  length five times.
- **Far ahead is largely unknowable**: the curve at t + H averages prices
  weeks after t. Part of the gap is irreducible uncertainty.

Weighting the far bars more in the loss would not bring them closer: each
target bar has its own output, whose best answer is still the mean path; it
would spend capacity on the noise of the far bars and lower the skill on
validation and test. Today the loss divides each bar's squared error by the
error of B0 at that bar (floored at a tenth of its mean), so every bar counts
as skill against B0 and the far bars, with larger errors, weigh less.

Strategies listed, cheapest first: A, a shorter horizon; B, several seeds and
an ensemble; C, the last tail of the context at full resolution in a second
branch; D, the prices as extra input channels; E, a smooth output (a few
coefficients of a basis, or corrections to B1); F, a forecast of a range
(quantiles) instead of one path; G, more data for one model (instruments of
a family, time frames); H, longer training with more regularization, only
with C, D or E.

### The trend spine is not the curve to forecast

The spine is centered: its value at a bar is a Gaussian average of the 188
bars before it and the 188 after (period 377, deviation 63 bars; weights
1.00 at 0, 0.61 at 63, 0.13 at 126, 0.01 at 188). It has no lag, so it draws
the trend best in hindsight, but its last half window is provisional: at t
it lacks the bars after t and changes as they come. Feeding the model the
final values of those bars would leak up to 188 bars of future prices: great
results in training and test, useless at the right edge of the chart. The
dataset therefore gives the provisional values as known at t, which the
author found opaque ("the model should train using the original calculated
values of the curve, nothing else"). The author's conclusion: **the spine is
very good to read the chart, not useful for the forecast he intends.** It
stays as a reading tool.

### Causal curves

A causal curve uses only the bar and earlier ones: its value is final when
the bar closes, so the model gets exactly the line on the chart. The price is
lag, more lag for a smoother curve: the simple average lags (n − 1)/2 bars;
the exponential less at the same smoothness; the weighted (WMA) about
(n − 1)/3; the end of a linear regression (LSMA), Hull, zero-lag averages
and ALMA cut the lag at the cost of **overshoot**, going past the price at a
turn or a jump (the LSMA of 10 bars over a jump from 100 to 110 reaches about
111.8) and then coming back, which reads a trend that has already ended and
adds swings that are not in the prices.

| Period | SMA lag | WMA lag |
|---|---|---|
| 55 | 27 | 18 |
| 89 | 44 | 29 |
| 144 | 72 | 48 |
| 233 | 116 | 77 |

**The trap of a lagging curve**: its near future is partly decided by prices
already known (part of the +0.49 of the moving average is that). A third
baseline is needed, **B2, the price held**: each curve computed as if every
bar after t closed at the last price. A model that beats B0 but not B2 learns
only the lag; beating B2 is real foresight. B2 is the reference for causal
curves.

### The direction proposed: two causal curves and their waves

- **The curve**: a WMA, a little smoothed: a short second average on top
  (5 to 10 % of the period) recommended; Hull (overshoots) or a one-sided
  Gaussian as alternatives.
- **Two curves, short and long** (a ratio of about 2.5 to 3; on H01 with the
  author's Fibonacci periods, 55 and 144 or 89 and 233). Their **spread**,
  measured in the curve's own change per bar, tells the wave: **expansion**
  (the move accelerating), **compression** (losing strength, a pause or a
  turn), a **crossing** (the wave changed direction at the long scale). The
  forecast of interest is the path of the spread over the horizon.
- **The model**: both curves in, final up to t (the prices could be added
  without a leak, as a separate experiment); both curves out, two channels;
  the loss also on the spread's own error, since a difference of two
  forecasts adds their errors; the horizon a factor of the short period,
  likely half to one short period, set by the horizon tests.
- **Measures that serve trading**: besides the skill per bar against B2, the
  sign of the spread's change at the horizon (expanding or compressing), and
  how often a forecast crossing comes within a few bars of a real one.
- **For the reinforcement learning later**: the forecast spread, with its
  range (quantiles), as part of the state of the agent, whose reward is the
  profit less costs with the risk penalized: where the wave goes and how sure
  the model is, which raw prices do not give directly.

Steps, each on a go: (1) the WMA and its smoothed form as kinds of the
chart's indicators, looked at on the chart before any training; (2) datasets
of several curves, a new format, the generation asking for the kind and two
periods; (3) the forecast scheme for several curves: two channels, B2, the
spread in the loss, the skill per curve and of the spread, the measures of
the sign and the crossings; (4) the chart drawing both forecasts, later the
spread in a pane of its own (a second pane is a step of its own, ADR 0021);
(5) notes in ADR 0032 ("curves from their own points") and 0031.

**Done, 2026-12-23**, before step 1: the EMA (classic), the WMA and the
LSMA as indicators of the chart, beside the SMA, to look at how each fits the
bars (ADR 0023, note); on EURUSD H01 with a period of 55, the LSMA follows
the bars closest and overshoots at the turns, the WMA lags less than the SMA,
the EMA stays close to the SMA. They are not offered for the training yet.
The "smoothed form" is built too: a smoothing parameter of the four moving
averages, a WMA of their values (ADR 0023, note). On EURUSD H01, a WMA of
377 is already smooth (a smoothing of 13 only moves it 4 bars later); the
LSMA of 377 loses its wiggles with a smoothing of 21 or 38, at a lag of 7 or
12 bars. When a smoothed curve goes to the training, the smoothing becomes
part of the curve, as in a dataset named `WMA377S13`.

**Decided on 2026-12-24**: a single average first, from the closes, any of
the four with its smoothing (section 11). The two curves and their spread
wait for the author's look at it.

## 11. The forecast of an average (`msfx.averages`, ADR [0039](adr/0039-forecast-of-an-average-from-the-closes.md))

### The idea

An average that looks only back is a sum of closes, each times a fixed
weight. For a WMA of 55 smoothed by 5, forecast 7 bars ahead, most of the
closes in the sum are already known at *t*; only the last 7 are not. So the
forecast splits in two questions with very different answers:

| Part | What gives it | Learned? |
|---|---|---|
| **The line**: the closes known, and those to come held at the last one | arithmetic, with the weights of the average | no |
| **The range**: how far from the line the average may end | a small network, from the recent volatility, the hour and the day of the week | yes |
| **A correction of the line**: where the price goes | a small network, only if asked for and if it proves better than the line | none kept so far |

The range is where the average is expected 8 times out of 10. It widens with
the bars ahead and with the volatility, and changes with the hour and the day.

### One dataset of prices for every average (ADR [0040](adr/0040-one-dataset-of-prices.md))

The model sees the closes, and the average is the closes by its weights. So
the dataset holds only the prices, one per series: `TD-EURUSD-H01` in
`datasets\prices`, with `time.npy`, `bars.npy` and the manifest with the
calendar cut of section 3. It is generated once, and serves any average.

1. **Generate** (Training > Generate forecast training data): the series, and
   the content "Prices, for the averages".
2. **Train** (Training > Train a model): the dataset, then the average, its
   period and its smoothing. The bars back proposed follow the period.
3. TRX asks the library for the weights of that average, the same that the
   chart draws, and gives them to Python with the settings. Python has no
   formula of any average.
4. The run is named with the code of the average,
   `2026-12-24-153641-TD-EURJPY-H01-WMA55S5-s0`, and keeps its weights in
   `average.json`.

### What was measured before building it

- The price held already gives most of what can be known, and beat the model
  of the curve alone (SMA of 377 at 1.5 periods: +0.63 against +0.50).
- No model of the path of the price beat the price held: the gains on test
  went from −0.3 % to +0.2 %, noise. With a weak trend planted on purpose the
  same models did gain on training and validation, about 1.2 %, though on test
  only 0.4 %, not distinguishable from zero. So an effect that small could be
  there and not be seen.
- The size of the error can be learned.

### Results on the test period

With the settings proposed, the bars back 4 times the period and the horizon
1/16 of them, a quarter of the period (seed 0):

| Series and average | Bars back, horizon | Line against the average held | Bars in the range (80 % sought) | Gain of the range over a fixed one |
|---|---|---|---|---|
| EURUSD H01, WMA 55, 5 | 220, 14 | +0.89 | 80 % | +0.13 |
| EURJPY H01, WMA 55, 5 | 220, 14 | +0.88 | 80 % | +0.13 |
| SP500 M30, WMA 55, 5 | 220, 14 | +0.88 | 79 % | +0.16 |
| EURUSD H01, EMA 55 | 220, 14 | +0.78 | 80 % | +0.13 |
| EURUSD H01, WMA 377, 21 | 1508, 94 | +0.90 | 81 % | +0.11 |

The first version looked half a period ahead, with 513 bars back (more for a
longer window):

| Series and average | Line against the average held | Bars in the range (80 % sought) | Gain of the range over a fixed one |
|---|---|---|---|
| EURUSD H01, WMA 55, 5 | +0.77 | 80–81 % | +0.12 |
| EURJPY H01, WMA 55, 5 | +0.76 | 80 % | +0.11 |
| SP500 M30, WMA 55, 5 | +0.76 | 79–80 % | +0.16 |
| EURUSD H01, EMA 55 | +0.67 | 81 % | +0.12 |
| EURUSD H01, LSMA 55, 5 | +0.70 | 81 % | +0.12 |
| EURUSD H01, SMA 377 | +0.89 | 82 % | +0.10 |
| EURUSD H01, SMA 377, 1.5 periods | +0.60 | 81 % | +0.09 |

How to read it:

- **The skill of the line is not foresight.** It is the lag of the average:
  the part of its future already decided at *t*. Against the price held the
  line scores 0 by definition.
- **The direction of the price is not forecast.** The correction was trained
  on the three series with a WMA, in eight complete runs of two or three
  seeds each, and never kept.
- **The horizon decides how near the line ends to the final curve.** Its error
  grows faster than the bars ahead. WMA of 55 smoothed by 5, EURUSD H01, test,
  at the last bar of each horizon, in hundredths of a percent of the price:

  | Horizon | Typical error | Typical move of the average | Average goes the way of the line |
  |---|---|---|---|
  | 7 bars, 1/8 of the period | 1.2 | 5.0 | 91 % |
  | 14 bars, 1/4 | 3.8 | 9.8 | 86 % |
  | 28 bars, 1/2 | 11.4 | 18.5 | 78 % |
  | 55 bars, 1 | 26.2 | 31.5 | 69 % |

  It is the way of the average, not of the price: the price went the way of
  the line about half of the times.
- **More bars back help the range little.** They do not change the line. The
  gain of the range on test with 64, 120, 220, 513 and 1100 bars back was
  0.123, 0.126, 0.130, 0.132 and 0.132 for the WMA of 55 on EURUSD, and 0.154,
  0.158, 0.159, 0.160 and 0.160 on SP500; for the WMA of 377 smoothed by 21,
  0.107 with 400 to 3016 bars. Four times the period is enough.
- **The range is honest**: on years never seen, it holds the share of the bars
  it promises.

### The guard of the correction

A correction is kept only if the 90 % interval of its gain over the price
held, on validation, is above zero. The interval is estimated on blocks of 500
positions or more, because consecutive positions share almost all their bars,
and at least 20 blocks are required. The guard was tested on series with
nothing to foresee: it kept 2 of 54 with the real changes of EURUSD in random
signs, and 4 of 69 random walks with just 20 blocks, about the 5 % expected.
None gained on test beyond 0.1 %. So a correction kept in
one run is a hint; kept with several seeds and on several series, a finding.

## 12. Next

- **The author looks at it**: generate the prices of a series from TRX, train
  an average on them (proposed: WMA 55, smoothing 5), and look at the line and its
  range on the chart, in the test period, with the horizon at a quarter of the
  period.
- **Then the waves**: the spread of two averages is also a fixed sum of the
  same closes, so its line and its range follow from the same scheme, and the
  same dataset of prices. The
  question it adds is whether the sign of its change can be known better than
  with the price held.
- **To look for the direction**, other information than the closes of the
  same series: the long search explained in section 13, to come back to.
- **The author's first tests** (2026-12-24): a horizon fraction of 0.0625 is
  too small, 0.2 gives better results; batches of 64 or 32 give better
  forecasts than larger ones. More values to be tested by the author, and then
  the values proposed in the dialog decided.
- **How the runs are identified**, so the author tells them apart: to be
  solved later.
- The author's tests, from TRX: shorter horizon factors (0.5, 0.25) to find
  how far ahead the spine keeps a real skill, and several seeds per setting
  before comparing.
- Improve the training, each change measured on validation, with several
  runs launched from TRX: dropout and a smaller dense layer, B1 as the base
  of the corrections, the other instruments of the test server.
- Look at forecasts on the chart, in the test period above all, and decide
  the refinements; later, forecasts along a range of bars and several models
  at a time.
- The spine at a horizon of 1.5 widths: why the model does worse than B0,
  and whether a shorter horizon factor, B1 as the base or a different loss
  helps; several seeds before judging.
- Open: the rebuild of the daily bars from H01.

## 13. The long search for the direction of the price (proposal)

Explained to the author on 2026-12-24 and noted to come back to it. Nothing
of it is designed in detail, agreed or built.

### The problem it tries to solve

The forecast of an average has a part already known, the closes the average
has seen, and a part missing, the prices to come. For the missing part the
line assumes that the price stays where it is.

An invented example: the price is at 1.1550 and the average at 1.1460. The
line rises, because the average moves towards 1.1550. If the price then goes
up to 1.1650, the real average rises much more than the line; if it falls to
1.1450, much less. Almost all the error comes from not knowing which of the
two will happen. The search asks one question: **is there anything, known at
that bar, that tells which is more likely?** In the closes of the same series
nothing was found (section 11).

### Where it would look

| Source | The idea |
|---|---|
| Other instruments | one market may move before another: a rise of the dollar against other currencies may reach EURUSD a little later |
| Other time frames | the same hour may mean different things in a daily rise or a daily fall |
| The whole bar | a long wick or a close at the high may tell something the close alone does not |

The three come from prices that TRX has or can load. The calendar of events
and the interest rates would come later: there is no data of them yet.

### How it would work

1. One source at a time, added to the closes, to know which one helps.
2. A small network learns from it where the price may go: the correction that
   already exists, turned into a better line by the weights of the average.
3. It is compared with the present line. If it is not better on bars it never
   saw, the source is discarded.

### Why it is long

Not because a training is long, but because there are many. The danger is
luck: of 100 ideas worth nothing, about 5 will look good. So:

- several seeds, to see whether a result repeats;
- several test periods: learn up to a year and test on the next two, then
  move forward and repeat, so it has to work in different markets;
- several instruments;
- fake data with nothing to find, as a control of the method;
- a final period kept closed, looked at only once, at the end.

The rules to accept or discard a source are written before starting.

### What to expect

- **Nothing found** is quite possible. The work would then go on with the
  line, its range and the waves.
- **Something small**, like the right direction 52 or 53 times out of 100:
  hardly visible on the chart, but it could matter for trading if it covers
  the costs.
- **A line that follows the curve almost perfectly** is not realistic: if it
  appears, the first suspect is an error.

### When it is taken up

First a short document to review, without code: the sources in order, the
instruments, the periods, the rules, and a small first stage. Proposed first
stage: other instruments on H01, its result deciding whether to go on.
