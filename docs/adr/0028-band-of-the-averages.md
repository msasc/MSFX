# 0028. A band of deviations against the curve for every average

- Date: 2026-12-13
- Status: Accepted

## Context

The second part of the curve fitting: a band around the trend spine of a
number of standard deviations, to see how far the price strays from the fit.
The author wants it as an option of the indicator when it is installed, and
for every average, not only the trend spine. The deviation is measured
against the indicator, over the bars of the indicator: with the fitted price,
the window of the fit is the right one; another window would need another
fit.

## Decision

- **A parent of the averages**, `AverageIndicator`: an indicator that fits a
  price with a weighted average over a window, the moving average (the close,
  equal weights over the last N bars) and the trend spine (O+H+L+C)/4, the
  Gaussian weights over a centered window). Each gives its window, its
  weights, its price and its fit; the parent adds the band.
- **The deviation against the curve**: at each bar, the square root of the
  weighted mean of the squared residuals, the price less the fit at the same
  bar, over the window of the bar with the weights of the fit. A price on the
  curve, as a straight line, gives a band of no width, and a trend alone does
  not widen it. The lines are the fit plus and minus a number of deviations.
- **The cost**: the fit at the edges of a window needs its own window, so
  with the band an average reads twice its bars back and ahead, and at the
  end of the series its band stays provisional over twice the bars of the
  fit. The indicators tell the layer, line by line, whether a line is a band
  (`isBand`, drawn fainter, `ChartStyle.BAND_OPACITY`) and how many of its
  last bars are provisional (`getProvisionalBars`).
- **Parameters**: the period, a check box for the band, off by default, and
  the deviations, a decimal number, 2.0 by default, written with a point or
  a comma. The band uses the period of the indicator, never asked. The
  parameter dialog gains check boxes and decimal fields. The name of an
  installed average shows the band: "Trend spine 34 ± 2.0σ".

## Alternatives considered

- **The spread around the value at the bar** with the weights of the fit:
  Bollinger bands exactly for the moving average, and no more bars, but a
  trend widens the band even when the price follows the curve, and a band
  meant to show how far the price strays from the fit would show the trend.
- **A window of its own for the band**: the deviation would then be measured
  against a fit of another window.
- **The highs and lows** instead of the fitted price: a wider band holding
  the wicks; the author chose the fitted price.
- **A fill between the lines**: later, if wanted.

## Consequences

- The band of a trailing average is wide in trends: the closes stray from a
  curve that lags. The band of the centered trend spine stays close to it.
- A new average gets the band by extending `AverageIndicator`.
- Whether the band feeds the training data is decided with the training.
- With 2.0 deviations the author sees a Bollinger-like behaviour: a touch of
  the upper line tends to be followed by a move to the lower one. On the
  history of the centered trend spine part of it is built in, since the band
  at a bar knows the bars after it; live, at the end of the series, the band
  is provisional and moves. A fair measure replays the past with the values
  known at each bar, the provisional ones; with the trailing moving average
  the history is already what was seen live. To be done with the statistical
  utilities, a later stage (author, 2026-12-13).
