# 0022. Icons drawn in code

- Date: 2026-12-13
- Status: Accepted (first icons: the types of chart)

## Context

The chart view gets a toolbar, and its first control, the type of chart
(line, bar or candle), shows icons rather than text. Icons could come from
libraries or image files, but the author prefers not to depend on icon sets:
they must be found, licensed and matched in style, and bitmaps blur with the
display scaling of Windows (125 %, 150 %).

## Decision

- **Every icon of the user interface is drawn in code** with JavaFX shapes
  (`Line`, `Polyline`, `Path`, `Rectangle`), not taken from libraries or
  image files.
- **An icon is a factory**: a method that creates a new node on each call, at
  a given size, since a node can be in only one place of the scene (a combo
  box shows the same icon in its button and in its list).
- **Designed on a grid of 16 by 16 pixels**, the usual toolbar size, scaled
  to the size asked, with the lines at the middle of the pixels so a line of
  one pixel is sharp; each icon is a group over a transparent square of its
  size, so all icons have the same bounds.
- **Muted colors, without high contrast**, as parameters of the code.
- **Where they live**: next to their component, the chart icons in
  `lib.ui.chart.icons` (`ChartIcons`); helpers shared by several sets move to
  a common package when a second set needs them.

## Alternatives considered

- **Icon libraries** (fonts or sets): a dependency, a foreign style, and
  licensing.
- **Image files** (PNG): blur when the display is scaled, colors fixed.
- **`SVGPath` with path strings**: as sharp, but the strings are hard to read
  and change.

## Consequences

- Each new icon costs a few lines of code, and its style stays consistent with
  the rest.
- Icons follow the colors of the code; when colors and themes are discussed,
  they become parameters of the theme.
