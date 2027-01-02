# MSFX

`msfx.lib` is a Java 25 library, the base of a large internal application. It
is not a public library: closed, compile-checked designs are preferred over
extension points for third parties. Root classes (db, db.query, and later the
desktop and task concurrency packages) must be as well defined as possible.

## Layout

- `java/src/msfx/lib/util`: Properties, JSON, Copier, LazyMap (the lazy cache
  with a lock per key) and other utilities.
- `java/src/msfx/lib/md`: metadata. Types, Value, Column, ColumnList, Domain,
  Table, Index, ForeignKey, Record, Key, Catalog, CatalogProvider, and
  `Localizer`, the narrow interface through which the catalog gets the texts
  of its tables and domains in the language of the session.
- `java/src/msfx/lib/db`: DBEngine, connections, statements, result sets,
  `DBMetadata` (the database metadata as records), the connection pool
  (`db.pool`) and the adapters (`db.adapters`).
- `java/src/msfx/lib/db/query`: the query generator, one class per statement.
  `db.query.sa`: the syntax analyzer of hand-written expressions. Lexer
  (Token), Parser (Node), Validator (Clause, Analysis) and Writer, with the
  vocabulary in Keyword, Operator and Function.
- `java/src/msfx/lib/app`: `Session`: the database engines by alias, the user
  (`setUser`, ADMIN until there is a login), the working locale and the
  localized strings (`getString(Text)`), and the static
  registry of sessions by identifier; a desktop application registers its
  session as `Session.MASTER` and gets it with `Session.getMaster()`. Its
  package-private `SessionLog` and `SessionLocalizer` serve the log and the
  texts of the catalogs. `Text` (key and English text) and `LibTexts`, the
  texts of the library as constants by area; the trading has its own,
  `lib.trade.TradeTexts`, and each application too, like `app.trx.TRXTexts`.
  `app.md`: `CatalogProviderSYS`, the system tables shared by every
  application, in the schema each application gives it: `STRINGS`, `USERS`,
  `LOGS`.
- `java/src/msfx/lib/log`: `Log` (the narrow logging interface that lower
  packages receive), `Level`, `ConsoleLog` (standard error). The session's
  implementation writes to the system table `LOGS` in the background.
- `java/src/msfx/lib/ui`: the JavaFX desktop, the components shared by every
  application, one sub-package per component (ADR 0034). The root holds only the
  core: the docks (`View`, `Dock`, `DockPane`, `DockManager`, `ViewWindow`),
  `Desktop` (the frame and the reporting of exceptions), `Action` (the abstract
  action), `ActionExit`, `Forms` (the rules shared by the form dialogs, like
  the first focus).
  `ui.menu`: the tree menu, `MenuView` and `MenuOption`.
  `ui.task`: `ExecutionView`, one long execution: the progress, the console
  the tasks write with `Task.notifyConsole`, Start, Stop and Close (ADR
  0035).
- `java/src/msfx/lib/trade`: the trading, all that any trading application needs
  (ADR 0048). Three rules, checked by `test.claude.app.TestLayers`: the library
  never uses an application; the rest of the library never uses `lib.trade`; in
  `lib.trade` only `ui` uses JavaFX and the desktop. `TradeTexts`, its texts.
  `trade.md`: `CatalogProviderTrade`, its tables in the schema each application
  gives it: the charting data (`SERVERS`, `INSTRUMENTS`, `TIME_FRAMES`, `QUOTES`)
  and the costs of trading (`TRADING_PARAMETERS`); `TradeDatabase`, the engine and
  the schema that the rest receives.
  `trade.market`: `Series` (an instrument of a server in a time frame, its code
  like `TD-EURUSD-H01`), `SeriesReader` (the series with quotes), `BarSource` (the
  narrow interface of the data of a chart), `QuotesBarSource` (the one over
  `QUOTES`), `CachedBarSource` (the cache of a chart, by blocks), `Bars`, `Slots`,
  `BarSequence`, `BarsAround` (bars back and ahead), `CalendarCut` (the history
  of a series cut in training, validation and test, 70/15/15 by shares of its bars
  at whole days).
  `trade.indicator`: `Indicator`, `IndicatorData`, `IndicatorKind`, the closed
  list of the menu with the parameters of each kind as metadata;
  `indicator.averages`: `AverageIndicator` (the parent of the averages, with the
  optional band and the smoothing of the moving averages, a WMA of their values),
  `SimpleMovingAverage`, `ExponentialMovingAverage` (classic, its bars back
  where the start weighs less than a thousandth), `WeightedMovingAverage`,
  `LeastSquaresMovingAverage` (the regression line read at the last bar),
  `TrendSpine` the centered Gaussian fit, `ShiftedWeightedMovingAverage` (on
  trial); `TrainingAverage` (the average of a
  training run or of the images, its kind, period and smoothing, its indicator,
  its code, like `WMA55S5`, and the weights of the library for Python, ADR 0040).
  `trade.forecast` (ADR 0037): `ForecastModels` and `Forecaster`, the narrow
  interfaces between the chart and the models, `ForecastModel` and
  `ForecastPeriod`, `ForecastInput` (the closes known at t and the time),
  `ForecastValues` (the line, and its range if the model has one), `Forecast` (the
  curve up to t, the forecast and the curve that came later); `ModelCatalog` (the
  models of any series from the contracts of the runs, one session per model) and
  `OnnxAverageForecaster` (ONNX Runtime).
  `trade.position` (ADR 0045), the rules of a position, the same as those of the
  simulator in Python, so a change of one is made in both: `TradeReplay` (takes a
  `Decision` at a close and replays the next bar), `Position`, `Trade`,
  `OrdersChange`, `TradingCosts`, `TradingNights`, `Side`, `EndReason`;
  `TradingParameters` (the costs of an instrument, from `TRADING_PARAMETERS`).
  `trade.image` (ADR 0044), the images the trading agent sees, for the player and
  the training: `TradingImages`, the list of the objects of the images, the only
  place where one is added; `ImageParameters` (the bars back, the grid and the two
  averages, always WMA, chosen at the start); `ImageObject` (the root of the
  objects, each on its own sheet: `LineObject`, the closes or an average of the
  chart, `RangesObject`, `GridObject`, and those of the position, `EntryObject`,
  `StopLossObject` and `StopProfitObject`, children of `PositionObject`, drawn from
  an `ImagePosition`),
  `ImagePainter` (the image of a bar), `ImageScale`, `Sheet`, `Level` (a line whose
  number is shown beside the image, in `LevelStrip`, not in it) and `RangeUnit`
  (the unit, also in Python for the orders, `trading.market`).
  `trade.strategy`: `PracticeSession` (a session of a person or of the monkey over
  a series), `PracticeFiles` (its folder in `runs/trading`) and `MonkeyTrader` (a
  trader that decides at random, ADR 0047); the strategies and their sessions in
  tables go here when they are built (docs/trading-agent.md, section 9).
  `trade.training`: `TaskGenerateForecastData`, the generation of a dataset of the
  forecast, the prices of a series, named by its code (`util.NumPy` writes the
  arrays); the training in Python (ADR 0036): `TrainingFolders` (the root of the
  training data and the Python module, found in the class path), `PythonLauncher`
  (the commands and the protocol of `msfx.launcher`), `TaskPythonRun` (a process of
  the launcher followed to its end, its progress and its stop, the parent of)
  `TaskTrainModel` (a training run).
- `java/src/msfx/lib/trade/ui`: all the JavaFX of the trading.
  `ui.chart`: the chart view, its root classes. `ChartView` (with its
  toolbar), `ChartPane` (canvas layers and the mouse lines; its tools, pan, ruler,
  forecast or draw, with one hint, and with no tool selects, moves and removes
  drawings), `ChartLayer` (the public layer contract), `LineDrawer`, `PriceAxis`,
  `TimeAxis`, `BarInfo` (the time and prices of the bar under the mouse, in the
  toolbar), `ChartStyle` (shared colors, font and sizes), `ChartObjectsDialog`
  (lists the bars and the indicators, hides or shows them and removes the
  indicators); `Ruler`, the tool of the chart menu that measures from one point to
  another (a drag instead of the pan, Esc quits): a table of the bars and the
  calendar time, then the price and each line of the indicators shown, at start
  and end, with the change in price and percentage; its values and texts without
  JavaFX in `RulerMeasure`; the chart menu also saves the chart as a PNG
  (`util.Images`, no AWT); and without JavaFX, `SlotIndex` (positions of the axis
  to slots, all or only those with a bar, by `TimeAxisMode`), `TimeScale` (in
  positions, the pan going past the last bar into empty space), `PriceScale`,
  `Ticks` (round values of the price labels), `TimeTicks` (calendar labels of the
  time axis). One sub-package per kind of layer: `ui.chart.series` (`SeriesLayer`:
  line, bar or candle, `ChartType`), `ui.chart.indicators` (`IndicatorLayer`,
  `ParameterDialog`), `ui.chart.forecast` (the forecast of a model at a bar chosen
  with a click, Tools > Forecast...: `ForecastDialog`, the choice of the model, and
  `ForecastLayer`, the context, the curve, the forecast and its range),
  `ui.chart.drawings` (ADR 0038), the drawings of the menu of the chart:
  `DrawingKind` (the closed list: vertical and horizontal lines and segments,
  horizontal line from bar, trend line, vertical and horizontal rules,
  rectangle, which points each keeps), `Drawing` (a kind and two points, slot and
  price, without JavaFX, moved whole or by a point into a new one), `DrawingHit`
  (the drawing and the part under the mouse, without JavaFX), `DrawingDialog`
  (the properties of a drawing, by a double-click: its bars, its exact
  prices, Shown), `DrawingLayer` (one canvas on top of all the layers, the selected
  drawing brighter, the rules' labels with `RulerMeasure`); `ui.chart.icons`:
  `ChartIcons`, the chart icons drawn in code.
  `ui.market`: `SeriesChooser` asks for the series to chart, with `SeriesFields`
  (the three linked combo boxes, shared by every dialog that asks for a series).
  `ui.training`: `ForecastDataDialog` (the series of a dataset, of minutes or hours
  only) and `TrainingDialog` (the dataset, the average if it needs one, and the
  settings, validated by Python).
  `ui.trading`: `ImagePlayerView`, the player of the images the agent sees, over
  all the bars of a series, and `PlayerDialog`; `ImageTradingView` (ADR 0046), a
  person who trades in the place of the agent, with `PracticeBar` (how the trade
  and the session are going, in the toolbar) and `OrderLine` (an order dragged over
  the image); `MonkeyView` and `MonkeyDialog` (ADR 0047); `PracticeView`, the parent
  of the two views that trade; and what they share, `ImagePane` (the image on the
  screen), `LevelStrip`, `PlayTimer`, `PlayerIcons` and `ImageFields` (the fields of
  `ImageParameters`).
  `ui.action`: the actions, for the menu of any application: `ActionOpenChart` (it
  gives the `ModelCatalog` to the charts), `ActionGenerateForecastData`,
  `ActionTrainModel` (a pool of two), `ActionPlayImages`, `ActionTradeImages` and
  `ActionMonkeyTrader`.
- `java/src/msfx/app/trx`: the trading application, only an orchestrator of the
  library: `TRXApp` (JavaFX) opens the session, its engines and the desktop and
  builds the menu; `TRXTexts`, its own texts; its schemas are `TRX_DAT` (the
  trading) and `TRX_SYS` (the system tables); its connection file is
  `java/res/trx/cn/connections.json` (local databases only). Besides, its samples
  (`action`), the temporary upload of the test server (`action.tmp`) and the CMA
  catalog for tests (`md`). What a second application would have to copy belongs to
  the library; the library never imports from `msfx.app`.
- Files the code reads are never named by a path relative to the working
  directory: their folder is added to the class path at startup, and they are
  found with `util.Files.findFileFromClassPath`.
- `java/src/test`: manual tests, run with `main`. Claude writes its tests in
  `test.claude`, in sub-packages as needed, never as scratch files.
- `java/lib`: JDK, JavaFX and ONNX Runtime (not in Git, downloaded
  separately, see the setup guide) and the JDBC drivers. `java/doc` is
  generated Javadoc.
- `python`: the training module, managed by uv (`pyproject.toml`, `uv.lock`
  in Git, `.venv` built by `uv sync`), Python 3.13 and PyTorch for CUDA 13.2.
  The package `msfx` in `src/msfx`, organized by training scheme (ADR 0033):
  `check` (the environment and the GPU, `uv run python -m msfx.check`);
  `launcher` (the commands TRX runs, `datasets`, `validate` and
  `run`, ADR 0036) and `schemes` (the closed list of the schemes, by the kinds of
  datasets they train on); `common`, what every scheme uses: `paths` (the
  folders under the root of the training data, given with `--root`, never
  written in the code), `runs` (the run folder, its settings and report),
  `onnx` (export checked against ONNX Runtime), `schedule` (the batches, the
  validations and the latest end of a training), `factors` (the factors of
  a number of bars turned into bars half up), `progress` (the progress of a
  run told to TRX as `@msfx` lines, and its stop from the standard input),
  `scheme` (what a scheme gives to TRX: settings, validation, run); `data`,
  the readers of the datasets by kind: `manifests` (the manifest of any
  kind), `prices` (maps and checks one of the prices of a series, for any
  average); `averages`, the only scheme for now
  (ADR 0039), the forecast of an average that looks only back from the closes:
  `average` (the average of a run, its weights given by TRX, never computed
  here), `config` (the bars back a number, proposed as 4 times the period, the
  horizon a fraction of them, 1/16), `sets` (the positions and the blocks,
  without PyTorch), `batches`,
  `model` (`AverageForecaster`: the line by arithmetic, its optional
  correction, the range), `measures` (against the average held, the price
  held, and a range of fixed width, with intervals by blocks), `train`,
  `scheme`; `trading` (ADR 0044), the trading agent, for now only its
  simulator, that nothing launches yet:
  `costs`, `position` (the actions, the reasons of an end and the record of a
  trade), `market` (the bars, the unit of the orders, the nights), `simulator`
  (many episodes at once); its images are built in Java; `experiments` (ADR 0042), questions answered once, never launched
  from TRX, one package each: `direction`, the search for the direction of the
  price, stage 1, from the closes of other currencies (discarded on
  2026-12-24: no gain), its rules and results in
  [docs/direction-search.md](docs/direction-search.md): `quotes` (the mid prices
  from the files of Dukascopy, the closed period dropped as it is read),
  `samples`, `linear`, `network`, `judge` (the gain and the rules), `planted`
  (prices with a direction planted, to check the method), `stage`, `run`
  (`planted` and `real`). The portfolio comes as a package beside
  them when its work starts. The tests share small synthetic datasets of prices, with averages
  and their weights (`tests/small_averages.py`). How the whole forecast system
  works, for a reader new to it: [docs/forecast-system.md](docs/forecast-system.md);
  the design of the trading agent, with what is agreed, proposed and open:
  [docs/trading-agent.md](docs/trading-agent.md).
  Tests in `python/tests`, run with `uv run pytest`, and with
  `--root=<root>` (with the equals sign) for the real datasets. The data of
  the training lives outside the repository, in `F:\TRX_TRAIN` on this
  machine, marked by `msfx-training.json` and added to the class path of
  TRX: datasets by kind, runs by scheme. Setting up a machine:
  [docs/setup.md](docs/setup.md).

## Databases

- SQL Server (Developer Edition, local) is the development and test target.
- Oracle is supported to keep the library portable: a past port from Oracle to
  SQL Server forced rewriting more than 1800 hand-written queries. Oracle is
  not expected to be used. Keep it correct, but don't invest in Oracle-only
  features. Oracle schemas are created by the administrator, never by the
  library.
- A free database (PostgreSQL, MariaDB) may come only if the application needs
  a much bigger machine and lower licensing costs. A new adapter must then be
  a new `DBEngine.Adapter` value plus its abstract methods, with the compiler
  pointing at every place to handle.

## Architecture

Decisions are recorded as ADRs in [docs/adr/](docs/adr/README.md).

- **Modules.** Java prepares data, renders charts, talks to providers and
  shows results; Python (PyTorch) trains; data flows from Java to Python
  ([0001](docs/adr/0001-java-and-python-modules.md)). Applications live in
  `msfx.app`, never imported by the library
  ([0002](docs/adr/0002-application-package-and-library-boundary.md)), and only
  orchestrate it: all the trading, its tables, its screens and its actions, is owned
  by the library in `lib.trade`, its JavaFX only in `lib.trade.ui`, and the rest of
  the library never uses it; an application owns its connection file, its schemas,
  its menu, its texts, its samples and its temporary tools
  ([0048](docs/adr/0048-trading-in-the-library.md)). The
  Python module: uv with a lock file, Python 3.13, PyTorch for CUDA 13.2 on
  native Windows, four spaces, f-strings and Google docstrings
  ([0030](docs/adr/0030-python-environment.md)). Training datasets: a folder
  per export in `F:\TRX_TRAIN\datasets`, never rewritten, with the whole
  series in NumPy files (the bars without empty slots) and a JSON manifest with
  the calendar cut; Python cuts the sets by position, context and horizon set
  per run; the series chosen at the generation, minutes and hours only for
  now, and the cut by shares of each series' bars, 70/15/15, so instruments
  are tested on different years
  ([0031](docs/adr/0031-training-datasets.md)). The forecast is
  that of an average that looks only back, SMA, EMA, WMA or LSMA with its
  smoothing: the closes up to t in; the line by arithmetic, the weights of the average over
  the closes known and the last price held; a learned range that holds it 8
  times out of 10; an optional correction of the line, kept only if it beats
  the price held on validation, over at least 20 blocks; the bars back a
  setting and the horizon a fraction of them
  ([0039](docs/adr/0039-forecast-of-an-average-from-the-closes.md)). One
  dataset of prices per series for every average, chosen when training, its
  weights computed by the library and given to Python with the request, so
  Python has no formulas of averages
  ([0040](docs/adr/0040-one-dataset-of-prices.md)). The trend spine is not
  trained, only an indicator to read the chart: the first scheme, the forecast
  of a curve from its own points
  ([0032](docs/adr/0032-forecast-of-a-curve-from-its-points.md)), was removed
  ([0041](docs/adr/0041-no-training-of-the-trend-spine.md)). The
  training code by scheme: `common`, readers of data by kind, a package per
  scheme; runs, experiments and models as the units of work; the data on F:
  by kind and scheme ([0033](docs/adr/0033-organization-of-the-training-code.md)).
  The training launched from TRX, the only interface: Python as the engine
  of `msfx.launcher` commands, answers and progress as `@msfx` JSON lines,
  the stop through the standard input (or its end), the total the latest
  end revised at each validation, a closed list of schemes by the kind of
  the dataset, the root of the data and the module found in the class path
  and passed to Python, two runs at a time
  ([0036](docs/adr/0036-training-launched-from-trx.md)). Experiments apart from
  the schemes: never launched from TRX, their data may stay out of the
  database, their rules written before any result
  ([0042](docs/adr/0042-experiments-apart-from-the-schemes.md)). The trading
  agent, by reinforcement learning, sees only an image of the chart, built in
  Java, a class for each of its objects, and shown in a player; its
  simulator in Python: out, long or short, always with a stop
  loss and a stop profit, a decision at each closed bar executed at the next
  open, the costs in points by server and instrument in a table, every trade
  recorded to be shown on a chart, built a step at a time; the simple rules that
  were to be its rivals removed, and who it is compared with open
  ([0044](docs/adr/0044-trading-agent-and-its-simulator.md)). The rules of a
  position in both languages, in Java for a person who trades in the player, with
  the same tests; the orders moved only in Java
  until the agent moves them; a commission at the entry and at any exit, apart
  from the price filled
  ([0045](docs/adr/0045-rules-of-a-position-in-java-and-python.md)). A person trades
  on the images in a view apart from the player, without dates or prices,
  only in the training period: a decision is a draft until accepted, which
  plays the next bar; the orders dragged as scene nodes over the image; each
  session a folder in `runs/trading`
  ([0046](docs/adr/0046-a-person-trades-on-the-images.md)). The monkey, a trader that
  opens at random with the orders suggested to a person, holds until one of them
  and waits at random up to the trade by a factor chosen at the start (2 by default),
  over the whole training period, in a view with a common parent
  ([0047](docs/adr/0047-the-monkey-trader.md)).
- **Sessions.** Self-contained, nothing shared between them; a static
  registry by identifier, the desktop session as `MASTER`
  ([0012](docs/adr/0012-sessions-self-contained.md)). Desktop code uses
  `Session.getMaster()`; shared code receives what it needs, and lower
  packages get narrow interfaces
  ([0013](docs/adr/0013-reaching-the-session.md)).
- **System services** in system tables defined by `CatalogProviderSYS` in the
  schema each application gives it
  ([0005](docs/adr/0005-catalog-providers-and-system-tables.md)): localized
  strings created from the code ([0011](docs/adr/0011-localized-strings.md)),
  as `Text` constants whose English text the code owns, every key starting
  with its owner ([0026](docs/adr/0026-texts-owned-by-the-code.md)), with
  keys generated from the metadata for its texts, like
  `lib.sys.md.table.LOGS.column.LOG_ID.header`
  ([0017](docs/adr/0017-keys-of-metadata-texts.md)), resolved lazily by the
  catalog, one read per table
  ([0018](docs/adr/0018-catalog-resolves-metadata-texts.md)), users, identification only ([0014](docs/adr/0014-users-identification-first.md)),
  and the log, written in the background
  ([0015](docs/adr/0015-logging-to-a-system-table.md)).
- **Database structure.** Metadata read as records with the standard JDBC
  columns ([0009](docs/adr/0009-database-metadata-as-records.md)); missing
  tables created at startup, only on owned databases
  ([0010](docs/adr/0010-missing-tables-created-at-startup.md)); texts
  without a clear bound in the large type of every engine, `CLOB` in Oracle
  ([0016](docs/adr/0016-localized-texts-as-large-strings.md)).
- **Desktop.** A tree menu and views, no menu bar
  ([0003](docs/adr/0003-desktop-layout.md)); docks in one frame, detached views
  as free windows ([0006](docs/adr/0006-docking.md)). Functions launched by
  an abstract `Action`, whose final `execute` logs and shows the exceptions
  of `perform`, plus an uncaught exception handler on the FX thread; code
  catches only where continuing makes sense; long work through `lib.task`
  ([0019](docs/adr/0019-desktop-actions-and-exception-reporting.md)). The
  core of the desktop in `lib.ui`, each component in its sub-package
  ([0034](docs/adr/0034-user-interface-packages-by-component.md)). A view
  per long execution: the progress, a console the tasks write (a lock-free
  ring of 10,000 lines in the task package, read from a position), Start,
  Stop and Close; no pause yet; a total the tasks can revise as they go
  ([0035](docs/adr/0035-execution-view-and-console.md)).
- **Charting data.** Servers, instruments by server, a closed list of time
  frames (M01 to W01, units M, H, D, W as possible values) and one QUOTES
  table of closed bars, mid prices, the bar start in UTC, daily bars by the
  instrument's session; aligned with the interfaces of IB and Dukascopy
  ([0020](docs/adr/0020-charting-data-tables.md),
  [providers](docs/providers.md)).
- **Chart view.** Panes of canvas layers (series, indicators, objects)
  redrawn whole, the mouse lines as scene nodes on top; slot and time related
  by arithmetic; the axis in positions, every slot of the time frame or only
  the slots with a bar, chosen when the chart opens (on by default in TRX),
  the union of the slots of the series when they are superposed
  ([0027](docs/adr/0027-time-axis-without-empty-slots.md)); the data through a
  narrow `BarSource`, read per redraw through a cache per chart
  (`CachedBarSource`): blocks of 1024 slots read when first needed, runs of
  missing blocks in one read, the least recently used dropped beyond an
  eighth of the maximum heap
  ([0029](docs/adr/0029-cache-of-bars-by-blocks.md)); one
  redraw per frame; no JavaFX in the data and the scales; price scale
  logarithmic by default or linear; a price axis at the right and a time axis
  below, with the labels of the mouse; a toolbar with the type of chart (line,
  bar, candle), Log/Lin, a scroll bar that pans and shows the share visible,
  and the bar under the mouse (or the last one shown): the day with its name,
  the time and the prices, with the decimals the source gives
  ([0021](docs/adr/0021-chart-view-canvas-layers.md)). Indicators on a
  layer over the bars: computed apart from drawing, on the bars without the
  empty slots, with their bars back read in growing windows, taking part in
  fitting the price scale, installed from a popup menu of the chart (no
  toolbar of objects, which takes space from the chart), listed in a modal
  dialog of the chart objects, where any object, the bars too, is hidden or
  shown (a hidden layer is not read, and the price scale fits the layers
  shown) and the indicators are removed; the averages in a package of their
  own, SMA, EMA (classic), WMA and LSMA of the closes, with an optional
  smoothing (a WMA of their values), on the chart only for now
  ([0023](docs/adr/0023-chart-indicators.md)). The trend spine, the curve
  fitting: a centered Gaussian kernel smoother of the mean of the open, high,
  low and close, its window cut at the ends, the values of the last half window
  provisional and drawn fainter; centered indicators read bars ahead
  ([0024](docs/adr/0024-trend-spine.md)); a bilateral variant that kept the
  swings was tried and rejected ([0025](docs/adr/0025-swing-spine.md)). Every
  average has an optional band at a number of deviations of the residuals
  against the curve, over the window of the fit with its weights
  ([0028](docs/adr/0028-band-of-the-averages.md)). The forecast of a model
  at a bar chosen with a click: the models come back from Python as ONNX
  files run with ONNX Runtime in Java, the same version as Python's, their
  contract standing alone with check samples; the chart reaches them
  through narrow interfaces, given when it is opened; the pan goes past the
  last bar into empty space, the margin at the right the minimum
  ([0037](docs/adr/0037-forecast-on-the-chart.md)); every model of an average
  on the chart of any series, run on the bars of the chart, the periods of the
  training not shaded ([0043](docs/adr/0043-models-on-any-series.md)). Drawings from a menu of
  the chart, anchored to bars and prices: a click places one of one point, a
  drag one of two, with the bar or the price of the first point kept by the
  vertical and horizontal kinds; the tool ends once placed; one layer on top
  of all, outside the fit of the price scale, only it redrawn while a drawing
  is dragged; listed in the objects dialog; with no tool active, a hand over
  a drawing, a press selects it with handles, a drag moves it whole on bars
  or moves a point along what its kind leaves free, Del removes it with the
  mouse over its chart, a double-click opens its properties (the exact
  prices, Shown); living in the open chart
  ([0038](docs/adr/0038-drawings-on-the-chart.md)). Icons
  drawn in code
  with JavaFX shapes, as factories of new nodes
  ([0022](docs/adr/0022-icons-drawn-in-code.md)).
- **Utilities.** `LazyMap`, a lazy cache with a lock per key
  ([0007](docs/adr/0007-lazy-map.md)); `md.Key` keeps values as given
  ([0008](docs/adr/0008-key-values-as-given.md)); files found in the class path
  ([0004](docs/adr/0004-connection-file-in-class-path.md)).

Constraints: SQL Server is the target and Oracle stays correct, as an
exception (its `CLOB` is not compared or sorted); no mutable
static state but the session registry; startup only creates missing tables,
so column lists are settled before a table is created; DDL only with the
author's permission.

Open questions: immutability of `Value`; the md layer that builds tables from
metadata records; the "Update database" process; access control and login;
log retention and viewer; saved desktop layouts; for a server, generated
session identifiers, `getCurrent()` per request and session expiry; the
`Copier` bug with unlabelled possible values; localized labels of possible
values (TODO, keeping the strings in step with changes in the values); a
utility to fill the English texts of every table before translating;
`WITH (HOLDLOCK)` in the SQL Server `MERGE` of `QSaveBatch`; logging the
failures of tasks, kept in the task and the execution but not logged; how
the fixed rows of `TIME_FRAMES` are inserted; exiting the application with
an execution running; pause and the two-level progress of the execution
view; the gain of two training runs at a time, to measure on longer runs;
forecasts along a range of bars and several models at a time on a chart;
one model of an average trained on several instruments and time frames, a
possible enhancement of the range (docs/forecast-system.md, section 14);
the forecast of the waves, the spread of two averages; what could foresee the
direction of the price, since neither the closes of the series alone nor
those of other currencies did;
the open points of the trading agent, in docs/trading-agent.md, and the costs of
the instruments other than EURUSD;
the dates of the future bars across weekends and nights; the calendar cut
when models of several instruments are combined (per series by shares for
now); the daily bars of the test server rebuilt from the hourly ones, before
daily and weekly datasets; the drawings: saving them with workspaces, an
undo, a color per drawing, and the bars counted in the space after the last
bar.

## Design rules

- **Engine differences.** SQL that depends on the database is an abstract
  method in `DBEngine`, implemented in every adapter, with no default. Small
  local differences use a `switch` expression on `db.getAdapter()`: always an
  exhaustive expression, never a statement and never `instanceof`.
- **No design ahead.** Build only the operations the stated usage needs. When a
  gap seems to need extra machinery, first ask whether the operation causing
  it is needed at all.
- **Nothing shared.** As a global rule, no information is shared between
  sessions, although it could be: a session is self-contained, with its own
  engines, pools, caches and settings, so two sessions of one process may
  work with different databases (quality and production). The library keeps
  no mutable static state except the registry of sessions, which holds only
  references to them.
- **Reaching the session.** Functionality developed for the desktop uses the
  current session (`Session.getMaster()`). Functionality that might be shared
  between the desktop and a backend server receives the session, or what it
  needs of it, passed in. Whether it might be shared is analyzed case by
  case. Lower packages (`db`, `task`) never import `lib.app`: they receive
  narrow interfaces that the session implements.
- **md state.** The structural definition of a metadata object (name, data
  type, owner table, schema, database key) is held in fields, final where it
  can be, and read directly; all the other state lives in its `Properties`,
  non-standard values with `putObject`. Metadata is complete at definition
  time; later misuse is not guarded.
- **Table and column texts.** Every defined table has a title, and a
  description of what its rows are. Every column has a header, short or
  abbreviated, for table views, and a label, more explicit, for form views.
  A column whose meaning is not evident from its label also gets a
  description. Providers set the English texts with `set…Default`; the
  `set…Locale` versions hold the language of the session, and the plain
  getters return the locale text if set, otherwise the default.
- **Trading in the library.** All that a second trading application would have to
  copy goes in `lib.trade`, and its JavaFX only in `lib.trade.ui`; the rest of the
  library never uses `lib.trade`. The classes that need the database receive the
  `TradeDatabase`. Only trials that may be thrown away start in an application.
- **User interface packages.** `lib.ui` holds only the core of the desktop
  (the desktop, the docks and views, the actions, the rules of the forms);
  each component shared by every application, a kind of view with the classes
  that belong only to it, goes in its own sub-package: `ui.menu`, `ui.task`, later
  `ui.table`, `ui.form`. The user interface of the trading is in `lib.trade.ui`,
  with the same rule. A component reaches the core only through public
  members.
- **Icons** are drawn in code with JavaFX shapes, never taken from libraries
  or image files: each icon is a method that creates a new node, designed on
  a 16 by 16 grid, with muted colors.
- **User interface rendering.** What is many and changes together (bars,
  indicators, axis labels) is drawn on canvases, redrawn whole; what is few
  and moves on its own (the mouse lines, the labels of the mouse) is scene
  nodes, so moving them redraws nothing else. Events only mark a view to
  redraw; it redraws at most once per frame.
- **User interface colors.** Low contrast, muted colors. A toolbar is a shade
  of the background of its view: a bit lighter on a dark view, a bit darker
  on a light one. Controls take their colors from looked-up colors (`-fx-base`
  and the colors of lists, selection, focus and marks), all shades of the
  background. Colors are constants in one place per component (`ChartStyle`)
  until themes and configurations are discussed. Text of axes and labels:
  the smallest readable size (11 pixels).
- **Form dialogs** open with the focus on their first field and its text
  selected, so typing replaces it, set with `Forms.focusFirst` once the
  dialog is shown.
- **Localized texts** are `Text` constants of key and English text, one per
  key, in `LibTexts` for the library, `TradeTexts` for its trading and the texts
  class of each application (`TRXTexts`), in inner classes by area; never literals in a
  call. The code owns the English text: changing it in the constant updates
  `STRINGS`. Keys always start with their owner: `lib.` for the library
  (`lib.execution.start`), `lib.trade.` for the trading
  (`lib.trade.chart.objects`), the application's prefix (`trx.menu.exit`); the
  generated metadata keys start with the owner-first namespace of their
  provider, then `md` (`lib.sys.md.table.LOGS.title`, `lib.trade.md.table.…`).
- **md equality.** By value, never by reference: front and back ends may
  exchange metadata. Only the database structure is compared: a domain by name
  (ignoring case) and data type, a column by name, data type and table, a
  table by database key, schema and name (ignoring case). Behaviour,
  validation and user interface properties are not compared.
- **Tables are md objects.** A `Table` is either defined by the application or
  read from the database through `DatabaseMetaData`. Query classes take md
  objects (`Table`, `Column`, `Index`), never names, and validate that they
  belong to the table.
- **Query classes.** Members are private and final, validated in the
  constructor, with no getters, except the parts a caller needs to build the
  query (like `QSelect.getWhere()`). `toSQL()` is private. Parts (`QFrom`,
  `QWhere`, `QJoin`, `QGroupBy`, `QOrderBy`) are created only by their
  statement and share its `QFrom`. Every query class and part has a public
  `toString()` (abstract in `QBase`) with the SQL built so far, for debugging
  and to paste into an SQL editor; it is the last method of the class.
- **DDL** writes only the logical definition: no tablespaces, `ONLINE`,
  `FILLFACTOR` or other physical options, and no ASC/DESC in indexes.
  SQL Server defaults are named constraints `DF_table_column`.
- **Transactions** group only INSERT, UPDATE and DELETE. DDL and SELECT always
  run on their own pooled connection. A future `QTransaction` will chain DML
  statements through a package-private `execute(DBConnection)`.
- **Nulls.** Numbers and booleans are never null. Oracle stores `''` as NULL,
  so Oracle STRING columns get no NOT NULL and no `DEFAULT ''`. Null checks in
  SQL go through `DBEngine.isNull` and `isNotNull`.
- **Exceptions.** Each layer throws the checked exception of its context
  (`SQLException` in db) and translates other checked exceptions into it,
  keeping them as the cause. Never catch `Throwable` or `Error`. Don't wrap a
  `RuntimeException` (it is a bug, let it pass) nor an exception already of
  the context type. When wrapping an `InterruptedException`, set the
  interrupted flag again with `Thread.currentThread().interrupt()`. Callbacks
  written by the caller may throw `Exception`; the method that calls them
  translates around the call only.
- **Swallowed exceptions.** When an exception can't be propagated (a timer
  that must keep running, a cleanup hook after the work), it is never ignored
  silently: catch it and write it to the log, `log.error(source, message,
  exc)`, the log of the session or the one the object received. Only the end
  of the logging chain (the writer of the session log) prints to the
  standard error.

## Code style

- English is the lingua franca of the development: names in the code,
  comments, Javadoc, documents, commit messages, and the texts of md
  definitions (titles, headers, labels, descriptions, labels of possible
  values), which are the English defaults of the localized strings.
- Apache license header, `@author Miquel Sas`, Javadoc on every member.
- Indentation: tabs everywhere in Java, never spaces.
- Python follows the rules that fit it, with its own customs where they
  differ (ADR 0030): four spaces, never tabs; f-strings instead of the
  `StringBuilder` rule; Google-style docstrings (`Args:`, `Returns:`) on every
  module, class and function and type hints on every signature; the Apache
  header as `#` comments and `Author: Miquel Sas` in the module docstring;
  ruff lints and formats (120 columns); locals before use, as in Java.
- Line length, as the Eclipse formatter in VS Code sets it: code up to 120
  columns; comments (Javadoc, block and `//` lines) up to 80 columns counted
  from where the comment starts, not from the margin. Comments are written as
  full paragraphs wrapped at that width, so the formatter never has to split
  them; consecutive `//` lines are one paragraph, rewrapped as a whole.
- Text is always composed with a `StringBuilder`, one append per piece, even for
  short compositions and exception messages. Never `+` or `+=`.
- Initials keep their case in identifiers: `toSQL`, `DBEngine`, `getDBEngine`,
  `getURL`, `JSONObject`. Naming conventions give way to readability.
- An external name used in an identifier (a table, a column) keeps its own
  form, separated by an underscore instead of camel case: `table_WC_VADJ_ART`.
- Switches use the old colon labels (`case X:`), never arrows (`->`), for
  readability and step-by-step debugging. Over an enum, write a switch
  expression with `yield` and no `default`, so the compiler checks that every
  constant is handled; assign it to a local before returning it. When each
  constant leads to an action, the expression yields a `Runnable` (one call to
  a private method per constant), run after the switch.
- Code is written for step-by-step debugging: each call whose result matters
  goes to a local variable before it is used, instead of being nested in
  another expression (`qprod = getQuantity(); mprod = getAmount();
  pprod = Numbers.zdiv(mprod, qprod);`, not one line). Lambdas are assigned to
  a local before they are passed, not written inline in the call.
- A general function needed inside a class, likely to be needed again, goes to
  its utility class in `util` (numbers in `Numbers`, strings in `Strings`, and
  so on), not as a private method. Utility classes grow only as needed.
- Methods not yet implemented throw
  `new UnsupportedOperationException("Not implemented yet")`.

## Workflow

- Every change asks for confirmation first, not only code: files, settings,
  installs, the editor and the machine environment, folders outside the
  repository. Claude states exactly what it will do, where, what else comes
  with it (dependencies, generated files) and how to undo it, then waits for
  a yes. A question like "Can you…?" is a question, not a go.
- The user asks for analysis first on design questions, then says to implement.
  Always ask before coding: comment the proposal and wait for the go;
  answering the open points is not a go. Small changes the author asks to
  develop directly are the exception.
- A decision of the author that can be read two ways is stated back in its
  reading before building on it.
- Don't time queries or reads on the local SQL Server to choose a design: it
  is fast enough for a long time; choose the simplest code, and measure only
  if the author reports slowness.
- Visual changes are checked before handing them over: the component is
  rendered off screen (a JavaFX snapshot saved as an image) and looked at.
- Every architecture decision gets an ADR in `docs/adr/` (context, decision,
  alternatives considered, consequences), listed in `docs/adr/README.md`, and
  the Architecture section above is updated: its summary, constraints and
  open questions.
- Don't commit unless asked. The test password is for a local development
  database and may be committed; production credentials (client databases,
  through a VPN) must never be in the code or the repository.
- Don't run DDL against a database without permission.
