# The forecast system: what we are building and how it works

A living document of what is known so far about the forecast system of plan
4.4: its purpose, the chain from Java to Python and back, the data, the
forecast, the training, the results and what they taught us. It is written for
a reader who knows the basics of neural networks (a network trained by
backpropagation, like the classic MNIST exercise) and wants to understand
this one. The decisions are recorded in the ADRs it links; the plan and its
next steps in [project-plan.md](project-plan.md), section 4.4.

## 1. The purpose

**To forecast an average of the prices**: a simple, exponential, weighted or
least-squares moving average of the closes (SMA, EMA, WMA, LSMA), with an
optional smoothing, as the chart draws it (ADR
[0039](adr/0039-forecast-of-an-average-from-the-closes.md)). At a bar *t* the
system gives, for each of the next bars, a **line**, where the average is
going, and a **range** around it that should hold it 8 times out of 10.

The reference scenario is EURUSD H01 of the test server and a WMA of 55 bars
smoothed by 5, written `WMA55S5`. It sees the last 220 bars and forecasts the
next 14.

The first version, from 2026-12-18, forecast the trend spine, the centered
curve of the chart. It was removed on 2026-12-24 (ADR
[0041](adr/0041-no-training-of-the-trend-spine.md)), and the spine remains as
an indicator to read the chart. Section 10 tells why.

## 2. The chain

| Step | Where | What |
|---|---|---|
| 1. Generation | Java, TRX > Training > Generate forecast training data | the prices of the series chosen, to `datasets\prices` of the root of the training data |
| 2. Request | Java, TRX > Training > Train a model | the dataset, the average, whose weights the library computes, and the settings |
| 3. Training | Python, `msfx.averages` | checks, training, measures, ONNX export |
| 4. Forecast on the chart | Java, ONNX Runtime, the chart's Tools > Forecast... | a click sets *t*, and the line and its range are drawn |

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
| `msfx.data` | one reader per kind of dataset: `prices` maps and checks one of the prices of a series; `manifests` reads the manifest of any kind |
| `msfx.averages` | the scheme of the averages: `average` (the average of a run, its weights given by TRX), `config`, `sets`, `batches`, `model`, `measures`, `train`, and `scheme`, what TRX launches |

The root of the training data (`F:\TRX_TRAIN` on this machine) is never
written in the code: TRX finds it in its class path and passes it to Python.

A **run** is one training, leaving a folder in `runs\averages` of the root;
an **experiment** is a set of runs varied and compared; a **model** is the
ONNX file and contract a run leaves, which Java, and later other schemes,
use.

## 3. The data

### One dataset of prices for every average (ADR [0040](adr/0040-one-dataset-of-prices.md))

An average is the closes by its weights, so the dataset holds only the prices.
It is a folder per series, named after the server, the instrument and the time
frame, like `TD-EURUSD-H01`, generated once and never rewritten. It serves any
average.

| File | Content |
|---|---|
| `time.npy` | the start of each bar, UTC milliseconds; 147,487 bars of EURUSD H01, without the empty slots |
| `bars.npy` | open, high, low, close |
| `manifest.json` | its kind (`prices`), the series, the files, the calendar cut |

The average is chosen when training. TRX asks the library for its weights, the
same the chart draws, and gives them to Python with the settings. Python has no
formula of any average, so the model and the chart can not disagree.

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

A position whose target would use bars of the next period is dropped, so no
period is trained or measured on the future of another. With 220 bars back and 14 ahead, EURJPY H01
has 101,896 positions in training, 21,870 in validation and 21,876 in test.

Later, out of the first scenario: once the setup is decided, the final model
is trained on all the data; walk-forward validation (several cuts in
sequence) will show how fast a model ages; in production, a model in use and
a candidate retrained with new data, promoted when it does at least as well.

## 4. The forecast: a line and a range

An average that looks only back is a sum of closes, each times a fixed
weight. For a WMA of 55 smoothed by 5, forecast 7 bars ahead, most of the
closes in the sum are already known at *t*; only the last 7 are not. So the
forecast splits in two questions with very different answers:

| Part | What gives it | Learned? |
|---|---|---|
| **The line**: the closes known, and those to come held at the last one | arithmetic, with the weights of the average | no |
| **The range**: how far from the line the average may end | a small network, from the recent volatility, the hour and the day of the week | yes |
| **A correction of the line**: where the price goes | a small network, only if asked for and if it proves better than the line | none kept so far |

The range widens with the bars ahead and with the volatility, and changes with
the hour and the day.

This was measured before building it:

- The price held already gives most of what can be known. It beat a network
  that saw only the curve (SMA of 377 at 1.5 periods: +0.63 against +0.50).
- No model of the path of the price beat the price held: the gains on test
  went from −0.3 % to +0.2 %, noise. With a weak trend planted on purpose the
  same models did gain on training and validation, about 1.2 %, though on test
  only 0.4 %, not distinguishable from zero. So an effect that small could be
  there and not be seen.
- The size of the error can be learned.

## 5. The training (`msfx.averages.train`)

**Skill** is one minus the error of the forecast divided by that of a
reference: 0 is as good as the reference, 1 perfect, negative worse.

1. **The correction**, only if the setting asks for it. A network with one
   hidden layer of 64 forecasts the path of the price from its recent moves,
   and the weights of the average turn it into a correction of the line. It is
   kept only if it passes the guard of section 8; otherwise the line is the
   price held.
2. **The range before learning.** The errors of the line on the training
   period are divided by the volatility at *t*, and their 10 % and 90 %
   quantiles are kept for each bar ahead.
3. **The network of the range**, also with one hidden layer of 64. From the
   recent size of the changes, the hour and the day of the week it gives a
   factor that widens or narrows the range. Its loss is the **pinball loss**,
   the one whose best answer is a quantile: it charges for a wide range and
   for the averages that fall outside.
4. **The measures** on training, validation and test, the picture, and the
   ONNX file, checked against PyTorch.

Each network starts as "no change", is validated four times per epoch and
keeps its best version; it stops after 12 validations without improvement. The
prices are worked in 64 bits, because the change of a bar is small against the
price. A run takes about 15 seconds on the GPU.

The **run folder** is named after the moment, the dataset, the average and the
seed, like `2026-12-24-153641-TD-EURJPY-H01-WMA55S5-s0`. It keeps the settings,
the average with its weights, the log, the history, the measures, the picture,
the weights of the networks, `model.onnx` and `model.json`, its contract, which
stands alone: the series, the average, the inputs and the output, the periods,
the skill, and some test positions with their forecasts for Java to check.

### The settings

| Setting | Proposed | What it does |
|---|---|---|
| Bars back | 4 times the period | the closes the model sees; at least the window of the average |
| Horizon fraction | 0.0625 | the bars ahead, as a fraction of the bars back: a quarter of the period |
| Correction | 0 | 1 trains the correction of the line too |
| Batch, learning rate, weight decay, most epochs, validations per epoch, patience, seed | | how the networks are trained; without a correction they only change the range, never the line |

## 6. Using it from TRX

1. **Generate** (Training > Generate forecast training data): choose the
   series. Once per series.
2. **Train** (Training > Train a model, ADR
   [0036](adr/0036-training-launched-from-trx.md)): choose the dataset, the
   average, its period and its smoothing. The bars back proposed follow the
   period. Python validates the settings, and the run opens in an execution
   view: its report in the console, and a bar of the batches done.
   - **The bar is the latest end.** The training stops when the validation
     has not improved in 12 validations, so its end is not known: an
     improvement pushes the end further and the bar goes back.
   - **Stop** ends the training at its next batch; the best version validated
     is measured and exported as at a normal end.
   - Two runs at a time share the GPU; a third waits for a free place.
3. **Look at it** (the chart's Tools > Forecast..., ADR
   [0037](adr/0037-forecast-on-the-chart.md)): the chart lists all the models,
   whatever series they were trained on (ADR
   [0043](adr/0043-models-on-any-series.md)). A click on a bar *t* draws the bars the model sees,
   lightly shaded; the average up to *t*, dashed; the line and its range; and
   the average that came later, faint, to compare. At the last bars the
   forecast goes into the empty space after them.

A model runs on the bars of the chart: its bars back, its average and its bars
ahead count bars of the chart, not of the series it was trained on. The dialog
shows the dates of its periods: a forecast in the training period proves
nothing, only the test period is honest. A check
(`CheckForecastChain`) runs the whole chain: for the positions of the
contract, Java reads the closes from QUOTES and finds the forecasts of Python.

## 7. Results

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

## 8. The guard of the correction

A correction is kept only if the 90 % interval of its gain over the price
held, on validation, is above zero. The interval is estimated on blocks of 500
positions or more, because consecutive positions share almost all their bars,
and at least 20 blocks are required. The guard was tested on series with
nothing to foresee: it kept 2 of 54 with the real changes of EURUSD in random
signs, and 4 of 69 random walks with just 20 blocks, about the 5 % expected.
None gained on test beyond 0.1 %. So a correction kept in
one run is a hint; kept with several seeds and on several series, a finding.

## 9. Lessons

- **Overfitting.** The training positions overlap almost entirely, so a
  hundred thousand of them hold only a few thousand different situations. The
  first network, of more than 300,000 weights, was at its best on validation
  after half an epoch, and from there on it memorized. The networks of today are small, and learn only what the arithmetic
  can not give.
- **Learn only what is not known.** The weights of the average are known; a
  network that had to discover them did worse than the arithmetic.
- **One run is not a measure.** Two runs of the same code and seed of the
  first scheme gave +0.35 and +0.52 in one of its measures: some operations of
  the GPU add in a varying order. A change is judged on several runs.
- **A skill relative to a near-perfect reference explodes** where the
  reference is near perfect.
- **The chain is checked at every joint**: Python against an independent
  implementation, ONNX against PyTorch, Java against Python.

## 10. Why the trend spine is not forecast

The first scheme forecast the trend spine, a centered curve: its value at a
bar is a Gaussian average of the bars before it and the bars after (188 on each
side for a period of 377). It has no lag, so it draws the trend best in
hindsight, but at the last bar the bars after do not exist, and its last half
window is **provisional**: it changes as new bars come.

- A model trained on its final values would see up to 188 bars of future
  prices: great results in training and test, useless at the right edge of the
  chart. So it had to be given the provisional values, as known at each bar.
- With them, up to 94 bars ahead it was a little better than the curve held
  flat (a test skill of +0.17, against +0.12 of just extending its last slope).
  Up to 566 bars ahead it was no better: −0.06 on EURUSD, and near zero on
  EURJPY and SP500. One run each.

The author's conclusion, on 2026-12-23: the spine is very good to read the
chart, and does not serve the forecast. On 2026-12-24 it was taken out of the
training.

### Curves that look only back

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
already known. A forecast that beats the average held at its last value may
have learned only the lag; beating **the price held**, the average computed as
if every bar after t closed at the last price, is real foresight.

## 11. The waves: two averages and their spread (proposed, not decided)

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
  to be set by tests.
- **Measures that serve trading**: besides the skill per bar against the price
  held, the
  sign of the spread's change at the horizon (expanding or compressing), and
  how often a forecast crossing comes within a few bars of a real one.
- **For the reinforcement learning later**: the forecast spread, with its
  range (quantiles), as part of the state of the agent, whose reward is the
  profit less costs with the risk penalized: where the wave goes and how sure
  the model is, which raw prices do not give directly.

The spread of two averages is also a fixed sum of the same closes, so its line
and its range follow from the present scheme and the same dataset of prices.
The question it adds is whether the sign of its change can be known better than
with the price held.

## 12. Next

- **The author looks at it**: generate the prices of a series from TRX, train
  an average on them (proposed: WMA 55, smoothing 5), and look at the line and
  its range on the chart, in the test period.
- **The author's first tests** (2026-12-24): a horizon fraction of 0.0625 is
  too small, 0.2 gives better results; batches of 64 or 32 give better
  forecasts than larger ones. More values to be tested by the author, and then
  the values proposed in the dialog decided (0.0625 and 1024 today; 0.2 and 64
  suggested, waiting for the author's answer).
- **The average and its smoothing**: more smoothing gives a better line of a
  later average, and the gradients, the velocity and the acceleration do not
  help (section 15). To try first, LSMA 377 smoothed by 89 to 144.
- **How the runs are identified**, so the author tells them apart: to be
  solved later.
- **The direction of the price**, from other information than the closes of
  the same series: section 13. The first source, other currencies, is
  discarded; whether to go on is the author's decision.
- **One model for several series**, a possible enhancement: section 14.
- **Next sessions: the first proposals of the trading algorithm** by
  reinforcement learning (plan [4.2](project-plan.md)). What the forecast can
  give to it, and what to keep in mind, at the end of section 15.
- **The waves**, section 11, as part of its state.
- Later: forecasts along a range of bars, and several models at a time on a
  chart.
- Open: the rebuild of the daily bars from H01.

## 13. The long search for the direction of the price (proposal)

Explained to the author on 2026-12-24. Its design, its rules and its results
are in [direction-search.md](direction-search.md); this section keeps the idea
as it was explained. The first stage uses other currencies instead of any
other instrument, because their prices start in 2003. It is done: the other
currencies do not tell the direction.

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
nothing was found (section 7).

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

## 14. One model for several series (possible enhancement)

Noted on 2026-12-24 to come back to it. Nothing of it is designed in detail or
built.

### Where it comes from

The author trained LSMA 377 smoothed by 34 on EURUSD of one hour, and it
forecasts very similarly on EURUSD of 30 and 5 minutes and on the DAX of 30
minutes. The idea: a model of one average that trains on several instruments
and time frames may forecast even better.

### What it can improve, and what not

- **Not the line.** It is arithmetic, the same for every model of the same
  average, bars back and bars ahead, whatever it was trained on. That is why
  the forecasts look so similar.
- **The range**, which is learned. This is how much worse the range of a model
  is (its pinball loss) than the best one, on the test bars of each series, with
  WMA 55 smoothed by 5, 220 bars back and 14 ahead:

| Applied to | Model of EURUSD H01 | Model of EURJPY H01 | Model of SP500 M30 |
|---|---|---|---|
| EURUSD H01 | best | 0.5 % | 10.5 % |
| EURJPY H01 | 2.8 % | best | 11.1 % |
| DAX H01 | 1.2 % | best | 9.0 % |
| SP500 M30 | 12.8 % | 12 % | best |

Changing the instrument costs little. Changing the time frame seems to cost
more, probably because of the daily rhythm: 14 bars are 14 hours in one case
and 7 in the other. There is only one model of 30 minutes in the table, so it
is not proved, and with a longer horizon the difference may be smaller.

A model of several series is expected to **equal** the one trained on each
series, not to beat it by much. It would still be useful: each average trained
once and used on every chart, new instruments and short series included.

### How it would be done

- **All the series mixed**, not one after another: a model that trains on one
  and then on the next tends to forget the first.
- **The time frame given to the model**, which today sees only the hour and the
  day of the week.
- **The same dates for all the series**: today each one is cut by its own
  shares, and the model would learn from years that judge it on another series.
- **The same weight for each series**, or the bars of 5 minutes, 12 for each
  hour, would dominate.
- Several time frames of one instrument are the same history seen several
  times: other instruments add more.

### How it would be judged

| Model | Trained on |
|---|---|
| A | only the series it is applied to, as now |
| B | all the instruments, the same time frame |
| C | all the instruments and time frames |
| D | like C, without the instrument it is applied to |

All on the same test bars, with several seeds, by the loss of the range and the
share of the bars it holds. The question: is the range of B or C as good as
that of A? If it is, one model per average is enough. If D is close to A, it
also serves instruments it never saw.

### When it is taken up

First a short design to review, without code. With it comes how the dialog of
the chart tells the models apart, left open in ADR
[0043](adr/0043-models-on-any-series.md).

## 15. Tests and conclusions: the overshoot, the gradients and the smoothing

Made on 2026-12-24, from seven forecasts of the author on consecutive bars of
EURUSD of 5 minutes, LSMA 377 smoothed by 34, 94 bars ahead.

### What was seen

The line goes on along the slope of the average, and fits a swing only once the
change of gradient is visible. Bar by bar:

| Bar | What the price did after it | The line |
|---|---|---|
| 1 | little overall | fits |
| 2 | kept falling | too high |
| 3 | turned up | too low |
| 4 and 5 | kept rising | too low |
| 6 | fell sharply | too high |
| 7 | the fall was already in the closes | fits |

When the gradient of the average changes, the turn of the price is already in
the closes. The line misses in both directions: it goes too far or falls short.

### Test 1: do the gradients help?

The author's idea: compute also the series of the increases of the average
(its gradients) and train with it. The gradients come from the same closes, so
they add no data, but they could make a pattern easier to learn.

A linear model and a small network (the mean of three seeds) had to foresee the
error of the line from the gradients over 5, 21 and 94 bars, their changes, the
distance from the price to the average and the move of the line. They learned
on the first 70 % of the bars, the best version of the network was chosen on
the next 15 %, and this is how much they reduced the squared error on the last
15 %:

| Series | Linear model | Network |
|---|---|---|
| EURUSD M05 | −0.06 % | 0 % (its best version is the untrained one) |
| EURUSD H01 | +0.01 % | 0 % (its best version is the untrained one) |
| EURJPY M30 | −0.09 % | −0.37 % |
| DAX M30 | −0.21 % | −1.42 % |

Below zero the line gets worse. The network gained on the training bars of
EURJPY and the DAX (0.9 and 1.4 %), and lost on the test: it memorized.

Counted too: when the average has a clear slope and the line goes on along it,
it goes too far 50 to 52 % of the times, and falls short the rest. The
overshoots stand out on the chart because the turns are seen afterwards.

**Conclusion: the gradients are not added to the training.** They do not tell
when the line is going to miss.

### Test 2: another average, more smoothing

The author trained a WMA: the behaviour is similar, and the result improves when
the smoothing increases. It can be calculated, supposing a price without
direction. At 94 bars ahead, with the typical move of the price in those bars
as 100:

| Average | Error of the line | Goes the way of the line | Delay, bars | Overshoot of the average |
|---|---|---|---|---|
| LSMA 377, 34 | 42 | 84 % | 11 | 33 % |
| LSMA 377, 55 | 37 | 86 % | 18 | 33 % |
| LSMA 377, 89 | 30 | 89 % | 29 | 32 % |
| LSMA 377, 144 | 22 | 92 % | 48 | 31 % |
| LSMA 377, 233 | 15 | 94 % | 77 | 27 % |
| WMA 377, 34 | 22 | 87 % | 136 | 0 % |
| WMA 377, 89 | 16 | 90 % | 155 | 0 % |
| WMA 144, 34 | 49 | 78 % | 59 | 0 % |

The delay is the mean age of the closes by their weights. The overshoot is how
far the average goes beyond a sudden move of the price before coming back: an
LSMA extends the trend, and its line is right to draw it, because the average
does it too. A WMA never goes beyond the prices it averages.

**Conclusions:**

- **More smoothing, a better line and a later average.** The closes known weigh
  more, those to come less. The turns of the price are not foreseen any better:
  they move the average less.
- **Smoothing an LSMA is better than changing to a WMA.** LSMA 377, 144 has the
  error of WMA 377, 34 with about a third of its delay. The price is the
  overshoot.
- **A line can be accurate and tell nothing of the future.** The bars ahead less
  the delay say what is left: 94 − 48 = 46 bars with LSMA 377, 144; with WMA
  377, 34, 94 − 136, below zero: its line describes a trend that has mostly
  happened.
- **To try first:** LSMA 377 with a smoothing from 89 to 144. The delay stays
  well below the bars ahead and the error falls by a third to a half against 34.
  Whether the average still turns early enough is for the author to judge.

### Test 3: velocity and acceleration as additional information

The author's idea: compute the velocity of the average (its gradients) and its
acceleration (the gradients of the gradients), and give both to the network,
not to be forecast, but to put the emphasis on what changes the curve. In test
1 it had a few of these values at the bar; here, their whole history over the
last 512 bars, 64 points of each. LSMA 377 smoothed by 34, 94 bars ahead, the
bars split 70/15/15, the mean of three seeds.

**Velocity and acceleration do describe the curve**, but the line knows more.
The skill against the average held, on the test bars, extending the curve
with the best use of each:

| Series | Velocity | Velocity and acceleration | The line |
|---|---|---|---|
| EURUSD M05 | 0.57 | 0.65 | 0.71 |
| EURJPY M30 | 0.57 | 0.64 | 0.70 |
| DAX M30 | 0.58 | 0.67 | 0.72 |

The line knows which closes leave the average and their exact weights; velocity
and acceleration are a summary of that.

**As additional inputs they do not improve the line.** The squared error
reduced on the test bars; with emphasis, the 30 % of the bars with the most
acceleration weigh six times more in the training:

| Series | Closes only | With velocity and acceleration | With emphasis |
|---|---|---|---|
| EURUSD M05 | 0 % | 0 % | 0 % |
| EURJPY M30 | +0.07 % | 0 % | 0 % |
| DAX M30 | −1.05 % | +0.16 % | +0.24 % |

Zero: no trained version was better than the line alone. The gains of EURJPY
and the DAX are within luck.

**How far it can be trusted.** An effect that depends on velocity and
acceleration was planted, to see whether the network finds it. In EURUSD M05,
with 1.7 million bars, it found one of 1 %: if there is something there, it is
smaller. In the two series of 30 minutes it did not find even one of 2 %: they
have too few bars, and prove nothing by themselves.

**Conclusion: they are not added to the training of the forecast.** They come
from closes already seen, and what the line lacks is the closes to come. They
may serve in another role, below.

### Test 4: a smooth average that fits the big swings

Made on 2026-12-27, not for the forecast but to read the chart. The author looks
for a curve that follows the big swings with the least noise, without bars of
the future. The ideas tried, with S the WMA of 377 bars and F the WMA of 89
smoothed by 55:

- **The shifted average**: S plus a factor of the mean of the last 89
  differences between the close and S.
- **The smooth shifted average**: the same with F instead of the close.
- **The gradients of S and F as weights** of the difference, or as a push of an
  average along its own slope.

On 147,487 bars of EURUSD H01, the settings chosen on the first half and judged
on the second. The noise is the standard deviation of the curve over 21 bars
around its own straight line; the distance is to a centered Gaussian curve of
377 bars, which does see the future; both in about pips:

| Curve | Noise | Distance | Delay, bars |
|---|---|---|---|
| Shifted from the close, factor 1 | 0.93 | 41.6 | 39 |
| Smooth shifted, factor 1 | 0.32 | 52.6 | 77 |
| WMA 89, 55 | 0.50 | 40.0 | 47 |
| S plus F − S, weighted by the gradient of S | 0.50 | 39.3 | 46 |
| WMA 120, 55 plus 10 times its gradient | 0.48 | 38.2 | 46 |

**Conclusions:**

- **A WMA with its smoothing is enough**, 89 and 55 or near. Nothing tried is
  better by an amount seen on the chart.
- **Without the future, less noise always costs delay.** The LSMA and the EMA,
  smoothed, do not escape it either.
- **The gradients help as a push, hardly as weights**: about 4 % closer against
  2 %, at the same noise.
- The author left the research here on 2026-12-30. The two shifted averages
  stay in the menu of the chart, on trial. Only EURUSD was measured, on H01,
  and the last formulas on M30 too, with the same result.

### For the trading algorithm

Noted for the first proposals of the reinforcement learning (plan
[4.2](project-plan.md)), in the next sessions. Nothing of it is decided.

What the forecast can give to the state of the agent:

- the line of the average and its range, how sure it is;
- the velocity and the acceleration of the average, at the bar and along the
  line: rising but slowing down is a good description of a situation, though
  it does not foresee the price;
- the distance from the price to the average;
- the spread of two averages, the waves (section 11).

What must be kept in mind:

- **None of it foresees the direction of the price.** Neither the closes of the
  series, nor those of other currencies, nor the gradients did. The first
  question for the agent is where a profit could come from then: from how long
  to stay, when to leave, how much to risk, or from nothing.
- **A line of the average is not a line of the price.** That the average goes
  the way of the line 9 times out of 10 does not make a trade win 9 times out
  of 10: the average was going to move even with the price still.
- **The costs decide.** The spread almost doubles around 17:00 in New York
  ([direction-search.md](direction-search.md), section 4), and the prices of
  the database are only bid.
- **The same care with luck**: rules written before any result, a trial on
  prices with nothing to gain and on others with something planted, several
  periods, and a closed one. In the five currencies of the direction search,
  2025 and 2026 are not used by that experiment.
