# 0038. Drawings on the chart

- Date: 2026-12-23
- Status: Accepted (stage 1: placing and listing; stage 2: selection, moving
  and Del; stage 3: properties; all 2026-12-23)

## Context

Looking at the forecasts of the models (ADR 0037), the author needs to mark on
the chart what a result shows, and send the image, so that what is meant is
seen at once: a level, a swing, the span of a move, the bars between two
points. ADR 0021 foresaw a layer of objects on top of the indicators. The
author asked for a first set of drawings: vertical and horizontal lines and
segments, a horizontal line from a bar to the right (a support or resistance
from the bar where it appears), a trend line between any two points, and two
rules that measure, one in price and one in time.

## Decision

- **A Drawings menu** in the menu of the chart, beside Indicators and Tools,
  with a closed list of kinds (`lib.ui.chart.drawings.DrawingKind`): Vertical
  line, Vertical segment, Horizontal line, Horizontal line from bar,
  Horizontal segment, Trend line, Vertical rule, Horizontal rule, and
  Rectangle (added the same day at the author's request: a zone between two
  opposite corners, its inside filled translucent so the bars still show,
  taken by its border so its inside is left to the pan). Adding a kind is
  adding a constant, the compiler pointing at every switch.
- **Anchored to bars and prices**, not to pixels: each drawing keeps two
  points, a slot and a price each (`Drawing`, without JavaFX), so it follows
  the chart when it pans or zooms, may lie in the empty space after the last
  bar, and goes into the image saved from the chart.
- **Placing**: choosing a kind activates its tool, with its hint in the
  toolbar and the lines of the mouse in the color of the drawings. A drawing
  of one point is placed with a click (a drag still pans); one of two points
  with a drag from the first point to the second, drawn fainter while it
  moves. The vertical segment and rule keep the bar of the first point, the
  horizontal segment and rule its price, so a shaky hand still draws exact
  lines; the trend line keeps nothing. The price is where the mouse is, not
  snapped to the bar. The tool ends once the drawing is placed; Esc ends it
  before; a click with a drawing of two points places nothing.
- **One canvas layer for all the drawings** (`DrawingLayer`), always on top
  of the other layers, redrawn whole like them; while a drawing is dragged
  into place, only this layer is redrawn, at most once per frame. The
  drawings take no part in fitting the price scale: a line far from the bars
  would squash them.
- **The rules write their labels** in boxes like those of the ruler, with its
  arithmetic (`RulerMeasure`): a vertical rule, the price at each end and the
  change from the first to the second, in price and percentage, in the color
  of a move up or down; a horizontal rule, the time of the bar at each end,
  and the bars and the calendar time between them.
- **The objects dialog** lists every drawing, the name of its kind and its
  points, with the eye that shows or hides it and the trash that removes it.
- **One muted color** for all the drawings (`ChartStyle.DRAWING`), apart from
  the bars, the forecast and the ruler, until themes and configurations.
- **They live in the open chart**: closing it loses them. Saving them belongs
  to saved workspaces, later; an image keeps them meanwhile.
- **Selecting and moving** (stage 2), only with no tool active, so a tool
  keeps its clicks. The mouse touches a drawing within 4 pixels of its line,
  by the shape of its kind, and a point of a drawing of two points, its
  handle, within 6 (`DrawingHit`, without JavaFX); the labels of the rules are
  not touched, only their segments; of several, the one drawn last wins, and
  the handles of the selected drawing come first. Over a drawing the cursor is
  a hand. A press selects it: drawn brighter and thicker, with a square handle
  at each point, scene nodes over the canvas. A drag of its line moves it
  whole, by the positions of the time axis the mouse moved, so it stays on
  bars and keeps its shape, and by the same pixels in price; a drag of a
  handle moves that point along what its kind leaves free: a vertical segment
  or rule only in price, a horizontal one only in bars, a trend line freely;
  the point of a drawing of one point is its line. Each step of a drag starts
  from the drawing as it was at the press, so roundings do not add up; a
  drawing moved is a new one in the place of the old. Del removes the
  selected drawing, only with the mouse over its chart, so another chart of
  the same window keeps its selection, and never while a text field has the
  focus; Esc, a press elsewhere, choosing a tool, hiding or removing it clear
  the selection. A press elsewhere still pans.
- **Properties** (stage 3): a double-click on a drawing, no tool active,
  opens a dialog (`DrawingDialog`) titled with its kind: its bars as the time
  of each, not edited, since a drag places them on bars; its prices, none for
  a vertical line, one for the drawings at a price (both points take it), two
  for the vertical segment and rule and the trend line, written with the
  decimals of the series and typed with a decimal point or comma; and Shown.
  OK checks that each price is a number greater than zero, the logarithmic
  scale showing only positive prices, and keeps the dialog open with the
  message of a problem. The drawing changed takes the place of the old one,
  still selected if it is shown. Which bars and prices each kind tells is
  part of the closed list (`DrawingKind.getBarCount`, `getPriceCount`).

## Alternatives considered

- **A scene node per drawing**: they move on their own only while being
  edited; placed, they change with the chart like the other layers, and a
  canvas keeps one rule for them all.
- **Two clicks for two points**: allows a pan between them, but slower than a
  drag, which the ruler already uses.
- **The tool active until Esc**, to draw several of the same kind: one
  drawing per choice to start; it can change if the author misses it.
- **The price of a click snapped** to the open, high, low or close of the bar:
  where the mouse is, to start.
- **A generic segment besides the trend line**: the trend line is the free
  segment; extending to the right is the job of the horizontal line from a
  bar.
- **Saving the drawings in a table now**: a change of the database for a need
  not yet there.

## Consequences

- No undo: a drawing removed with Del is drawn again.
- A color or a line style per drawing would come with themes and
  configurations; the bars are not typed, only dragged.
- A horizontal rule, like the ruler, counts the bars that exist: in the empty
  space after the last bar it counts none, though the time between its ends
  is given.
- The image of a chart, saved from its menu, carries the drawings: the way to
  show the author's reading of a result.
