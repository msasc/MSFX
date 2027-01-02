# Development time

An approximate record of the time spent developing msfx.lib with Claude Code,
to give an order of magnitude of the effort, and to compare it with earlier
libraries of the same kind written by hand.

## How it is measured

- **Up to 2026-11-17**: the author's estimate of the coding effort.
- **From 2026-11-17**: the active time of the sessions with Claude Code. Each
  message and each answer is logged with its time; the time between two
  events counts when they are less than 30 minutes apart, so longer pauses
  are left out as breaks.

Not counted: work done outside the sessions, and the design thinking done
away from the computer, which earlier developments needed too.

## Record

| Period | Time | Work |
|---|---|---|
| 2026-10-26 to 2026-11-17 | 40 h (estimate) | md metadata, db engines, pool and adapters, SQL analyzer, QSelect, QInsert, QDelete, QUpdate, tests |
| 2026-11-17, from 08:20 | 0.25 h | time tracking, README updated, review of the old batch classes |
| 2026-12-03 | 0.75 h | batches: QBatch, QInsertBatch, QUpdateBatch, QSaveBatch, QDeleteBatch, MERGE by engine, tests |
| 2026-12-03, from 16:14, and 2026-12-04 | 4 h | task package: Task, TaskGroup, TaskPool, Execution, tests; Java 25, tabs everywhere |
| 2026-12-04, from 19:42, and 2026-12-05 | 1.5 h | task package: Progress, design and review |
| 2026-12-05, from 07:48 | 1.75 h | task package: groups only, counting phase, Progress in two phases, Snapshot, key and title; Javadoc regenerated |
| 2026-12-05, from 11:22 | 1.25 h | task package: cancel from the execution, ExecutionState and final messages, TaskState, nested waiting guard, failure cause |
| 2026-12-06, from 06:07 | 4.75 h | review of the next steps, project plan: main goal, forecast system, reinforcement learning, development environment, hardware, chart images, Java development, layout rules and views; TRXApp, an empty JavaFX window; Session, connection file, catalog providers, schema check at startup; files found in the class path; analysis of the reverse metadata |
| 2026-12-09, from 18:07 | 1.75 h | project plan: library system tables and their catalog provider; CatalogProviderSYS; docking sample in lib.ui: docks in the frame, free windows of detached views, undecorated with their own bar; TestDocks; localized strings and the lazy map, design; md.Key |
| 2026-12-10 and 2026-12-11, from 18:12 | 1 h | project summary; reverse metadata: DBMetadata, the database metadata as records; missing tables created at startup; the STRINGS system table; the desktop session in Session; localized strings and LazyMap |
| 2026-12-12, from 04:58 | 4 h | sessions for a server, nothing shared; registry of sessions, the desktop one as master; users: USERS table, Session.setUser, ADMIN; logging: LOGS table, msfx.lib.log, the session log written in the background; ADRs 0001-0015 and the Architecture section of CLAUDE.md; headers, labels and titles of the system tables; STRINGS key and text lengths, string limits of the engines; keys of the metadata texts; default and locale texts in md; the catalog resolving the metadata texts through the session (Localizer, one read per table) |
| 2026-12-12, from 09:05 | 1.5 h | desktop actions and exception reporting (ADR 0019); skeleton of the desktop and the tree menu; analysis of the interfaces of IB and Dukascopy; charting data tables: servers, instruments, time frames, quotes (ADR 0020) |
| 2026-12-12, from 14:44 | 3.75 h | sources of historical quotes; test data downloaded from Dukascopy; upload of the test server (TD): reference rows and 7.5 million quotes in 12 s, each instrument from its last gap; chart view (ADR 0021): canvas layers over a slot axis, the bars read per redraw from a `BarSource` over QUOTES, pan, zoom until the series fills the band, spaces around the data |
| 2026-12-13, from 05:40 | 1.5 h | chart: logarithmic price scale by default; series chooser; price axis and time axis with the labels of the mouse; toolbar with the type of chart (line, bar, candle) and icons drawn in code (ADR 0022), Log/Lin button and scroll bar; style rules of the user interface |
| 2026-12-13, from 07:13 | 4.75 h | indicators (ADR 0023): computation apart from drawing, bars back and ahead in growing windows, popup menu, parameters as metadata and their dialog, the dialog of the chart objects that hides, shows and removes them; the trend spine, a centered Gaussian fit (ADR 0024); a bilateral variant tried and rejected (ADR 0025); localized texts as constants, the English owned by the code, keys owner first (ADR 0026); Fibonacci default periods, first field focused in forms; faint joins across empty slots; the time axis without the empty slots, chosen at opening (ADR 0027); the band of the averages, deviations against the curve (ADR 0028) |
| 2026-12-18, from 15:06 | 0.25 h | the cache of the bars of a chart, by blocks read when needed, a limit of an eighth of the heap (ADR 0029) |
| 2026-12-18, from 15:29 | 1.5 h | the Python module (ADR 0030): uv, Python 3.13, PyTorch for CUDA 13.2 on the GPU, a check and tests, setup document; the plan of a first forecast of the trend spine; analysis of the training sets: context, horizon and spine width as ratios, one model or one per instrument, H01 first; the bar under the mouse in the toolbar of the chart, its day name apart; the Sunday bars of the daily test data found |
| 2026-12-18, from 16:57, and 2026-12-20 | 3.75 h | the organization of the training explained (datasets, sets cut by position, runs, model back to Java, progress); the parameters of the trend spine; chart tools: Save image (a PNG writer without AWT) and the Ruler, a temporary measure with a table of the price and the indicator values at both ends; the first scenario fixed (EURUSD H01, w 377, C 2w, H w/4) and the calendar cut; the export of the training dataset in NumPy files with the values as known at each bar, checked exactly, in 3 s (ADR 0031) |
| 2026-12-20, from 11:16 | 1.5 h | the Python reading of the dataset, its checks and the cut of the sets, the Java values matched by an independent implementation; the first training: baselines, a convolutional model with its normalization inside, the training loop, metrics per target bar, ONNX export checked against ONNX Runtime; a first run that beat the baselines; the system redefined as a forecaster of a curve from its own points (ADR 0032), with a floor in the loss and validation within epochs, and run again; a document of how the forecast system works |
| 2026-12-20, from 17:46 | 0.75 h | the training code organized by scheme (ADR 0033): common, readers of data by kind, the forecast scheme, the data on F: by kind and scheme; runs found not deterministic on the GPU; running trainings concurrently; the plan of the training launched from TRX, Python as an engine |
| 2026-12-20, from 18:34, to 2026-12-22 | 2 h | the user interface packages by component (ADR 0034); the console of the tasks and the execution view (ADR 0035); the training launched from TRX (ADR 0036): the Python launcher with its progress lines and stop, a revisable total of the progress, the folders from the class path, the settings dialog, two runs at once; the forecast on the chart (ADR 0037): ONNX Runtime, the models of the chart's series, the forecast from a clicked bar with the periods of the training shaded, the pan into the future, the chain checked against Python |
| 2026-12-22, from 19:55, and 2026-12-23 | 2.5 h | the recommended VS Code extensions; the rule of confirming every change; the context and the horizon as factors of the width of the curve; the curve chosen at the export, the trend spine or the moving average, and σ dropped from the datasets; the generation of the forecast training data for any series of minutes or hours, cut by shares of its bars; the analysis of a forecast on the chart; the skill measured on the training period too |
| 2026-12-23, from 09:52 | 2 h | drawings on the chart (ADR 0038): nine kinds from a menu (lines, segments, a trend line, rules with their labels, a rectangle), placed with a click or a drag, selected, moved and resized by handles, removed with Del, their properties by a double-click; the analysis of a forecast far from its training data and the strategies to improve it; the conclusion that the trend spine is not the curve to forecast, and the direction of two causal curves and their waves |
| 2026-12-23, from 12:17 | 1.25 h | the least-squares strategies of curve fitting analysed (the WMA as the regression line read a third of its window back, zero lag paid with overshoot); the exponential, weighted and least-squares moving averages on the chart, in a package of the averages; a smoothing of the moving averages, a weighted average of their values |
| 2026-12-24, from 09:25 | 2 h | the forecast of an average that looks only back (ADR 0039), a second training scheme: measured first that the price held can not be beaten from the closes alone; the line by arithmetic with the weights of the average, a learned range that holds it 8 times out of 10, an optional correction with its guard, the range drawn on the chart; the bars back and the horizon as a fraction of them; one dataset of prices per series, the average chosen when training and its weights given by the library (ADR 0040); the long search for the direction of the price explained |
| 2026-12-24, from 15:48 | 0.5 h | the trend spine taken out of the datasets and the training, with the whole first scheme (ADR 0041), only an indicator of the chart now; the guide of the forecast system rewritten around the averages |
| 2026-12-24, from 16:14 | 2.75 h | the search for the direction of the price, stage 1, from the closes of other currencies, as an experiment apart from the schemes (ADR 0042): its rules written first, the method checked on planted prices, discarded for no gain; every model of an average on the chart of any series, the periods of the training not shaded any more (ADR 0043) |
| 2026-12-27 | 1 h | two indicators on trial, a WMA shifted towards the price by its mean difference with the closes or with a faster WMA; the averages measured by noise, distance to the big swings and delay, against a centered curve; the gradients of two WMAs as weights of the shift: almost no gain over a plain WMA with its smoothing |
| 2026-12-30, from 09:30, and 2026-12-31 | 6 h | the trading agent by reinforcement learning: the theory, and its first design agreed point by point (the position and its costs, the observation as an image, the actions, the reward, the training); the simulator of the simple rules in Python, launched from TRX, with the costs of each instrument in a table; the images of the chart built in Java, a class for each object, and their player (ADR 0044) |
| 2026-12-31, from 19:25, and 2027-01-01 | 2.25 h | the player of the images: the percentages of the grid in a strip at its right, the grid at round percentages with its interval chosen, more delays; the third step of the trading agent designed again: a person trades in the player in the place of the agent, with the action rules of the two orders, how it is played, and the costs estimated from real brokers, with a commission |
| 2027-01-01, from 18:22, and 2027-01-02 | 2 h | a commission in the costs of trading; the rules of a position in Java, the same as those of Python, compared trade by trade (ADR 0045); a person trades on the images in the place of the agent, in a view of its own: the sheets of the position, the orders dragged over the image, how the trade and the session are going, each session saved (ADR 0046) |
| 2027-01-02, from 08:41 | 0.25 h | the simple trading rules, the rivals of the agent, removed with their simulation from TRX; only the core of the simulator kept, to train the agent |
| 2027-01-02, from 08:54 | 0.75 h | the monkey trader, that opens at random with the orders suggested to a person, watched on the images or run to the end, in a view with a common parent with that of a person (ADR 0047); checked with 300 monkeys |
| 2027-01-02, from 09:42 | 0.75 h | the trading views of a person and the monkey: the message removed, the percentage advanced, faster delays; the two averages and the bars back chosen at the start, in the player too |
| 2027-01-02, from 14:49 | 1.5 h | the longest wait of the monkey chosen at the start; the cause of the failures of SQL Server found, the fast startup of Windows; the strategies as programs and their sessions in two tables, designed; what the library and the applications must own, analysed |
| 2027-01-02, from 17:47 | 1 h | the trading functionality moved from TRX to the library, `lib.trade`, with its own user interface, by steps and without changes in what it does (ADR 0048): its tables, the chart, the series, the rules of a position, the images, the sessions, the training, the views and the actions; the three rules between the layers checked by a test, and TRX started by another |

**Total: 108.75 h.**

## Size of the code

At the last update, 2027-01-02:

| Part | Files | Lines |
|---|---|---|
| Library and application, `java/src/msfx` | 252 | 59,400 |
| Tests, `java/src/test/claude` | 41 | 17,400 |
| Training module, `python/src` and `python/tests` | 50 | 7,000 |

Lines include the Javadoc of every member. The CMA catalog, 8,580 lines, is
generated and not counted, neither in the tests nor in its copy in the
application.
