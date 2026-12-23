# 0021. Chart view: canvas layers over a slot axis, bars read per redraw

- Date: 2026-12-12
- Status: Accepted (first stage: one pane, the bars of one series); every
  slot shown only when the chart is opened so, see
  [0027](0027-time-axis-without-empty-slots.md); the bars kept in a cache by
  blocks, see [0029](0029-cache-of-bars-by-blocks.md); the pan goes past the
  last bar into empty space, the margin at the right the minimum, see
  [0037](0037-forecast-on-the-chart.md); the objects on top, the drawings, one
  layer for them all, see [0038](0038-drawings-on-the-chart.md)

## Context

The chart view is the first complex view of the desktop, and the screen side
of the charting module that will later render images for the training (plan
4.3). It lives in the library, `lib.ui.chart`, while the quotes are in a TRX
table. JavaFX can't hold a scene node per bar, line or object: a chart shows
thousands of bars and redraws them on every pan and zoom.

## Decision

- **Canvas layers.** Each pane of a chart is a stack of canvases, transparent,
  drawn in order: first the series (bars, preferably, or lines of the close or
  candles), then the indicators, then the other objects (supports,
  resistances). A layer is redrawn whole on every pan, zoom or resize.
- **The mouse on top, as scene nodes.** The last layer is the mouse: a
  vertical and a horizontal line (or a cross), scene nodes that move without
  redrawing the canvases.
- **Panes.** A chart is a stack of panes sharing the time axis; some
  indicators need panes apart, and the axes get panes of their own.
- **All the slots of the time frame are shown**, with or without a bar
  (weekends, non-trading hours). Slot *i* starts at a fixed origin plus *i*
  periods, so slot and time are related by arithmetic. The origin is Monday
  1970-01-05T00:00Z, so weekly slots start on Mondays. Times are milliseconds
  since the epoch, in UTC.
- **The application provides the data through a narrow interface**,
  `BarSource` (the period, the time of the last bar, the bars of a range),
  as `Log` and `Localizer` do. TRX implements it over QUOTES.
- **No cache.** Each redraw reads only the visible range from the source. On
  the local database a usual view reads in 1-2 ms, and a fully zoomed-out one
  (19,200 slots) in 7-14 ms. A cache comes back only if the database moves to
  a remote host.
- **Data as `double[]`**, one array per value, NaN in an empty slot: open,
  high, low and close for bars; one array for a line indicator, three for a
  channel.
- **Scales as objects.** A time scale (the slot at the left edge, fractional,
  and the width of a slot) and a price scale per pane, linear or logarithmic,
  logarithmic by default (equal percentage moves, equal heights), switched
  with a Log/Lin button of the toolbar. Layers only call them. A logarithmic scale shows only positive values, so a pane whose
  values can be zero or negative uses the linear one.
- **Spaces around the data**, always kept empty, a percentage of the canvas:
  at the top and the bottom of a pane, 5 % each, with the price range fitted
  between them; at the left and the right, 2 % each, the layers clipped to
  the plot band between them. The chart opens with the last bar at
  the right edge of the band, and the pan stops when the first bar reaches
  the left edge or the last bar the right one.
- **Zoom out until the whole series fills the band**; the cost of reading
  millions of bars when zoomed far out is accepted (EURUSD M05, 1.8 million
  bars, about 0.7 s per redraw).
- **Types of chart**, a closed list: line (of the closes), bar and candle,
  drawn by one series layer; candles become bars when the slots are too
  narrow for a body, and every type becomes pixel columns below a pixel per
  slot. Bars by default; chosen in a toolbar on top of the view, a shade of
  the background (a bit lighter on a dark chart, darker on a light one), with
  icons drawn in code ([0022](0022-icons-drawn-in-code.md)).
- **A scroll bar in the toolbar**, taking the rest of its width (the control
  that grows or shrinks when others are added), rather than under the time
  axis, which would take height from the chart: it pans the chart, and its
  thumb is the share of the slots of the series visible. The toolbar is a row
  of controls, not a JavaFX tool bar, which does not let a control grow.
- **Axes** in panes of their own, canvases redrawn with the chart, each with
  the label of the mouse as a scene node in a box with a border: the price
  axis at the right, with round values and a width that fits its labels and
  the label of the mouse, not resizable; the time axis under the chart,
  with round calendar boundaries in UTC (two lines intraday, the day on the
  first label of each day and the time; one line daily, the day; yy/mm for
  weekly charts; the year on the first day of a quarter).
- **One redraw per frame.** Events only mark the pane, and an animation timer
  redraws it when marked, reading the visible slots in every layer, fitting
  the price scale to their prices, then drawing.
- **Drawing.** All the bars of a color in one path, stroked once; with slots
  narrower than a pixel, one line per pixel column, so the cost depends on
  the width and not on the number of bars; lines at the middle of the pixels
  so they are sharp.
- **No JavaFX in the data and the scales** (`BarSource`, `Bars`, `Slots`,
  `TimeScale`, `PriceScale`), so they are tested without a user interface
  and the future off-screen renderer for the training can reuse them.
- **A dark background** to start; colors are parameters of the layers, never
  part of the data, and their configuration comes later.

## Alternatives considered

- **Scene nodes per bar** (paths, lines): not affordable in JavaFX for
  thousands of bars.
- **Only the slots with bars**, closing the gaps: a lookup between bars and
  times, and charts of different instruments wouldn't line up.
- **A cache of blocks of slots**, or the whole series loaded at opening:
  needed for a remote database, of no gain on the local one, and more code.
- **One canvas for everything**: the layers can't be shown, hidden or redrawn
  apart, and they wouldn't map to the channels of the training images.
- **The mouse lines drawn on a canvas**: every mouse move would redraw it.
- **Redrawing on every event**: several redraws per frame while dragging.

## Consequences

- Each redraw runs a select per series, including building it through the
  syntax analyzer. If dragging stutters, it is measured before anything is
  added.
- Mixing time frames in one chart is left out; it will be analyzed if needed.
- Logarithmic steps of the price labels, a display time zone, indicators, objects,
  several panes, colors and saved configurations come in later stages.
- A failure reading the data stops the redraws of the pane and is reported on
  the desktop, once.
