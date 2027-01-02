# MSFX: project target and plan

Running record of the overall target and plan of the MSFX project, built up
step by step in conversation. Claude compiles what is stated and agreed; edit
freely. Each item says whether it is agreed or still open.

Started 2026-12-06.

## 1. Target

Agreed (2026-12-06):

- **Main goal: explore the possibility of building a trading system based only
  on the time series of financial instruments.**
- **Only prices.** Volume is left out: on instruments other than shares it is
  inaccurate or doesn't exist. The series are the open, high, low and close
  of each period.

Stated (2026-12-12):

- **The final goal is to manage a portfolio in a mid-term time frame.** The
  trading system is tested with intraday data too, but daily and weekly bars
  are the ones that matter in the end.
- The charting system comes first.

Stated earlier (2026-11-10 and 2026-11-13), as background:

- `msfx.lib` is the base of a large internal application. It is not a public
  library; it may be shared openly later, with no responsibility toward
  outside users.
- Financial charts (quotes, indicators, supports and resistances) are drawn
  by the desktop package; their images feed neural networks in Python, toward
  an analysis, forecast and trading system with several training parts.

Open:

- Whether volume is left out for shares too, so that every instrument is
  treated the same way; and the tick volume some brokers give (the count of
  price changes), which is derived from prices.
- Whether the series are only the instrument's own prices, or also the prices
  of other instruments and indices. News and fundamentals are taken as
  excluded.
- What answer the exploration must give: a criterion that says the system is
  possible, or not, such as a positive result after trading costs on data
  not used to build it.
- What the trading system does: signals for a person to act on, or orders
  sent by itself.
- How the CMA work (the CMA catalog, 310 tables, used as test data) relates to
  the project.

## 2. Development environment

Stated (2026-12-06), two modules:

- **Java module**: prepares the data, analyzes and shows the results, and
  communicates with the data and trading providers (Interactive Brokers,
  Dukascopy and others). `msfx.lib` is its base.
- **Python module**, with PyTorch: builds and runs the training of the
  forecast models (4.1) and the agent (4.2). Set up on 2026-12-18 with uv,
  Python 3.13 and PyTorch for CUDA 13.2 (ADR 0030).

| Component | Module | State |
|---|---|---|
| `util`, `md`, `db`, `db.query`, `db.query.sa` | Java 25 | Built |
| `task` (concurrency, progress) | Java 25 | Built |
| `desktop`: menus, forms, tables, drill-in and drill-out navigation, simplified layouts | Java 25, JavaFX | Next |
| Financial charts in `desktop`: quotes, indicators, supports and resistances | Java 25, JavaFX | After `desktop` |
| Providers: Interactive Brokers, Dukascopy and others; history, quotes, orders | Java 25 | Later |
| Training: forecast models and agent | Python, PyTorch | Environment set up; first forecast next (4.4) |

Databases: SQL Server is the development and test target, Oracle is kept
correct for portability, and PostgreSQL or MariaDB may come if licensing costs
demand it.

Boundary between the modules (2026-12-06):

1. **Data from Java to Python. Agreed:** the data goes from Java to Python.
   Preparing it is far more complex than reading a database: besides the time
   series, Java renders chart images for the training (see 4.3). The format
   is still to be chosen.
2. **Models from Python to Java.** Deferred to the proper moment. Where a
   trained model runs when it is used: exported from PyTorch to a portable
   format (such as ONNX) and run inside Java, next to the provider
   connections; or kept in Python and called by Java as a service. Live
   trading needs the forecast and the agent close to the orders, so this
   matters most for 4.2.
3. **Results back to Java.** Deferred to the proper moment. Training runs,
   their settings and their evaluation results stored where the Java module
   can analyze and show them.
4. **Hardware.** Read from the development computer on 2026-12-06:

   | Part | Detail |
   |---|---|
   | CPU | Intel Core Ultra 9 285HX, 24 cores |
   | Memory | 128 GB DDR5 at 6400 MT/s |
   | GPU | NVIDIA RTX PRO 5000 Blackwell (laptop), 24 GB, compute capability 12.0 |
   | Disks | 4 NVMe SSDs of 4 TB |

   Ample for this project: price-series models are small next to 24 GB of GPU
   memory; the history of many instruments fits in memory (20 years of
   one-minute bars of one instrument is about 7 million bars); the agent's
   replays of the history run on the CPU, where 24 cores allow many in
   parallel. Two notes: the Blackwell GPU needs a recent PyTorch built for
   CUDA 12.8 or later; and a laptop may slow down under long, sustained loads
   if it runs hot.

   Agreed (2026-12-06): if at the training step the project looks able to
   reach its goals and needs a more powerful machine, the author can afford
   one. Renting cloud GPUs for a few runs first would show what size is worth
   buying.

## 3. Pending in the library

Collected on 2026-12-06 from the code and earlier sessions. Not ordered.

- Logger: three `// TODO Use Logger` spots (ConnectionPool, Task, TaskPool).
  Tasks have no name yet, which may matter for the log.
- Localized messages: library messages default to English for now.
- `QTransaction`: chains DML statements through a package-private
  `execute(DBConnection)`. Not started.
- Analyzer: `TO_STRING` not implemented in either adapter; `getLiteralSQL`
  doesn't handle BINARY or OBJECT.
- md review list for `Types`, `Value` and `Binaries` (2026-10-30), to be
  checked again.
- Sequential batch processes: a list of tasks or groups run one after another,
  with an overall progress and a group progress. Announced, not designed.
- Execution history: a task table by key, the basis for choosing an estimate
  model.
- Read progress and cancel for `QSelect.readList`, left for the user interface
  design.
- PostgreSQL adapter, tested by moving data from SQL Server.
- Immutability of `Value` (author, 2026-12-09): to discuss before using its
  setters further; the author has many doubts on it. Meanwhile `md.Key`
  keeps its values as given, for performance in loops: changing them is an
  error of the caller, as with `Record`.
- TODO (author, 2026-12-12): localized labels of possible values. Their keys
  are already in ADR 0017 (`….value.<VALUE>`), but localizing them implies
  keeping the stored strings in step with changes in the list of possible
  values (values added, renamed or removed). Left out of the first stage of
  localized metadata texts; possible values keep their English labels.
- TODO (2026-12-12): a utility that walks the providers and resolves every
  table, so `STRINGS` has all the English texts before translating; today a
  table's rows appear when it is first opened (ADR 0018).
- `QSaveBatch` in SQL Server: the `MERGE` has no `WITH (HOLDLOCK)`, so two
  sessions inserting the same new key at once may fail with a primary key
  violation. Found 2026-12-12, not corrected yet.
- PostgreSQL adapter: `LIKE` on a prefix uses an ordinary index only with the
  C collation or a `text_pattern_ops` index; the read of the metadata texts
  relies on it (ADR 0018).

## 4. Plan

How the goal is to be reached, as stated by the author, step by step.

### 4.1 A forecast system of short-term moves

Stated (2026-12-06):

- First, develop a system that forecasts new short-term moves from the past
  moves.
- The instruments have a long history, so fragments of the past are taken to
  train it to forecast the next short-term moves.

Points to review when the forecast system is designed (2026-12-06). The
author has them in mind; they are noted here so they are not lost, and are
not to be settled before then.

1. **The terms of a fragment.** The period of the bars (minutes, hours,
   days), how many past bars a fragment holds, and how many bars ahead "short
   term" means. They interact: five bars ahead means something very different
   on one-minute bars than on daily bars, and trading costs weigh more on
   small moves, so a very short horizon can be accurate and still lose money.
2. **What is forecast.** The direction, the size of the move, or both; a
   single value or a probability. A probability lets the system act only when
   it is confident. The choice shapes the model and how it is judged.
3. **Comparable fragments.** Price levels can't be compared across epochs and
   instruments. Relative changes (percent change from bar to bar, or prices
   divided by the last price of the fragment) let the model learn shapes of
   movement, not levels.
4. **Honest evaluation.** The fragments used to judge a model must be later
   in time than all the fragments it learned from; a random split leaks the
   future, because neighbouring fragments overlap and look alike. A model is
   worth something only if it beats simple forecasts (no change, the last move
   goes on) on that later data. This is where the success criterion of the
   goal takes shape.
5. **One instrument or many.** A model per instrument sees less data and may
   learn its quirks; one model over many instruments sees far more fragments
   and must learn patterns that hold everywhere, which fits the choice of
   prices only.
6. **Numbers or images.** A fragment can reach the model as a sequence of
   numbers or as a chart image. Numbers are direct and cheaper to train on;
   images can carry what a chart shows at a glance (supports, resistances,
   indicators).
7. **Changing markets.** A long history is valuable but not uniform: patterns
   learned from old years may no longer hold. The evaluation by time will show
   it.

### 4.2 Reinforcement learning on the history and its forecast

Stated (2026-12-06):

- The second main part of the trading tool: a reinforcement learning
  algorithm working on the historical data plus its forecast.
- A reward function can be clearly defined, so reinforcement learning should
  be the most appropriate approach, at least in a first step.
- Once this is achieved, more sophisticated AI strategies may be applied.

Its design started on 2026-12-30: the conclusions, what is proposed and what is
still open are recorded in [trading-agent.md](trading-agent.md). What the forecast can
give to the agent today, and what the tests showed that it can not, is at the
end of section 15 of [forecast-system.md](forecast-system.md). On point 4
below: the line of the averages learns nothing, so it leaks nothing; its range
is learned, and needs that care.

Points to review when the agent is designed (2026-12-06), deferred like those
of 4.1:

1. **The parts of the problem.** The state the agent sees (recent prices, the
   forecast, its own open position), its actions (buy, sell, hold, close;
   fixed or variable size) and the reward.
2. **The reward in detail.** Profit is the base, but the reward must include
   trading costs (spread, commission, slippage), or the agent learns to trade
   too often. To decide: profit alone or adjusted by risk (drawdown,
   volatility of results); a reward at every bar (marked to market) or only
   when a trade closes.
3. **The history as environment.** Replaying the history assumes the agent's
   trades don't move prices, which holds for small sizes. It makes the
   environment cheap: no simulator to build.
4. **Forecasts without leaks.** The most important point, and easy to miss.
   The forecasts given to the agent while it learns must be ones the forecast
   model made on data it did not train on. Otherwise the agent learns to trust
   a forecast far better than the real one, and that trust fails in live
   trading.
5. **Overfitting.** Reinforcement learning memorizes a history easily. The
   rules of 4.1 apply: evaluation on later data only, and several training
   runs, since results vary from one run to another.
6. **A simple rule to beat.** For example, buy when the forecast gives more
   than a set probability of a rise. The agent is worth its complexity only if
   it beats such a rule after costs.

Strategies that may follow, suggested by Claude (2026-12-06), only as ideas:

- Pretrained time-series models (foundation models trained on very many
  series), as a reference forecast or a starting point for 4.1.
- Probabilistic forecasts with a measured uncertainty, to size positions.
- Detection of market regimes (trending, ranging, volatile), so models or
  agents are chosen or weighted by regime; it also answers the changing
  markets of 4.1, point 7.
- Ensembles of models and agents: combined, they usually give steadier results
  than the best single one.
- Synthetic price series from generative models, to train and test the agent
  on more situations than the history holds, rare ones like crashes included.
- Several instruments at once: allocation across a portfolio instead of one
  instrument at a time.

### 4.3 Chart images for the training

Stated (2026-12-06):

- Besides the time series, Java sends chart images to Python. A charting
  module is developed in Java for that purpose.
- A chart exposes much more than the bare series, all of it in one picture:
  - open, high, low and close as candles or bars;
  - indicators;
  - supports and resistances;
  - whatever else can be pre-processed and is found of interest for the
    training.
- All this information is in the time series itself, but putting it together
  in a chart helps explore which parts are worth focusing on: quotes only,
  quotes and indicators, and so on.

Points to review when the charting module is designed (2026-12-06),
deferred:

1. **One module, two readers.** The same charts serve the person in the
   desktop and the model in the training. That is a real advantage: the
   person can look at exactly what the model learns from. But the two need
   different images. For a person: axes, labels, grid, colors. For a model: a
   fixed size, a fixed width per bar, no text, and nothing that doesn't carry
   information. The module draws both from the same chart definition.
2. **Layers, and reproducible datasets.** Exploring by layers turns "which
   information matters?" into an experiment. Each part (candles, each
   indicator, supports and resistances) is a layer that can be switched on and
   off, so every combination gives its own dataset and the trainings can be
   compared: quotes only, then quotes and indicators, and so on. Each dataset
   records which layers and settings produced it, so any result can be traced
   back and the dataset built again.
3. **A channel per layer** (Claude's main suggestion). An image has channels,
   like red, green and blue. Instead of drawing all the layers in colors over
   each other, each layer goes in its own channel: the model sees the layers
   apart, with no overlap hiding one under another, and leaving a layer out of
   an experiment is just dropping a channel. There is no limit of three: a
   tensor for PyTorch can have as many channels as there are layers.
4. **Comparable by construction.** Each image spans the price range of its
   own fragment, top to bottom. Fragments of any epoch and instrument then
   look alike in scale, which answers point 3 of 4.1 for the images with no
   extra work.
5. **No future in the layers.** The leak to watch here. Indicators are fine:
   they are computed from past bars only. Supports and resistances usually
   aren't: a peak is confirmed as a resistance only once later bars fall away
   from it, so at the last bar of a fragment the most recent ones are not yet
   known. Everything drawn must be computed with the bars up to the last bar
   of the fragment only. If the image shows a level confirmed later, the
   model sees the future and its results look far better than they are.
6. **Images and numbers, side by side.** Every layer can also be sent as
   plain numbers (series of values). Training both forms on the same layers
   answers a key question: does the picture itself add something, or only the
   information in it? It settles point 6 of 4.1 with evidence instead of a
   guess.
7. **Volume of images.** Training needs millions of fragments, so millions of
   images. That means rendering off screen, in parallel (the task package
   fits here), fast, and storing or streaming the results: a different
   requirement from drawing one chart on screen, to be known from the start
   of the design.

### 4.4 First path: a forecast of a curve of the chart

The path began with the trend spine and moved to the averages that look only
back. **The trend spine is no longer trained** (author, 2026-12-24, ADR 0041):
what follows about it is kept as history.

Proposed by Claude and agreed (2026-12-18), step by step:

1. **The Python module.** Environment, PyTorch on the GPU, the project in
   `python/` and its conventions. Done 2026-12-18 (ADR 0030).
2. **Data from Java to Python.** A dataset as a folder of files: the arrays
   in NumPy `.npy` (a short header and the raw numbers, written by Java
   without libraries) and a JSON manifest of how it was built (instrument,
   time frame, indicator and parameters, fragment length, horizon,
   normalization, time ranges of training, validation and test); exported by
   a Java action over QUOTES and the indicators; a round trip tested on both
   sides. The same format will carry the chart images (4.3). In
   `F:\TRX_TRAIN`.
3. **The first forecast.** The trend spine is centered: at the last bar its
   final values over the last half window are not known yet, only the
   provisional ones. The model sees the bars up to *t* and the spine as known
   at *t*; its target is the final spine from *t* minus half a window to
   *t + h*. Baselines to beat: the provisional spine itself, and its last
   slope extended. Fragments normalized to relative prices, split by time, a
   small model first; each training run in a run folder with its settings and
   results. A longer analysis before code.
4. **Forecasts back on the chart.** Recommended: the trained model exported
   to ONNX and run in Java with ONNX Runtime, as a forecast layer computed for
   the visible range like an indicator, with no Python at run time; the
   alternatives are files of predictions for fixed ranges, or Python as a
   service. Decided at that step.
5. **Evaluate and iterate.** Against the baselines on the later data, looked
   at on the chart; then more inputs (indicators, images) and the horizon.

**The training sets** (discussed 2026-12-18, before step 2):

- **What is forecast.** The three lines of the trend spine, the curve and its
  band. Proposed: forecast the spine and its deviation σ (as a logarithm),
  the lines being spine ± *k*σ, so *k* stays free.
- **A set** is the context (the bars up to *t*) and the result (the bars
  after it). The author thinks of lengths in time ("3 months and 2 to 4 weeks
  of results" was a daily example); the set length depends on the time frame,
  and the spine width on the set length: the first parameters to balance.
- **Proposed: ratios** rather than one percentage. The context in spine
  widths (*C*/*w*: 2, 3, 4, 6) and the horizon in half windows (*H*/(*w*/2),
  trained up to 4 and read at every step, so one training gives the error at
  every horizon); skill against the baseline at each step; 3 seeds per
  setting. Still to confirm by the author: whether the width or the set
  length comes first (the grid is the same).
- **H01 first** (author, 2026-12-18): the most data (about 147,000 bars per
  forex pair since 2003, 70,000 per index since 2013), and the blanks removed
  correctly: the bars that exist, one after another, as the indicators use
  them. Lengths in bars named after the forex week, 1 day = 24 bars, 1 week =
  120 (the indexes, with a daily break, have 114 or 115 in a normal week).
  Proposed widths 24, 48 and 120 bars; open question to the author: the
  widths used on hourly charts.
- **One model or one per instrument**, to be measured: per instrument, global,
  global without the instrument tested, global then fine-tuned; prices
  normalized (logarithm relative to the price at *t*, divided by the recent
  σ); the same calendar cut for every instrument, since correlated
  instruments would leak (superseded for now on 2026-12-23 by the cut by
  shares of each series, see the first scenario; the question comes back
  when models are combined); 5 instruments in 2 families are enough to start,
  not to conclude: more to download from Dukascopy before deciding.
  The author foresees (2026-12-22) models per instrument and server, nearly
  sure per instrument: the major currency pairs oscillate in ranges set by
  the interest rates of each side, without very long trends, while indexes
  like the S&P 500, following the economy, rise in the long term. The
  normalization removes the level and the volatility, not the behaviour of
  a slope (fading in a range, persisting in a drift), which a model that sees
  only the curve can not tell apart; per family (forex majors, indexes) is
  the middle way when the data of one instrument is too little. Models are
  per time frame too. Meanwhile a model is shown only on the charts of its
  own series: server, instrument and time frame.
- **Step 2 changed (agreed 2026-12-20):** the context and the horizon are
  settings of each run, not of the export. Java exports the whole series per
  instrument, time frame and spine width (the bars, the final spine and σ,
  the provisional tails known at each bar), and Python cuts the sets, so the
  grid runs without exporting again (ADR 0031).
- **The daily test bars are UTC days**, against ADR 0020: each week has a
  short Sunday bar with the first 2 or 3 hours of the trading week (forex
  opens Sunday 17:00 New York, 21:00 or 22:00 UTC). Proposed, waiting for
  the go: rebuild D01 from H01 with the session closing at 17:00 New York,
  dated by the day it closes, `BAR_TIME` at 00:00 UTC of that day (to
  confirm), by a task in `app.trx.action.tmp`. Not needed for H01.

**The first scenario** (author, 2026-12-20): build the whole workflow for one
scenario, fixed in the code, check it, and only then set the rules to vary the
parameters and the instruments.

- **Scenario:** EURUSD H01 of the test server, bars without blanks (147,487);
  trend spine w = 377 (the author's hourly spine is 233 to 377), band of 2σ;
  context C = 2w = 754 bars; horizon H = w/4 = 94 bars. Target: the final
  spine and σ from *t*-187 to *t*+94.
- **Calendar cut**, by the date of the bar: training up to 2018 (about 66%),
  validation 2019 to 2021 (13%), test from 2022 (21%). The sets whose target
  reaches the next period are dropped: the final σ of the last target bar,
  *t*+94, needs 376 bars after it, a gap of 470 bars at each boundary. Valid
  positions: 96,328 in training, 18,245 in validation, 30,375 in test. Validation chooses when to stop and
  which version to keep; the test is measured once, at the end.
- **The chain, each step checked before the next:** (1) the export in Java,
  done 2026-12-20 (ADR 0031), from Training in the TRX menu, to
  `F:\TRX_TRAIN\datasets\curves\EURUSD-H01-W377`; (2) the reading and
  checks in Python, done 2026-12-20 (`msfx.data.curves` and
  `msfx.forecast.sets` since ADR 0033: the arrays mapped, checks against
  the manifest, the valid positions, the sets cut with the context as known
  at *t*; the values of Java matched to 1e-9 by an independent
  implementation in the tests); (3) the first training, built 2026-12-20
  (`msfx.forecast`: `baselines`, `model`, `train`): B0 the provisional spine
  held, B1 its slope extended; a 1D convolutional model of 371,000 weights
  forecasting corrections to B0, its normalization inside; the loss weighted
  by B0's error per target bar; the ONNX model checked with ONNX Runtime
  (1.6e-6). First run: skill against B0 on test, spine +0.58 on the
  provisional part and +0.16 on the future part (+0.23 at *t*, +0.09 at
  *t*+94), σ about +0.4; B1 +0.06 on the future. Two flaws to fix: strong
  overfitting (best epoch the first, training loss 0.02), and the weight of
  the oldest target bars exploding where B0 is almost exact (proposed: a
  floor on B0's error, validation within epochs). **Changed the same day
  by the author's intention (ADR 0032): a forecaster of a curve from its own
  points**, one series in and the same out, no prices and no band, scaled by
  the curve's own change per bar; with the floor on B0's error (a tenth of
  its mean) and four validations per epoch. Its first run: test skill
  +0.35 on the provisional part (the prices were worth +0.23 there) and
  +0.17 on the future (as with the prices), +0.20 at *t*, +0.11 at *t*+94;
  B1 +0.12 on the future, better than the model beyond about *t*+60; best at
  half an epoch, the overfitting still there. Next, measured on validation:
  dropout and a smaller dense layer, B1 as the base, more instruments. The
  Python code organized by training scheme (ADR 0033); a run after the move,
  same seed and code, gave +0.52 on the provisional part and +0.18 on the
  future (+0.35 and +0.17 before): the GPU is not deterministic, the
  variation between runs is large, so a comparison needs several runs or
  deterministic operations; (4) the forecast on the
  chart, a tool like the ruler: a click sets
  *t*, and the forecast is drawn over the final spine.
- **Training launched from TRX** (agreed 2026-12-20, to build next): TRX is
  the only interface, no Python window; Python is the engine, asked through
  a command protocol answering in JSON; each run a separate Python process
  shown in a console view. In order, each part checked before the next:
  1. *Python launcher*: the manifest gets a `kind` (`curves`; the current
     dataset exported again); a closed list of schemes (`msfx.schemes`),
     each with the kinds it trains on, its settings proposed from the dataset
     (context 2w, horizon w/4 for a curve of width w), its validation and its
     run; `python -m msfx.launcher inspect <folder>` (kind, whether a scheme
     exists for it, proposed settings with type and description, checks,
     positions per period), `validate <folder> <settings>` (problems in plain
     words: scheme, checks, positions, GPU, unique run name), `run <folder>
     <settings>` (first line the run folder, then the report, exit code);
     graceful stop by a `stop` file in the run folder (best version kept,
     measured and exported); unique run names (moment, dataset, seed).
  2. *Java library*: a task that runs an external process, streaming its
     lines, cancelled by the graceful stop (`lib.task`); a console view of a
     process with its state and a Stop button (`lib.ui`), checked off screen.
  3. *TRX, Training > Train a model*: where Python is, in a file of
     `java/res`; choose a dataset among the folders by kind; `inspect`, and
     nothing more if no scheme exists for the kind; a settings dialog built
     from the JSON fields, like the parameter dialog of the indicators;
     Validate, and Start only when valid; a console view per run, several at
     once.
  4. *End to end* from the menu: two runs at once, one stopped, both run
     folders checked. Then ADR 0034 and the documents.
  Later: richer progress like `task.Progress` (a structured progress line,
  a bar or a small chart), experiments launched from TRX.

  **Revised and built (2026-12-22, ADR 0036)**, after the execution view
  (5.2, item 5), which took the place of the console view of part 2. Decided
  by the author: the progress as a **revisable ceiling**, the total of a run
  being the latest it can end, revised at each validation
  (`Task.reviseTotalWork`); **no absolute path** in the code, the root of the
  training data and the Python module found in the class path of TRX, each
  by a file it holds, and the root passed to Python (`--root`); the process
  task and the dialog in TRX, this training being particular to it. Taken
  as recommended: the stop through the standard input (a `stop` line, or its
  end), OK validating (no Validate button), the datasets listed by Python
  (`launcher datasets`, which also gives the settings proposed, so no
  `inspect` command), a pool of two runs. Checked end to end off screen
  (`test.claude.training.TestTrainingImage`): the dialog and its problems,
  three runs in a pool of two, the first to its early stop, the second
  stopped with its best version exported, the third stopped while waiting;
  the two runs took 21 seconds together. Next: the author tries Training >
  Train a model, after removing and exporting again the dataset (it needs
  its `kind`); then step 4 of the chain, the forecast on the chart.
- **Step 4, the forecast on the chart** (agreed and built 2026-12-22, ADR
  0037). Decided by the author: first the forecast at a bar chosen with a
  click, to start looking at results and refining (forecasts along a range
  later); the code as a component of the chart in the library with narrow
  interfaces implemented by TRX; the periods of the training **shaded** on
  the chart with their names, which also shows at a glance how much of the
  history the model learned; a model shown only on the charts of its own
  **series**, server, instrument and time frame (models per instrument and
  server foreseen, see above); these two changed on 2026-12-24, ADR 0043: no
  shading, and every model on any series; a forecast also at the last bars, the **pan
  going past the last bar** into empty space, until the last bar reaches the
  left edge of the band, the margin at the right the minimum, the scroll bar
  keeping the series as its range; ONNX Runtime 1.32.0, the version of
  Python's, installed in `java/lib/onnxruntime`. Built: the contract of the
  model standing alone (format 2: series, periods, skill, check samples);
  `Indicator.computeKnownAt`, the export unchanged to the byte;
  `lib.ui.chart.forecast`; `ModelCatalog` and `OnnxForecaster` in TRX.
  Checked: the whole chain, Java computing the curves of the check samples
  from QUOTES and finding the forecasts of Python to 1e-7
  (`test.claude.training.CheckForecastChain`), and the forecast on a chart
  off screen (`TestForecastImage`): at the last bar into the future, in the
  test period, a bar too early, the periods zoomed out. Next: the author
  looks at forecasts and decides the refinements.
- **The scenario changed by the author** (2026-12-23): the width of the
  curve is the main parameter, the **context and the horizon factors of it**,
  given as settings of a run: context 4w and horizon 1.5w, 1508 and 566 bars
  for w = 377, rounding half up. The curve itself is **chosen at the export**:
  the kind of indicator of the chart, the trend spine or the simple moving
  average for now, and its period; the dataset names the server and the
  curve (`TD-EURUSD-H01-TS377`, `TD-EURUSD-H01-SMA377`). **σ dropped** from
  the datasets (format 2): nothing used it since ADR 0032, and it was two
  thirds of their size. The moving average looks only back: no provisional
  bars, the forecast from *t*+1. Notes in ADR 0031, 0036 and 0037; contracts
  of format 3. Valid positions of the spine with the new context and
  horizon: 95,478 in training, 17,961 in validation, 30,091 in test. First
  runs, seed 0 (test skill against B0 after *t*): the moving average
  **+0.50** (+0.71 at *t*+142, +0.49 at *t*+283, +0.27 at *t*+425, +0.17 at
  *t*+566; B1 +0.31), as expected easier, its curve lagging half a window;
  the trend spine **−0.06** (+0.08 at *t*, −0.04 at *t*+142, −0.12 at
  *t*+566; B1 −0.05), worse than the curve held, best at half an epoch, and
  its provisional part far below B0 (−147, unfloored where B0 is almost
  exact). The long horizon of the spine needs work before its forecasts mean
  anything.
- **Other instruments and time frames** (author, 2026-12-23), before looking
  at improvements of the algorithm: the export renamed **Generate forecast
  training data**, its dialog choosing the **series** (server, instrument,
  time frame) besides the curve and its period; only minutes and hours for
  now, the daily bars waiting for their rebuild and the weekly ones after.
  The **calendar cut by shares** of each series, 70/15/15 at whole days, the
  author's choice over the same dates for all: every series gets a balanced
  training, at the cost of test years that differ by instrument (EURUSD H01
  from 2023-05, SP500 M30 from 2025-02) and of care when models are combined
  (ADR 0031, note). No guards for very large datasets or empty periods yet.
  First runs, seed 0, test skill after *t*: EURJPY H01 spine −0.01 (B1
  −0.10), SP500 M30 spine +0.02 (B1 −0.16): near the curve held, as EURUSD.
- **The skill on the training period** (2026-12-23), measured with
  validation and test at the end of every run, to tell a model that can not
  learn from one that memorizes. EURUSD H01, seed 0, after *t*: spine +0.13
  on training, −0.05 validation, −0.04 test; moving average +0.62, +0.49,
  +0.49. Next, **the author's own tests** from TRX: shorter horizon factors
  (0.5, 0.25), and several seeds per setting before comparing.
- **Conclusions of 2026-12-23, to resume next session** (all in
  [forecast-system.md](forecast-system.md), section 10): the trend spine,
  centered and provisional at its end, is very good to read the chart but
  not the curve to forecast (author's conclusion); the forecast moves to
  **causal curves**, final at every bar, with a **B2 baseline** (the price
  held) to tell lag from foresight; the direction proposed is **two smoothed
  WMAs**, short and long, and the forecast of their **spread**, expansion,
  compression and crossings of the waves, as a state for the reinforcement
  learning later, with a range of the forecast. Open decisions: the
  smoothing, the periods on H01, curves alone or prices, the horizon, the
  order of the steps. Nothing built yet.
- **The forecast of a single average** (agreed and built 2026-12-24, ADR
  0039; [forecast-system.md](forecast-system.md), sections 4 to 8). The author
  asked for the best possible model of any of the averages with its smoothing,
  before trying waves. Measured first: the price held gives most of what can
  be known, no model of the path of the price beat it, and the size of the
  error can be learned. Built as a second scheme, `averages`: the closes in;
  the line by arithmetic with the weights of the average; a learned range that
  holds the average 8 times out of 10; an optional correction of the line,
  kept only if it beats the price held on validation. On test, WMA 55
  smoothed by 5, half a period ahead, EURUSD, EURJPY and SP500: the line +0.76
  to +0.77 against the average held, 79 to 81 % of the bars in the range,
  which is 11 to 16 % better than one of fixed width; the correction never
  kept in eight runs. The same day the author saw that at half a period the
  line ends far from the final curve, and set the **bars back** as a number
  and the **horizon as a fraction of them**: proposed 4 times the period and
  1/16, a quarter of the period, where the error is a third (the line +0.88 to
  +0.90 with a WMA). Then, also the same day, **one dataset of prices per
  series** instead of one per average (ADR 0040): the average is chosen when
  training, and its weights, computed by the library, go to Python with the
  request. And **the trend spine out of the training** (ADR 0041), with the
  whole first scheme, the author's decision: it is an indicator to read the
  chart. Next: the author looks at it; a long search for the
  direction of the price with other sources, its design to be agreed; the
  waves, the spread of two averages.
- **Later steps**, out of the first scenario: once the setup is decided, the
  final model trained on all the data with the same settings (patterns
  change, the latest data matters); walk-forward validation, several cuts in
  sequence, to see how the quality varies and how fast a model ages, which
  sets the cadence of retraining; in production, a model in use and a
  candidate retrained with the new data, promoted when it does at least as
  well on the latest period, every version kept with its dataset, settings
  and metrics.

## 5. Java development

Next items, stated (2026-12-06):

1. **A skeleton of the final desktop application** comes first.
2. **The desktop components** (layouts, menus, auto-forms and tables built
   from metadata, charts and so on) are developed in a `lib.desktop`
   package, and tested in the application.
3. **The application's metadata** (definitions of tables such as servers,
   instruments, quotes): the most appropriate location is to be discussed.
4. **First of all, the layout design and the parts of the application** are
   discussed, because they guide which desktop components are developed.
5. **The application lives in `msfx.app.trx`** (agreed 2026-12-06), apart
   from the library in `msfx.lib`. Since 2027-01-02 it only orchestrates the
   library, which owns all the trading in `msfx.lib.trade` (ADR 0048): the
   comment below, that the trading goes in the application, is of its time.

Comment (2026-12-06): the application drives the library, as with QSelect,
so `lib.desktop` gets only what the application needs. The library must not
depend on the application, so the application lives apart from `msfx.lib`
(its own source folder or module). A useful test for the metadata question:
what is generic to any application goes in the library, what is specific to
trading (servers, instruments, quotes) goes in the application.

### 5.1 Layout rules

Stated (2026-12-06), before the skeleton application:

1. **No multi-document interface with a menu bar and a toolbar on top:** they
   take too much space.
2. **No menu bars for hundreds of options.** Instead, a window with a tree
   menu and some kind of search utility.
3. **Views in tabs, detachable.** Every view, the menu included, starts in a
   tabbed pane and can be detached into its own window.

Agreed (2026-12-06): the menu can't be lost, and the application needs total
control of the views. The details are not for now: first an initial list of
possible views, then the rules about how they behave.

Comments on rule 3 (2026-12-06), for when the behaviour rules are stated:

- The menu is a view like any other; it should not be lost by closing it (not
  closable, or reopened with a shortcut).
- How a view is detached (dragging the tab out,
  a command on the tab, or both); whether a detached window can return to the
  tabs; and whether the windows and their positions are remembered from one
  session to the next.
- JavaFX's tabbed pane has no detach of its own: detaching moves the view's
  content into a new window, a `lib.desktop` component to build.

Comments on rules 1 and 2 (2026-12-06):

- The space goes to what matters in this application: charts and tables.
- **Where the opened views go** was the direct question these rules left;
  answered by rule 3.
- **Search, keyboard first.** Type to filter, arrows to move, Enter to open:
  with hundreds of options it is the fastest way, faster than browsing the
  tree. The search can match names and also keywords or descriptions of the
  options.
- **The menu as data.** If the tree is defined as data (options with a name,
  a parent, keywords and what each opens), the search, the tree and later
  permissions all work from the same definition.
- **Actions inside a view.** Without a toolbar on top, each view still needs a
  place for its own actions: a small bar of its own, context menus, keyboard
  shortcuts.

### 5.2 Views

The author lists the views; the list grows as they are enumerated. Security
and log-in are postponed (2026-12-06).

The application starts with two views in the tabbed pane:

1. **The tree menu.**
2. **A console** where any thread can write messages.

Further views, as enumerated:

3. **The chart view**, expected to be quite complex.

Comment on the chart view (2026-12-06): it is the screen side of the charting
module of 4.3, which also renders the images for the training off screen; both
are to be designed together, from the same chart definition (4.3, point 1).

4. **A table view**, to display and edit table data; the different types of
   table data come later. Layout:
   - the table takes most of the space;
   - at the bottom, a status and progress bar, and a bar of action buttons;
   - optionally, at the top, a form that shows information which may or may
     not change while the table is scrolled.

   More functions are defined as they are needed.

Comments on the table view (2026-12-06):

- The bottom bar of buttons is the place for the view's own actions, the
  question left by the layout rules (5.1).
- The status and progress bar shows only a small part of
  `Execution.getSnapshot()`, and is meant for short executions, like the read
  progress and cancel of `QSelect.readList` (section 3). Long executions rely
  on a view of their own, to be stated later (author, 2026-12-06).
- The top form fits the forms built from metadata: a `Record` shown as a
  form, either fixed (heading information) or following the current row.
- The tables may be long and, as with selects, may have hundreds of columns;
  JavaFX tables draw only the visible rows, which keeps long tables fast.

5. **A processes view**, for long executions, also expected to be very
   complex. First idea, details when it is implemented: a table of forms, one
   per long process or task launched, each with its progress and buttons to
   start, cancel and pause; a finished form can be removed; since executions
   are traced and logged, a form can even be closed while its process runs,
   and reopened later to see its state.

   Note: the task package has no pause yet; it will be added with this view.

   **Changed by the author (2026-12-22), agreed, to build next** (the training
   from TRX of 4.4 paused meanwhile): **one view per execution**, docked like
   any view, several executions as several tabs, in three bands:
   - *top*, a form with the progress: the state and the message, a bar
     (determinate or indeterminate), the work done over the total, the start,
     elapsed, pending and expected end times, the failure if any;
   - *middle*, a console with the lines the tasks write: a virtualized list,
     following the end unless scrolled up;
   - *bottom*, a bar of buttons enabled by state: **Start** (the view opens
     with the execution prepared, Start submits it, once), **Stop** (the
     existing cancel request, the task ends gracefully at its next check
     point), **Close** (once ended). **No pause** for now.

   The console (Claude's choice, accepted): `Task.notifyConsole(String)`,
   from any task of the group, never blocking it; `Progress` keeps the lines
   numbered in a buffer of the last 10,000, the oldest dropped and counted;
   the view reads from a position, `Execution.getConsole(fromLine)` giving
   the new lines and the next position, so nothing is consumed and a snapshot
   stays free for anyone. Steps, each checked before the next: (1) the
   console in `lib.task`, tested in `TestTaskPool` (order, numbering, limit,
   several writers); (2) `ExecutionView` in `lib.ui`, refreshed by a timer a
   few times per second until the end, texts in `LibTexts`, checked off
   screen; (3) a sample task in TRX (Samples) that counts, writes and
   honours Stop; (4) the export of the training data moved to the view. Then
   an ADR. Later: the revisable total of the training (with an "at the
   latest" ceiling), pause, the two-level progress of batch processes.

   **Steps 1 to 3 done (2026-12-22).** The console: `Task.notifyConsole`,
   `Console` (a ring of 10,000 numbered lines, written without locks, never
   over a newer line; a read stops at a line not yet put, so the lines
   returned are always consecutive), `Execution.getConsole(fromLine)`
   returning `ConsoleLines` (first line, lines, next line), tested with
   several writers and a reader following them. `ExecutionView` in
   `lib.ui.task` (ADR 0034, the user interface by component):
   the form (state, message, bar and percentage, work, started, elapsed,
   pending, expected end, then "Ended"; the failure only when failed), the
   console in a fixed width font, following the end unless scrolled up, the
   stack trace of a failure added at its end; Start, Stop, Close by state;
   the view can not be closed while it runs (`View.setClosable`, also the
   button of a free window), and closes itself through
   `DockManager.closeView`. TRX: Samples > Sample task (300 steps of 100 ms).
   Checked off screen (`test.claude.ui.TestExecutionImage`). Next: step 4,
   the export of the training data in the view, then the ADR (0035).

   **Step 4 done (2026-12-22), ADR 0035.** The export of the training data
   opens its view, its steps on the console, in a pool of one thread kept by
   the action; its parallel part runs in the common pool (inside a pool of
   one it took 55 seconds instead of 5). The manifest gets its `kind`. The
   training runs of 4.4 use the same view, with a total revised as they go.
6. **A form view**, modal or modeless, that can contain anything.

   A special kind, proven very practical in earlier developments and covering
   most cases, even with a kind of automatic layout: **the record form**, to
   view and edit an `md.Record`.
   - The record holds the values, and its `ColumnList` the metadata of each
     one: the label, the possible values, and any validation or editing
     information that is added to `Column`.
   - When the record belongs to a table, the column holds the table
     definition; when the table has foreign keys, a lookup to peek the foreign
     values can be added automatically.

   All the required functions are built here: no external libraries constrain
   them, and the library can be changed as best suits.

Comments on the form view (2026-12-06):

- It fits the md design as it is: label, header, description and possible
  values are already in `Column`; validation and editing information goes in
  its properties as it is needed.
- The editor of each value is chosen by its data type (text with a length
  limit, decimals, date, boolean, a list for possible values), with an
  exhaustive switch over `Types`: a new type makes the compiler point at the
  form.
- The lookup of a foreign key has what it needs in `ForeignKey`: the
  referenced table and the pairs of columns give a `QSelect` built
  automatically, shown in a table view (view 4) in a modal form.
- The record form is also the optional top form of the table view, following
  the current row: one component, two uses.

Comments on the console (2026-12-06), for when it is built:

- Messages come from any thread, but the screen is updated only on the JavaFX
  thread: the console queues them and shows them in batches, so many threads
  writing at once don't flood the screen.
- It keeps a bounded number of lines, so a long run doesn't fill the memory.
- It is a natural first output for the pending logger (section 3) and for the
  messages of the tasks.

### 5.3 Development steps

Settled one step at a time, each with its comments and implications
(2026-12-06).

**Step 1: an empty JavaFX window.**

Comments (2026-12-06):

- It lives in `msfx.app.trx`: an application class (JavaFX `Application`)
  that opens the main window. Nothing goes to `lib.desktop` until a second
  use or a later step asks for it.
- JavaFX 26.0.1 is in `java/lib/javafx`, and VS Code has its jars on the
  classpath. A class that extends `Application`, launched from the classpath,
  fails with "JavaFX runtime components are missing". The supported remedy is
  the module path: run with `--module-path java/lib/javafx/lib --add-modules
  javafx.controls` (in the launch configuration). The other remedy, a launcher
  class with `main` that doesn't extend `Application`, works with a warning.
- Everything on screen runs on the JavaFX thread; work goes to the task pool.
  It matters from the console onwards.
- Closing the window ends the application, and the application must then
  close what it opened (task pool, connection pool): an exit sequence, empty
  in this step but with its place.

Done (2026-12-06): `msfx.app.trx.TRXApp` opens an empty window titled "TRX",
launched from the module path by the TRXApp launch configuration (with
`--enable-native-access=javafx.graphics`). Windows Smart App Control blocked
the unsigned native files of the JavaFX SDK (`glass.dll`); the author turned
it off.

**Step 2: the databases the application connects to.**

Stated (2026-12-06):

- The application connects to the local SQL Server, to two databases:
  `msfx`, the main database of the application, and `sql_cma_qlt`, for
  optional tests of processes on huge tables before the MSFX tables are
  filled.
- Before implementing: where the two engines live, and where the connection
  information lives.
- Engines: a `Session` class holds all the session information (user,
  locale, a map of engines by alias, whatever is needed). A desktop
  application has one static session; a web application would keep it in the
  server's session, but no effort goes in that direction.
- Connection information: a connection file in a sub-folder of `res`,
  committed to Git at this stage, since everything is local and the
  environment must stay portable. A production application with production
  servers and live trades will need a change.

Comments (2026-12-06):

- `Session` is not specific to the desktop, so it belongs in the library;
  the single static instance belongs to the desktop application. That keeps
  the web case open at no cost.
- Only what this step needs: the engines by alias. User and locale come with
  log-in and localized messages, both postponed.
- The engines are registered at startup, before any other thread uses them,
  and the map does not change afterwards, so it needs no locks.
- Closing the session closes the engines and their pools: it is the exit
  sequence of step 1.
- The file in JSON, read with `util.json`: per engine, the alias, the
  adapter, the connection string, user, password and schemas. The engine is
  created from the adapter with an exhaustive switch over
  `DBEngine.Adapter`, so a new adapter makes the compiler point at it.
- The password of the local server is already committed in the tests; they
  could read the same file later, so the connection lives in one place.
- For production, the code reads a file path, so another file can replace it
  without changing the code.
- Checked (2026-12-06): `msfx` exists on the local SQL Server 2025, with the
  same user and password as `sql_cma_qlt`. It is empty but for one table,
  `guest.ARTICLES` (created 2026-08-22). `sql_cma_qlt` holds the CMA tables in
  schema `EXPLMARG_QLT` (353 tables).

Decided (2026-12-06):

- `guest.ARTICLES` removed by the author; `msfx` is empty.
- The application has its own schemas in `msfx`: `TRX_DAT`, `TRX_SYS` and
  `TRX_TMP`, created by the author (as on Oracle, where the administrator
  creates them). The application checks that they exist when it starts.
- Order of work: the `Session` class in `msfx.lib.app` first, then, in
  `msfx.app.trx`, the providers of the code catalogs of each engine.

Connection file (agreed 2026-12-06): JSON, at
`java/res/trx/cn/connections.json`, read by TRXApp with `msfx.lib.util.json`.
One entry per engine: alias (the name in the session), description, adapter
(a `DBEngine.Adapter` constant), connection string, user, password and the
list of schemas. Preferred over the XML format of earlier developments: a list
of schemas fits a JSON array, the reader already exists, and tablespaces and
byte counts are not used. Only the two local databases are in it.

Session (2026-12-06): `msfx.lib.app.Session`. Engines added by alias
(ignoring case, duplicates rejected), read without locks once built, closed
together by `close()`. The static single instance belongs to the
application.

Catalog providers (author, 2026-12-06): a `DBEngine` needs at least one
catalog provider. In `msfx.app.trx.md`: `CatalogProviderTRX`, empty at this
first stage, and `CatalogProviderCMA`, a copy of `test.db.CatalogCMA`.

Done (2026-12-06): when TRXApp starts, it reads the connection file, creates
each engine (exhaustive switch over the adapter), connects it, adds its
schemas and its catalog provider (by alias), adds it to the static session,
and checks its schemas with the new `DBEngine.getMissingSchemas()`, read from
the database metadata. If the file can't be read, the server is down or a
schema is missing, an error dialog tells why and the application ends.
`stop()` closes the session. Checked: the window opens with one connection to
each database. Tests: `TestSession`, missing schemas in `TestDB`; RunAll with
the database: 701 passed, 0 failed.

Correction (author, 2026-12-06): hard-coded paths relative to the working
directory cause problems when deploying. The folders of the files the
application reads are added to the class path at startup (the TRXApp launch
configuration adds `java/res`; a deployment adds its own folder), and the
files are found with the new `msfx.lib.util.Files.findFileFromClassPath`: the
first folder of the class path that holds the file, a relative name never
searched in the working directory. The connection file is now
`trx/cn/connections.json` in the class path, read with a `BufferedReader` on a
`FileReader`. Checked: the application starts from another working directory
with `java/res` in the class path, and shows the error dialog without it.
Test `TestFiles`; RunAll with the database: 707 passed, 0 failed.

**Step 3: the TRX tables, created at startup when missing.**

Stated (author, 2026-12-06):

- Before the menu component, one more startup step: a first set of TRX
  tables is defined, and at startup the application checks whether each one
  exists and creates it if not. New tables defined later are then created
  automatically when the application starts.
- To check whether a table exists, `java.sql.DatabaseMetaData` could be used
  directly, but the reverse metadata pending since the md package was started
  (a `Table` read from the database, see the design rule "Tables are md
  objects") is developed now.
- The tables themselves are listed by the author, with the TRX schema of
  each; not yet listed.

Analysis (Claude, 2026-12-06), not yet agreed:

- Scope of the read, symmetric with what the DDL writes: columns (name, type,
  length, decimals, nullable), the primary key (name, columns) and the
  secondary indexes (name, columns). Left out: foreign keys (no DDL creates
  them, and a `ForeignKey` needs the foreign `Table`, so reading one means
  reading another table) and default values (`COLUMN_DEF` is database text,
  like `('N')`, that would need a parser per engine; only a comparison of
  definitions would need them).
- The type mapping is the engine-specific part, the reverse of
  `getColumnType`: an abstract method in `DBEngine` implemented in every
  adapter, like `getDataType(typeName, jdbcType, size, decimals)`. It is
  lossy: BOOLEAN (`VARCHAR(1)`) reads as STRING(1), OBJECT reads as a string,
  Oracle `NUMBER(10,0)` and `NUMBER(19,0)` read as INTEGER and LONG even when
  defined as DECIMAL, and a nullable number of a foreign database can't be
  nullable in md. A table read describes the database, not the logical types
  of the application: `Table.equals` still holds (key, schema and name), but a
  comparison of columns must compare the database form (the `getColumnType`
  text of both), not `Column.equals`. Types never created by the library
  (`money`, `uniqueidentifier`, `xml`, `ntext`) map to the nearest md type or
  fail; to decide.
- Location: public methods in `DBEngine` next to `getMissingSchemas()`, like
  `readTable(schema, name)` returning the `Table` or null, with the schema and
  the database key set; the code in a package-private class of `db`, so
  `DBEngine` does not grow by hundreds of lines. Not a `CatalogProvider`: the
  catalog rejects a table defined by two providers (it would clash with
  `CatalogProviderTRX`) and keeps the tables it returns, while a check after
  creating needs a fresh read. A provider could wrap the reader later if a use
  appears.
- `DatabaseMetaData` pitfalls: name arguments are patterns (`_` matches any
  character), so list the tables of the schema and match the name ignoring
  case, then use the exact name returned; pass the connected database as
  catalog (`cn.getCatalog()`); `getIndexInfo` also returns the primary key
  index (skip it by name), statistic rows (`tableIndexStatistic`) and, in
  Oracle, function-based indexes with `SYS_NC...` columns.
- Foreign databases like CMA may hold what md rejects: unique secondary
  indexes, an index with the columns of the primary key, a primary key with
  nullable columns. The read either rejects the table or describes it loosely
  (unique indexes as not unique, duplicate indexes dropped). Tables created by
  the application never have these.
- The startup step must apply only to the databases the application owns:
  `CatalogProviderCMA` defines 310 tables, and running it on `CMA` would
  create tables in `sql_cma_qlt`. TRXApp calls it explicitly for `MSFX`. The
  generic part (for each schema, `catalog.getAllTableNames(schema)`, and
  `QCreateTable` for each table `readTable` does not find) is the same for any
  application, so it goes in the library, as a `DBEngine` method.
- A table that exists but differs from its definition (a column added later)
  is the natural next step: detect and report the differences.
- Tests: read every `EXPLMARG_QLT` table of `sql_cma_qlt` and compare it with
  the generated `CatalogCMA` (columns, primary key, indexes, by database
  type), read only, no DDL; and a round trip: create a test table with every
  type, read it back, compare, drop it (check where the fixture creates its
  tables; ask before any DDL in `msfx` or a new schema).

Questions left to the author (2026-12-06):

1. Foreign-database structures md rejects: reject the table, or describe it
   loosely?
2. Foreign keys and defaults left out, and the startup step in the library:
   agreed?
3. Existing tables that differ from their definition: left alone for now, or
   reported?

Then the author lists the first TRX tables, and implementation starts.

Reverse metadata, first stage (author, 2026-12-11), done: no
`ResultSetMetaData` (there is no execution of hand-written queries; every
select comes from `QSelect` with its md columns). Instead
`msfx.lib.db.DBMetadata` reads `DatabaseMetaData` as `List<Record>`, one
method per kind of information, with the standard JDBC columns that describe
what md defines, fixed types, the same on every database:

- `getTables(schema)`: TABLE_SCHEM, TABLE_NAME, TABLE_TYPE (tables only).
- `getColumns(schema, table)`: TABLE_SCHEM, TABLE_NAME, COLUMN_NAME,
  ORDINAL_POSITION, DATA_TYPE, TYPE_NAME, COLUMN_SIZE, DECIMAL_DIGITS,
  NULLABLE, COLUMN_DEF.
- `getPrimaryKey(schema, table)`: TABLE_SCHEM, TABLE_NAME, COLUMN_NAME,
  KEY_SEQ (the order of the key: JDBC orders the rows by column name),
  PK_NAME.
- `getIndexes(schema, table)`: TABLE_SCHEM, TABLE_NAME, INDEX_NAME,
  NON_UNIQUE, ORDINAL_POSITION, COLUMN_NAME; the primary key's index
  included, the statistics rows left out.
- `getForeignKeys(schema, table)`: FKTABLE_SCHEM, FKTABLE_NAME, FK_NAME,
  KEY_SEQ, FKCOLUMN_NAME, PKTABLE_SCHEM, PKTABLE_NAME, PKCOLUMN_NAME.

Column names are constants of `DBMetadata`; null strings read as empty,
null numbers as zero; names are exact (wildcards escaped). Left out, to add
when needed: remarks, identity and computed columns, physical index options,
foreign key rules, views. Building md tables from the records (with the type
mapping per adapter) is a later layer.

`DBEngine.createMissingTables()` (2026-12-11), done: for each schema of the
engine, the catalog tables whose names are not among `DBMetadata.getTables`
(ignoring case) are created with `QCreateTable`; existing tables are not
compared. TRXApp calls it for `MSFX` only, after the schema check; the TRX
and system catalogs are still empty. Tests in `TestDB`: the CMA copy read
against the catalog (353 tables, the 310 of the catalog among them; columns
and primary keys; the copy has 56 columns not in the catalog, 11 tables
without their primary key and no declared foreign keys), and two test
tables created, read back (columns, primary key, indexes, a foreign key
added) and dropped. RunAll with the database: 726 passed.

The three questions above are answered or deferred by this design: the
records describe whatever the database has, so nothing is rejected at this
level; foreign keys are read; differences between existing tables and
their definition are left for later.

Library system tables (author, 2026-12-09): besides `CatalogProviderCMA`
(CMA tables for tests) and `CatalogProviderTRX` (the metadata of the TRX
application), there will be system tables, like the trace of batch processes
or a logger table. Their catalog provider is defined in the library, since
the definitions are shared by any application built on it.

Comments (Claude, 2026-12-09), not yet agreed:

- Schema: the library can't know the schema names of each application
  (`TRX_SYS` here). The provider takes its schema in the constructor and
  defines its tables only for that schema; TRXApp installs it for `TRX_SYS`.
- Package: not `md`, which knows no concrete tables. A proposal:
  `msfx.lib.app.md.CatalogProviderSYS`, beside `Session`, mirroring
  `app.trx.md`; or its own package if the system tables grow.
- One engine, several providers: the `MSFX` engine gets the TRX provider and
  the system provider, so `TRXApp.createProvider(alias)` becomes a list of
  providers per alias. Never installed on `CMA`.
- Name clashes with the TRX tables in the same schema are already caught: the
  catalog rejects a table defined by two providers.
- The startup step of step 3 goes through the catalog, so the system tables
  are created in any application that installs the provider, with no extra
  code.
- Changes to a system table reach the databases of every application, so
  detecting tables that differ from their definition (question 3 of step 3)
  weighs more.
- Deferred to the design of the trace and the logger: how library code finds
  the engine and the table it writes to (the task package does not depend on
  `db` today, so the trace may be written from outside it, by an observer of
  the execution). The tables themselves are listed by the author.

Done (2026-12-09): `msfx.lib.app.md.CatalogProviderSYS`, empty, takes its
schema in the constructor. TRXApp installs it in the `MSFX` engine after
`CatalogProviderTRX`, for `TRX_SYS` (constant `SCHEMA_SYS`); `CMA` gets only
its own provider. `createProvider(alias)` became `createProviders(alias)`,
a list per alias.

**Docking, in the fashion of VS Code (author, 2026-12-09).** Docks with
tabbed views, placed and split along the main window; views detached to
windows and moved between docks. It changes the layout rule "views start in
a tabbed pane and can be detached", which becomes one dock at startup. The
desktop components go in `msfx.lib.ui` (the plan said `lib.desktop`).

Open points, answered by trying the sample: fixed areas or free splits;
detached windows owned by the main window or independent; saving the layout
(a registry of view types to recreate them); the menu movable but not
closable; the active view.

Sample, first stage (2026-12-09), with the defaults free splits, independent
windows, no saved layout: `View` (title and content, shown as a tab),
`Dock` (a tab pane, drop indicator for the centre and the four edges),
`DockPane` (the split tree of a window) and `DockManager` (the main and
detached windows, the active dock, every move). TRXApp's main window is a
dock pane with one empty dock; Ctrl+N adds empty views View-01, View-02...
Dragging a tab label to a dock centre adds it there, to an edge splits the
dock; dropping outside every window detaches it; empty docks are removed,
an empty detached window closes, closing one returns its views, closing the
main window closes them all.

Change (author, 2026-12-09): a detached view becomes a full window, out of
any tab pane; only one framework, the frame (the main window), has docks;
a free window returns to any dock of the frame. JavaFX gets no events while
a window is moved by its system title bar, so two ways were weighed: a drag
strip inside the free window, using the same drag and drop as the tabs and
keeping the native border (move, resize, Windows snap), or an undecorated
window with our own title bar (dragging the window itself docks it, as in
IDEs, but title bar, resizing and snap to be built). The author chose the
strip. Done: `ViewWindow`, the free window of one view: system title bar, a
strip with a grip, the title and a "Return to frame" button (to the active
dock), and the content. Dragging the strip to a dock of the frame places
the view there (centre or edge). Closing a free window closes its view.
Checked: TRXApp opens with the frame; the drags are tried by the author.

Change (author, 2026-12-09): detaching is meant to give the view the most
space, so the strip and the return button go; the free window itself is
dragged into a dock of the frame. Done with the extended stage style of
JavaFX 26 (`StageStyle.EXTENDED` and `HeaderBar`, preview features, enabled
by TRXApp with the system property `javafx.enablePreview`): a single bar,
the system title bar, with the system buttons and native resizing, and the
title area in it handled by the window itself (`HeaderDragType.NONE`). The
window follows the mouse; over a dock of the frame, the dock shows the
zone and the window turns translucent; released there, the view goes to
the dock (centre or edge), anywhere else the window stays. A double click
on the title maximizes or restores. Dragging by the title loses Windows
snap; Win+arrow and maximize remain. If the extended style misbehaves, the
fallback is an undecorated window with a bar of our own.

Correction (author, 2026-12-09): the extended style failed (the preview
property set in `main` was not taken), and the author dropped it: just a
window that can be maximized or not. Done: the free window is undecorated,
with a thin bar of its own: the title (dragged to move the window or to dock
it, double click to maximize or restore), a maximize/restore button and a
close button. Maximized, it covers the visual bounds of its screen, leaving
the task bar. No resizing by the edges for now.

Fix (2026-12-09, reported by the author: a tab moved to a new dock could
not be returned): the header of the tabs lay in the top edge zone, so a tab
dropped on it split the dock instead of joining its views, and the near
edge of the origin dock split it again; either way nothing seemed to
change. Now the header of the tabs is always the centre, as in VS Code, and
the edges are measured on the area below it. Also, a tab dropped over
another application that accepts drops was not detached: detaching now
depends only on whether a dock took the view. Test `test.claude.ui.TestDocks`,
run by hand (it drives the real mouse with the AWT robot, its window kept
on top): split, return by the header, split, return by the centre, detach,
return the free window by its title; 8 checks pass.

**Localized strings (author, 2026-12-09), agreed design, not implemented.**

> Revised 2026-12-13 ([ADR 0026](adr/0026-texts-owned-by-the-code.md)): texts
> are `Text` constants of key and English text in `LibTexts` and one class per
> application, read with the only method `getString(Text)`; the code owns the
> English text, so a text changed in a constant updates `STRINGS`; no
> placeholders; every key starts with its owner (`lib.`, `trx.`), the
> metadata keys too (`lib.sys.md.table.…`). The points below that contradict
> this are history.

Goal: the first version of each string is created while the code is
written, without duplicating the work in a file; the strings live in a
system table of the library, not in external files.

- The session has a working locale; the default locale is always English.
- `Session.getString(key, def)`: if the key has no English row, `def` is
  inserted as English; if the English row is a placeholder (its text equals
  the key) and `def` differs, it is replaced by `def`; any other English text
  is kept. Then the text is resolved.
- `Session.getString(key)`: if the key has no English row, the key itself is
  inserted as the English placeholder and returned; otherwise the text is
  resolved. The default is written once, at one call; the others pass only
  the key. Until the call with the default has run in a database, the key
  shows on screen, which makes the gap visible; a typo in a key shows too.
- Resolution: the working locale (`es-ES`), its language (`es`), English.
  Locales as language tags.
- The database owns the text: a default changed in the code later does not
  change the stored English. A system utility, an option of a system menu,
  edits the strings in the database.
- Lazy cache with concurrent access (author, 2026-12-09), the pattern for
  the other information to cache as the development grows: a lookup checks
  the internal map first; if the key is not there, it is read from the
  table, created or its placeholder replaced in the table if required, and
  loaded into the map. Nothing is loaded at startup. The work on a missing
  key is done once per key even with concurrent callers (atomic per key),
  and the database write is a MERGE, so another process creating the same
  key is not a failure. The first lookup of each key costs a round trip to
  the database; the following ones are in memory.
- Without the database (before the session opens, or when it can't), the
  default, or the key, is returned and not kept in the map, so the string is
  read once the database is there.
- `msfx.lib.app.Session` implements the service. It needs to know the
  engine and the schema of the system tables (`MSFX`, `TRX_SYS`).
- Keys share one namespace among the library and the applications: a prefix
  convention, like `ui.dock.` for the library and `trx.` for TRX.
- Later: a translator fills the locales from the English rows, skipping the
  placeholders; messages with arguments (`MessageFormat`); changing the
  locale while running (a restart is enough for now); a list of the
  undefined keys (English text equal to the key).

Table (agreed 2026-12-11), defined in `CatalogProviderSYS`: `STRINGS`, in
the system schema, with STRING_KEY (STRING 100), LANGUAGE (STRING 3, the
language code in lower case, first level only: en, es; no regions) and
STRING_TEXT (STRING 2000, the most `NVARCHAR2` holds), primary key
(STRING_KEY, LANGUAGE), no secondary index. Resolution: the working
language, then en. No status nor timestamps until the translator needs
them. Names and lengths are constants of the provider. Created in
`TRX_SYS` by `createMissingTables` at the next startup of TRXApp.

Comments (Claude, 2026-12-09), open:

- The lazy cache is the same for every kind of information: map lookup,
  read or create on a miss, keep. Proposed after the author's reference
  `MapLazy` (2026-12-09): `msfx.lib.util.LazyMap<K, V, E extends Exception>`
  with the loader (`V load(K key) throws E`) fixed in the constructor;
  `get(key) throws E` (null results not kept), `update(key, function)`
  atomic per key (to replace a cached placeholder), `remove(key)` (the
  strings editor refreshes a key) and `clear()`. Concurrency per key: an
  entry with its own lock per key, so a slow load never blocks other keys.
  For strings, the value of a key is its texts by locale, one select per
  key, the fallback resolved in memory; creation from the default is done by
  the service under the key's lock. Open: a size limit with eviction now or
  when a large record cache needs it; the name and place.
- Decided (author, 2026-12-11): `lib.ui` components are desktop components
  and get the session from a static one: `Session.install(session)`, once,
  by each desktop application when it starts, and `Session.getSession()`.
  Done: the static session moved from TRXApp to `Session`. The `STRINGS`
  table was created in `TRX_SYS` by TRXApp at its startup (the author ran
  it), checked in the database.
- Done (2026-12-11), as agreed: `Session.setLocale(Locale)` (English by
  default, only the language used), `setSystemTables(alias, schema)` (the
  engine must have `CatalogProviderSYS` for the schema; TRXApp sets `MSFX`,
  `TRX_SYS`), `getString(key, def)` and `getString(key)` with the
  placeholder rule. The cache is `msfx.lib.util.LazyMap<K, V, E>` (no size
  limit for now), with a lock per key and the loader and updates as
  `Function.P1` of `util.function`: the texts of a key by language, read in
  one select, written with `QSaveBatch` (MERGE). Without system tables or on
  a database failure, the default or the key is returned and nothing is
  kept; a failure is printed. TRXApp's startup error dialog uses the first
  string, `trx.app.cant_start`. Tests: `LazyMap` in `TestFunctions` (one
  load per key under eight callers, keys loaded in parallel); the strings in
  `TestSession`, without database and on `msfx` with `test.` keys deleted
  before and after. RunAll with the database: 757 passed.
- Sessions for a server (author, 2026-12-12). The library may serve a backend
  server with one session per frontend. Global rule stated by the author: no
  information is shared between sessions, although it could be; a server may
  connect one user's session to a quality database and another's to
  production. So a session is self-contained (engines, pools, caches,
  locale), and the earlier idea of a shared application context was dropped.
  Consequences noted: connections multiply with the sessions (server pools
  small, opened on demand, idle ones closed), closing a session releases its
  pools (a server closes sessions at logout and on expiry), no mutable
  static state in the library, sessions are built at login and stored (not
  per request), a session is safe to use from several threads. Done: a
  session has an identifier, and `Session` keeps the static registry:
  `register(session)` (duplicates rejected), `get(id)`, `getMaster()` for
  the desktop session registered as `Session.MASTER`; closing a session
  removes it. It replaced `install` and `getSession`. TRXApp registers its
  session as the master. For a server, later: identifiers generated by the
  library (random, unguessable), `getCurrent()` with a `ScopedValue` bound
  per request (the master as fallback), `TaskPool` carrying the session of
  the submitter, expiry of idle sessions.
- (Earlier open point, now decided above.) Library components (`lib.ui`) must reach the session without importing
  the application: either a current session held in `lib.app` (set by the
  application at startup), or the session passed to the components when
  created.
- The strings table is the first table of `CatalogProviderSYS`, so it needs
  step 3 (tables created at startup when missing, with the reverse
  metadata) first, or at the same time.
- The table needs only the key and the locale (primary key) and the text;
  the translator will add its status when it comes. Key and locale lengths
  to set; the text within `NVARCHAR2`'s 2000 characters keeps Oracle off
  `CLOB`.

**Logging (author, 2026-12-12), proposal, paused.** The logging service is a
system service, its entries in a table: removing old entries by date replaces
the roll-over of files. Claude's proposal of the table, not agreed: `LOGS` in
the system schema, with LOG_ID (STRING 36, a time-ordered UUID generated in
Java, unique across processes, inserted in order), LOG_TIME (DATETIME),
LOG_LEVEL (STRING 7: ERROR, WARNING, INFO, DEBUG, TRACE, as possible values),
SESSION_ID (STRING 100), HOST_NAME, USER_NAME, THREAD_NAME (STRING 100 each),
SOURCE (STRING 200, normally the class), MESSAGE (STRING 2000, cut by the
service) and EXCEPTION (STRING without limit, the stack trace); primary key
LOG_ID, secondary index LOG_TIME. Reserved words avoided (LEVEL, USER,
SESSION, LOG). Open: the identifier (time-ordered UUID, or an instance plus a
counter), the columns and lengths, the levels. Points for the service:
retention by a periodic delete (perhaps by level), entries queued and written
in batches by a background writer (a log write never fails the caller),
standard error without a database, the logger never logging its own
failures, and how the three `// TODO Use Logger` places reach their session.
The author paused it on SESSION_ID: on a desktop it would be MASTER for every
instance, which raised the service that comes first: several users running
the same application against the same database. The author: development
runs with the user ADMIN, used as a suffix of SESSION_ID in the log; access
control comes later.

Reaching the session (author, 2026-12-12): functionality developed at the
desktop level uses the current session; functionality that might be shared
between the desktop and a backend receives the session passed in, analyzed
case by case. Applied to the three `// TODO Use Logger` places
(`ConnectionPool`, `Task`, `TaskPool`): all three might be shared, so they
receive it. Claude's comment: `db` and `task` must not import `lib.app`
(which depends on `db`), and they only need to log, so they would receive a
narrow logging interface (in a low package, like `msfx.lib.log`) that the
session implements; the engine gets the session's log when added to it and
passes it to its pool, a task pool when created; desktop code uses
`Session.getMaster()`. Not yet agreed.

Logging done (2026-12-12), with the table as proposed (LOG_ID a
time-ordered UUID, USER_ID instead of the operating-system user, the five
levels as possible values, INFO the default minimum):

- `msfx.lib.log`: `Log` (narrow interface: `log`, `error`, `warning`,
  `info`, `debug`, `trace`), `Level` (`isWritten(minimum)`), `ConsoleLog`
  (standard error). `msfx.lib.util.UUIDs.timeOrdered()` (version 7 layout,
  random bits from `ThreadLocalRandom`, so no static state).
- `LOGS` in `CatalogProviderSYS`, created in `TRX_SYS` by TRXApp at startup
  (Claude ran it), with `LOGS_PK` (clustered) and `LOGS_SK1` on LOG_TIME.
- `SessionLog` (package-private in `lib.app`): entries built when written
  (with the writing thread), queued, and inserted in batches of up to 500
  with `QInsertBatch` by a background thread of the session, started with
  the first entry; closing the session writes the entries left. Before the
  system tables, after closing, or when a batch fails, entries go to the
  standard error; the log never writes its own failures to the table.
- `Session.getLog()`, `setLogLevel`, `getLogLevel`; `setSystemTables` also
  requires `LOGS`; `addDBEngine` gives the engine the session's log
  (`DBEngine.setLog`, passed to `ConnectionPool`). `TaskPool(name, size,
  log)` (the two-argument constructor writes to the standard error) gives
  its log to each task before it runs (`Task.getLog()` for subclasses). The
  four `// TODO Use Logger` places now write to the log. TRXApp logs
  "Session opened", and its startup errors.
- Found on the way: a column whose possible values have no label can't be
  copied (`Copier` rejects the null labels of the map), so the catalog fails
  on it; the levels got their names as labels. The bug itself is reported to
  the author, not fixed.
- Tests: `UUIDs` and `Level` in `TestFunctions`; the pool's log in
  `TestTaskPool`; the session log in `TestSession` (on `msfx`, entries of
  test sessions deleted before and after). RunAll with the database: 779
  passed.

Still to decide for the log: retention (the periodic delete of old
entries, perhaps by level) and how to view the log in the application.

**Users (author, 2026-12-12), agreed.** Several users run the same
application against the same database, so the session knows its user:
identification now, access control later. Table `USERS` in the system
schema: USER_ID (STRING 30, upper case, primary key), USER_NAME (STRING 100)
and LANGUAGE (STRING 3, the session's working locale). Email, phone and the
rest come with security. The service: `Session.setUser(userId)` after
`setSystemTables`, reading the row; ADMIN created if missing; another
unknown user rejected; the row kept as a `Record` (`getUser()`,
`getUserId()`). Development runs with ADMIN until there is a login (a
dialog, or the operating-system user mapped to an application user). The
session's registry identifier stays MASTER; in `LOGS`, USER_ID is a column
of its own (author's choice), replacing the operating-system USER_NAME.

Done (2026-12-12): `USERS` in `CatalogProviderSYS`, created in `TRX_SYS` by
TRXApp at startup (Claude ran it with the author's permission), with the row
ADMIN, Administrator, en. `Session.setUser(userId)` (upper case; ADMIN
created if missing; an unknown user rejected; the language as the working
locale), `getUser()` (the row as a `Record`) and `getUserId()`; constant
`Session.ADMIN`. TRXApp calls `setUser(Session.ADMIN)` after
`setSystemTables`. Tests in `TestSession` on `msfx`, with a test user
deleted before and after. RunAll with the database: 769 passed.

Startup check (author, 2026-12-12): at startup only missing tables are
created; an "Update database" process will come later to ensure the
integrity of the tables (missing columns and the like), and the startup
check may then be limited to the system tables. Until then a column added to
an existing table needs a manual ALTER, so column lists are settled before a
table is created.

## 6. Change log

- 2026-12-06: document started with what was stated in earlier sessions.
- 2026-12-06: main goal stated; open points on the series used, the success
  criterion and the scope of the trading system.
- 2026-12-06: only prices; volume left out.
- 2026-12-06: plan, first step: a forecast system of short-term moves trained
  on fragments of the past.
- 2026-12-06: points to review for the forecast system noted, deferred until
  it is designed.
- 2026-12-06: plan, second step: reinforcement learning on the history and its
  forecast; points to review and possible later strategies noted.
- 2026-12-06: development environment: a Java module and a Python module with
  PyTorch; points to review for the boundary between them noted.
- 2026-12-06: data goes from Java to Python; models and results deferred;
  hardware of the development computer recorded.
- 2026-12-06: a more powerful machine is possible if training shows it is
  worth it.
- 2026-12-06: plan, 4.3: chart images rendered by a Java charting module and
  sent with the series; points to review noted, then completed with the full
  comments.
- 2026-12-06: Java development: a desktop application skeleton first,
  `lib.desktop` components tested in it, layout and parts of the application
  discussed first.
- 2026-12-06: the application lives in `msfx.app.trx`.
- 2026-12-06: layout rules: no MDI with menu bar and toolbar; a tree menu
  window with search for the options.
- 2026-12-06: views, the menu included, start in a tabbed pane and can be
  detached.
- 2026-12-06: the menu can't be lost, total control of the views; next, an
  initial list of views, then their behaviour rules.
- 2026-12-06: views listed by the author; security and log-in postponed; the
  application starts with the tree menu and a console.
- 2026-12-06: the chart view.
- 2026-12-06: the table view: table, bottom status/progress and action bars,
  optional top form.
- 2026-12-06: the table view's progress bar is for short executions; long
  ones get a view of their own.
- 2026-12-06: the processes view.
- 2026-12-06: the form view, and the record form built from md metadata with
  automatic layout and foreign key lookups.
- 2026-12-06: development steps, step 1: an empty JavaFX window.
- 2026-12-06: step 1 done: TRXApp.
- 2026-12-06: step 2 proposed: the databases, a Session with the engines by
  alias, a connection file in `res`.
- 2026-12-06: schemas TRX_DAT, TRX_SYS, TRX_TMP, checked at startup;
  Session written, under review.
- 2026-12-06: connection file in JSON at `java/res/trx/cn`.
- 2026-12-06: step 2 done: the session opened at startup, catalog providers,
  schemas checked.
- 2026-12-06: files found in the class path, not by working-directory paths;
  `util.Files`.
- 2026-12-06: step 3 stated: TRX tables created at startup when missing, with
  the reverse metadata developed now; analysis written, three questions open,
  tables not yet listed.
- 2026-12-09: system tables (process trace, logger) shared by all
  applications, with their catalog provider in the library; comments written.
- 2026-12-09: `CatalogProviderSYS` written, empty, installed in `MSFX`.
- 2026-12-09: docking in the fashion of VS Code; components in `lib.ui`;
  first-stage sample in TRXApp.
- 2026-12-09: detached views as free windows out of any tab pane, docks only
  in the frame, returned with a drag strip.
- 2026-12-09: strip and return button removed; the free window, with the
  extended stage style, is dragged by its title into a dock of the frame.
- 2026-12-09: extended style dropped; the free window is undecorated, with
  its own bar: title, maximize/restore, close.
- 2026-12-09: the tab header joins the dock; detaching no longer depends on
  other applications; TestDocks.
- 2026-12-09: localized strings in a system table, created from the code
  with `Session.getString(key, def)` and `getString(key)`; design agreed.
- 2026-12-09: localized strings: a lazy cache instead of loading at startup
  and a background writer.
- 2026-12-11: `DBMetadata` (database metadata as records) and
  `DBEngine.createMissingTables()`, called by TRXApp for `MSFX`.
- 2026-12-11: the `STRINGS` table defined in `CatalogProviderSYS`.
- 2026-12-11: the desktop session installed in `Session`; `STRINGS` created
  in `TRX_SYS`.
- 2026-12-11: localized strings in `Session`, with `LazyMap`.
- 2026-12-12: sessions self-contained, nothing shared; a static registry of
  sessions by identifier, the desktop one as `MASTER`.
- 2026-12-12: logging as a system service in a table; table proposed,
  paused for the users service, which comes first (development with ADMIN,
  access control later).
- 2026-12-12: USERS table agreed (USER_ID, USER_NAME, LANGUAGE); USER_ID its
  own column in LOGS; startup only creates missing tables, an "Update
  database" process later.
- 2026-12-12: users service, first stage: `USERS` created with ADMIN,
  `Session.setUser`; TRXApp runs with ADMIN.
- 2026-12-12: rule for reaching the session; logging service done (`LOGS`,
  `msfx.lib.log`, the session log written in the background).
- 2026-12-12: architecture decisions recorded as ADRs in `docs/adr/`.
- 2026-12-12: rule for column texts (a short header for tables, a label for
  forms, a description when needed); applied to the system tables.
- 2026-12-12: titles and descriptions of the system tables; STRING_KEY 1024,
  STRING_TEXT the large type of every engine (`CLOB` in Oracle, ADR 0016).
- 2026-12-12: keys of the metadata texts agreed (ADR 0017); next, the catalog
  resolving the texts from `STRINGS`, which needs the session.
- 2026-12-12: English as the lingua franca of the development, md
  definitions included. Texts of tables, columns and domains with a default
  (English) and a locale version: `set…Default`, `set…Locale`, and `get…`
  returning the locale one if set. Catalog providers use `set…Default`.
  Labels of possible values left as a TODO. Next: the batch that resolves the
  texts of a table or domain, the `Localizer` interface, lazy resolution.
- 2026-12-12: the catalog resolves the metadata texts (ADR 0018): `Localizer`
  in md, `SessionLocalizer` in the session, lazy by language, one read per
  table (`LIKE` plus `LEFT` on the prefix), unresolved domains read with it
  by their keys, missing English rows stored in one batch;
  `CatalogProvider.getNamespace()`. The system tables have their English
  texts in `STRINGS`.
- 2026-12-12: desktop actions (ADR 0019): an abstract `Action` in `lib.ui`,
  `perform` throws and the final `execute` logs and shows the exception; an
  uncaught exception handler on the FX thread for the rest; long work through
  `lib.task`. Next, the menu view.
- 2026-12-12: skeleton of the desktop: `Desktop`, `Action`, `MenuOption` and
  `MenuView` (texts through `getString`, Enter or double click executes,
  not closable) and `ActionExit` in `lib.ui`; TRXApp opens the menu with a
  sample message and the exit.
- 2026-12-12: rule: keys of the localized strings always start with a
  namespace. First charting tables: servers, instruments by server, time
  frames (closed list: 1, 5, 15, 30 minutes, 1 and 4 hours, 1 day, 1 week),
  quotes by server, instrument and time frame; only closed bars. IB and
  Dukascopy interfaces analyzed (`docs/providers.md`). Quotes hold only open,
  high, low and close, the mid point where a server distinguishes sides.
- 2026-12-12: final goal stated: a portfolio managed in a mid-term time
  frame; charting first. Daily bars are a session of the instrument, dated
  the day it closes (forex at 17:00 New York), stored as the servers give
  them. Tables agreed for the moment: SERVERS (connection information later),
  INSTRUMENTS (SERVER_KEY, INSTRUMENT_TYPE, PRICE_DECIMALS, PIP_DECIMALS),
  TIME_FRAMES (M01, M05, M15, M30, H01, H04, D01, W01; UNIT M, H, D, W;
  SIZE; DESCRIPTION), QUOTES (key server, instrument, time frame, BAR_TIME in
  UTC; OPEN, HIGH, LOW, CLOSE as DOUBLE), one QUOTES table.
- 2026-12-12: units a closed list of possible values (program logic), not a
  table. Tables defined in `CatalogProviderTRX` (ADR 0020), not created yet;
  pending: permission to create them, and how the rows of TIME_FRAMES are
  inserted.
- 2026-12-12: tables created by the author's start of TRX. Test data from
  Dukascopy, BID only (no need of the mid point for the first charts), in
  E:\TRX_TEST: EURUSD, EURJPY, SP500, NASDAQ100 and DAX in D01, H01, M30 and
  M05; the daily bars downloaded, not built from the hourly ones. The US
  indexes have gaps in the source (2011-09 to 2012-01, 2013-02 to 2013-05).
- 2026-12-12: upload of the test server, temporary, in `app.trx.action.tmp`,
  launched from the menu, System utilities: server TD (Test Dukascopy, short
  codes for the servers), the 8 time frames, the instruments and the quotes;
  one task per instrument, progress only on the standard output. Each
  instrument starts after its last gap (pauses over 5 days, except the closures
  of the end of the year), so no gap is filled. Daily bars without range (high
  equal to low) are not loaded: week-ends stay blank in the charts, while
  Sunday bars with trading, as in forex, are kept. Indexes with 1 pip decimal.
- 2026-12-12: upload run: 7.5 million quotes in 12 s. Chart view designed and
  its skeleton built in `lib.ui.chart` (ADR 0021): panes of canvas layers
  (series, indicators, objects), the mouse lines as scene nodes, every slot of
  the time frame shown, the visible range read from a `BarSource` on each
  redraw with no cache, bars preferably, a dark background. Colors and saved
  configurations to discuss once there is something interesting built; the
  image passed to Python decided after exploring charts, indicators and
  objects (colors increase its size).
- 2026-12-12: chart tried by the author: zoom out until the whole series fills
  the band, spaces always kept empty around the data (5 % top and bottom, 2 %
  left and right), pan limited to the series; EURUSD M05 fully zoomed out
  (1.77 million bars) redraws in under a second, accepted. Next: indicators,
  with their own `IndicatorData`; the first one a curve fitting indicator,
  after discussing curve fitting strategies and the fastest options.
- 2026-12-18: the bars of a chart kept in a cache (ADR 0029), at the author's
  request for the small time frames: blocks of 1024 slots read when first
  needed, never the whole series at opening, a limit of an eighth of the
  maximum heap per chart (generous: 128 GB of RAM). A level of detail for
  the first full zoom-out, only if it is slow.
- 2026-12-18: the path to a first forecast of the trend spine agreed (4.4);
  its first step done, the Python module (ADR 0030): uv, Python 3.13,
  PyTorch 2.16 for CUDA 13.2, the GPU training 18 times faster than the CPU
  on the check; four spaces, f-strings and Google docstrings in Python; the
  data of the training in `F:\TRX_TRAIN`.
- 2026-12-18: the training sets discussed (4.4): ratios of context, horizon
  and spine width, H01 first, one model or one per instrument to be measured;
  the daily test bars found to be UTC days with a short Sunday bar, a
  rebuild from H01 proposed. The chart toolbar shows the bar under the mouse.
- 2026-12-20: chart tools for checking graphically: Save image (PNG of the
  chart and its axes) and the Ruler (a temporary measure, Esc quits: bars,
  calendar time, and the price and indicator values at both ends with their
  change). The first training scenario fixed by the author (4.4): EURUSD
  H01, w = 377, C = 2w, H = w/4; the calendar cut; the final training on all
  the data, walk-forward validation and model versions in production noted
  as later steps. The export of the dataset built, the Java half of step 2
  (ADR 0031).
- 2026-12-22: a view per long execution with its console (ADR 0035), the
  user interface by component (ADR 0034), and the training launched from
  TRX, Python as the engine, the progress a ceiling revised at each
  validation, no absolute path in the code (ADR 0036).
- 2027-01-02: the trading functionality moved to the library, `msfx.lib.trade`,
  with its own user interface, so TRX only orchestrates it and others can be
  built (ADR 0048): the tables, the series, the chart, the indicators, the
  forecast, the rules of a position, the images, the sessions, the training,
  their views and their actions, with no change in what they do.
