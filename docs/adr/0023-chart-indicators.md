# 0023. Chart indicators: computation and layer, bars back in growing windows

- Date: 2026-12-13
- Status: Accepted (first indicator: the simple moving average)

## Context

After the chart itself, the next layer is the indicators on the series of
bars, drawn on a canvas over the bars in the same pane: averages, zigzags, the
curve fitting. Many indicators need some bars before the first visible one to
give it a correct value, the bars back (an average of 30 bars needs the 29
before). The number of indicators will grow, so the chart package needs an
organization. What the training data will contain is decided later, after
exploring the chart; it is not considered here.

## Decision

- **Packages.** The root data and drawing classes stay in `lib.ui.chart`
  (view, pane, layer base, scales, axes, style, `BarSource`, `Bars`,
  `LineDrawer`); each kind of layer gets a sub-package: `ui.chart.series`
  (`SeriesLayer`, `ChartType`) and `ui.chart.indicators`; later
  `ui.chart.objects`. The layer contract (`ChartLayer`) is public with
  protected methods, implemented in the sub-packages and called by the pane.
- **Computation apart from drawing.** `Indicator`, the root, computes one or
  more lines from a `BarSequence`, the bars without the empty slots, into an
  `IndicatorData`, one `double[]` per line, NaN where there is no value; no
  JavaFX, so it is tested without a user interface. `IndicatorLayer` draws an
  indicator; each implementation, like `MovingAverage`, is a subclass of
  `Indicator`.
- **Bars, not slots.** An indicator works on the sequence of bars: an average
  of 30 bars averages the last 30 bars, whatever empty slots lie between
  them. Its values sit at the slots of their bars; the lines break where
  there is no value, and join across empty slots (weekends, nights, missing
  bars) by faint curves (`LineDrawer`, also for the line chart of the
  series): each leaves the last point in the direction of the line and
  reaches the next in the direction the line goes on, with bends of at most
  12 pixels and a third of the gap, straight between them, so it invents no
  movement where there are no data. A straight join looked flat across a
  weekend of an intraday chart. Removing the empty slots from the time axis,
  asked when the chart is opened, is the other answer, to analyze; the joins
  stay for the gaps it keeps (superposed series with other sessions, missing
  bars).
- **Bars back in growing windows** (`BarsAround`, first named `BarsBack`):
  read twice the bars back in slots before the visible range, and double the
  window until it holds enough bars or reaches the first bar of the series.
  The bars without enough history get no value. The bars ahead of a centered
  indicator are read the same way after the range
  ([0024](0024-trend-spine.md)).
- **Each indicator layer reads its own bars** on each redraw, as the series
  layer does, with no cache (since [0029](0029-cache-of-bars-by-blocks.md),
  through the cache of the chart).
- **Indicators take part in fitting the price scale** with their visible
  values, so an overlay never runs off the pane.
- **Installed from the menu of the chart**, a popup opened with the secondary
  button over the pane, rather than a toolbar of objects, which would take
  space from the chart: Indicators, with one item per kind. The kinds are a
  closed list, the enum `IndicatorKind` (the localized name and the factory
  of each kind as exhaustive switches), so adding an indicator is adding a
  constant. Each installed indicator takes the next color of a palette of
  muted colors. The pan moves with the primary button only.
- **The objects of the chart listed in a modal dialog** (`ChartObjectsDialog`,
  first `InstalledDialog`, which listed only the indicators), opened from the
  menu entry "Chart objects". The first row is the bars of the series: the
  icon of the type of chart and the title of the view. Then one row per
  indicator, in the order installed: a square of its color and its name (the
  localized name of the kind followed by the values of its parameters in the
  order of their columns, "Simple moving average 34").
  Every row has an eye, an icon drawn in code, that hides or shows its object
  at once, the row dimmed while hidden; the rows of the indicators also have
  a trash that removes them, the row disappearing and the dialog fitting the
  rest. The bars are never removed. The palette keeps its turn, so a removed
  color is not given to the next indicator. The name is the place for editing
  the parameters later.
- **Hiding is part of the layer contract** (`ChartLayer.isShown`): a hidden
  layer is neither read nor drawn, and the price scale fits only the layers
  shown, so with the bars hidden the curves fill the pane. New indicators
  are shown; the hidden state is not kept when the chart closes, which waits
  for the saved layouts.
- **Parameters described with metadata.** Each kind gives its parameters as
  a `ColumnList` (type, label with `set…Default`, default value), validates
  their values as a `Record` (`validate`, a localized problem or null) and
  creates the indicator from them (`create`), all exhaustive switches over the
  kinds. Choosing a kind in the menu opens `ParameterDialog`, built from the
  columns (integers for now), its first field focused with the text
  selected, which keeps itself open with the message of a problem; the forms
  built from metadata will take its place without changing the indicators.
  The default periods are Fibonacci numbers, the author's preference: 34 for
  the moving average and the trend spine.

## Alternatives considered

- **A row-limited query** for the last N bars before a time: exact in one
  read, but it needs row limiting in `QSelect` (`TOP`, `FETCH FIRST`), an
  abstract method in `DBEngine`.
- **Bars back in slots**: wrong across weekends and holidays.
- **One read shared by all the layers**: fewer reads, more code; not needed on
  the local database.
- **The indicators in a package outside the user interface**, for the
  training data: not considered at this step.
- **A parameter class of our own**: simpler today, but a second way to
  describe values next to the metadata, and no path to the forms built from
  metadata.
- **The installed objects as a submenu** of the menu of the chart, with a
  trash per item: everything in the popup, but less room for the actions to
  come; the author chose the modal dialog. Short names ("SMA 30") were also
  set aside for the long ones.
- **Hidden layers kept in the fitting of the price scale**: toggling an
  object would change only what is drawn, which compares better, but the
  smooth curves alone would use little of the pane.

## Consequences

- Each indicator adds one read per redraw, of the visible bars and its bars
  back; cheap indicators cost nothing, expensive ones (the curve fitting) need
  their own analysis.
- Indicators whose last values change with new bars (a zigzag, a centered
  fit) are fine on screen; whether they suit the training images is decided
  later.

## Note, 2026-12-23: the moving averages, a package of their own

- **More averages**, to compare on the chart the causal curves of the next
  forecast (see [forecast-system.md](../forecast-system.md), section 10):
  the exponential (EMA), the weighted (WMA, the weights falling in a straight
  line into the past) and the least-squares moving average (LSMA, the
  regression line of the window read at its last bar, computed as three times
  the WMA less twice the SMA), all of the closes, with the band of
  [0028](0028-band-of-the-averages.md): the WMA's weighted as the average, the
  LSMA's with the same weight for every bar, as in the regression, since its
  weights as an average are negative in the oldest third of the window.
- **The EMA is the classic one**: the recursion from the first close the
  chart reads. Since each value depends on every bar before it, it declares
  as bars back those after which the weight of that first close falls below a
  thousandth (118 for a period of 34): the start is not seen, and a reading
  from another bar moves the values by less than a thousandth of the gap
  between that close and the average. Cutting the weights there and
  normalizing them, exact and final at each bar, was set aside by the author
  for the classic form.
- **A package for the averages**: `ui.chart.indicators.averages` holds
  `AverageIndicator`, `SimpleMovingAverage` (formerly `MovingAverage`),
  `ExponentialMovingAverage`, `WeightedMovingAverage`,
  `LeastSquaresMovingAverage` and `TrendSpine`; the root of `indicators`
  keeps what every indicator shares. The constants of `IndicatorKind` keep
  the initials (SMA, EMA, WMA, LSMA), the classes the whole names, so a
  constant and a class never share a name.
- **Only on the chart for now**: the generation of the training data still
  offers the trend spine and the SMA (`TrainingCurves.getKinds()`).
- **A smoothing for the moving averages**, a parameter of the four (one by
  default, at least one): a second pass, always a WMA of that many bars of the
  values, whatever the average. Its weights are all positive, so it adds no
  overshoot; it adds the least lag of those averages, (m − 1)/3 bars; its
  weights fall to nothing at the old end, so no jump when a bar leaves. A
  smoothing of one is the values themselves, no special case. The band uses
  the weights of the fit and of the smoothing combined, how much each close
  counts in the smoothed curve; the bars back grow by the smoothing less one.
  It helps the LSMA, rough since its oldest weight is about −2/n, and the
  EMA, moved by a single bar; a WMA of 377 is already smooth, and a smoothing
  of 13 only moves it 4 bars later. The trend spine has none: a second pass
  on a centered Gaussian would only add lag. Set aside: a second pass of the
  same kind (an LSMA of an LSMA doubles the overshoot), an SMA (more lag and
  hard edges).
