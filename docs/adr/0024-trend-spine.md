# 0024. Trend spine: a centered Gaussian fit, provisional at the end

- Date: 2026-12-13
- Status: Accepted (first version, without the band)

## Context

The curve fitting is the most important indicator of the project: the author
expects forecasts on a fitted curve to be more accurate than on the cloud of
open, high, low and close, or on the line of the closes. The fit is centered,
it uses bars before and after each bar, and the author excluded polynomials
and splines. Later enhancements will build on it, the first one a band
of two standard deviations around the fit. How it feeds the training is
decided later; Python is not considered here.

A centered fit has no complete window at the end of the series: its last
values change as new bars come, and charting programs that fit this way
usually redraw them without saying so.

## Decision

- **A Gaussian kernel smoother**, named the trend spine (`TrendSpine`, kind
  `TREND_SPINE`, "Trend spine" in the menu): the value at a bar is the mean
  of the prices of the bars of its window, weighted by a Gaussian bell. The
  period is the number of bars of the window: half the period at each side
  (an even period is taken as the next odd one), and the standard deviation
  a sixth of the window, so the weights fall to about one percent at its
  ends. One intuitive parameter, the width.
- **The price fitted is always the mean of the open, high, low and close**,
  (O+H+L+C)/4, with no parameter. The author tried the close, (O+C)/2 and
  (H+L)/2 side by side and saw nearly no difference: a window of dozens of
  bars averages away what differs inside a bar. The mean of the four is the
  steadiest estimate of the level of a bar, which matters for short periods
  and for a band of deviations around the fit; a spike of the high or the
  low counts a quarter; and it stands for the middle of the bar, where the
  line is drawn.
- **Computed directly** with the weights, a weighted sum per bar. It is the
  simplest code; it costs the bars read times the window, measured only if
  the author reports slowness (three passes of a running mean approximate the
  bell at a cost independent of the window).
- **The window cut at the ends of the sequence**, with the weights of the bars
  there are rescaled to add up to one, so the curve reaches the last bar.
- **The provisional values drawn fainter**: the last half window of bars at
  the end of the series, whose values will change, in the color of the
  indicator at a lower opacity (`ChartStyle.FAINT_OPACITY`), joined to
  the firm part.
- **Bars ahead.** `Indicator.getBarsAhead()` gives the bars after a bar that
  its value needs (zero for the indicators that look only back), and the
  layer reads them after the visible range, in growing windows like the bars
  back (`BarsAround`, formerly `BarsBack`). The values of the bars read
  outside the visible range do not take part in fitting the price scale.

## Alternatives considered

- **The price as a parameter**: the close, (O+C)/2 or (H+L)/2, built first as
  a drop-down of possible values in `ParameterDialog` and removed when the
  three curves showed nearly the same; the typical price (H+L+C)/3 and the
  weighted close (H+L+2C)/4 lean to the end of the bar. The close would be
  the choice only if everything later had to be measured against closes.
- **A bilateral variant that keeps the swings**, the swing spine: tried and
  rejected, no real improvement ([0025](0025-swing-spine.md)).
- **Polynomial or spline fits** (local polynomials, Savitzky–Golay,
  smoothing splines): excluded by the author.
- **Hodrick–Prescott (Whittaker) smoothing, zero-phase filters, a Kalman
  smoother**: smooth turns or a slope, but solved over the whole sequence,
  so the curve shifts with the pan unless wide margins are read; possible
  comparison kinds later.
- **The Henderson moving average**: a centered weighted average with
  established end weights, derived from polynomial conditions.
- **Ending the curve half a window before the last bar**: nothing drawn ever
  changes, but the most interesting part is missing. **Cutting the window
  without marking it**: the curve reaches the end, but the reader can not
  tell which part will change.

## Consequences

- Centered indicators are now part of the layer contract: an indicator can
  need bars after the visible range, and its last values can be provisional.
- The values of the provisional stretch are not a forecast: what feeds the
  training must use only the bars before each point, decided when the
  training data is discussed.

## Note, 2026-12-24: not in the training

The spine was the first curve forecast; it is no longer generated in the
training data nor trained ([0041](0041-no-training-of-the-trend-spine.md)). It
stays as an indicator to read the chart, unchanged.
