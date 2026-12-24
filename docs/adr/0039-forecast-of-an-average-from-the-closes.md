# 0039. The forecast of an average from the closes, a line and a range

- Date: 2026-12-24
- Status: Accepted; its datasets replaced by those of prices of
  [0040](0040-one-dataset-of-prices.md)

## Context

The trend spine is good to read the chart but not the curve to forecast: its
last half window is provisional (see
[forecast-system.md](../forecast-system.md), section 10). The author asked
for the best possible model to forecast a single average of the chart that
looks only back, SMA, EMA, WMA or LSMA of the closes, with its optional
smoothing, before trying waves of two of them.

Each of these averages is a sum of the closes of its window by fixed
weights. So its value at t + h has two parts: the closes up to t, **known**,
and the h closes to come. This was measured before designing (EURUSD, EURJPY
and SP500, periods 55, 144 and 377):

- **The price held** (the closes to come all at the last one) already gives
  most of what can be known: a skill of about +0.75 against the average held,
  half a period ahead. The network of ADR 0032, that sees only the curve, did
  worse: +0.50 against +0.63 for the SMA of 377 at 1.5 periods.
- **No model of the path of the price beat the price held.** Linear ones and
  networks, on one series or several together, gained between −0.3 % and
  +0.2 % on the test period, which is noise.
- **The size of the error can be learned.** A range that follows the recent
  volatility and the hour is 12 to 15 % better than one of fixed width.

## Decision

- **A scheme of its own**, `msfx.averages`, beside `forecast`, which stays
  for the curves with provisional bars. TRX and the launcher choose it by the
  kind of the dataset (`prices` since ADR 0040).
- **The input is the closes** of the bars up to t and the time of the bar t,
  not the curve. Nothing leaks: all are known at t. The curve alone hides the
  closes that decide its next bars.
- **The line is arithmetic**: the known closes by their weights, the closes
  to come at the last one. Nothing is learned in it.
- **The range is learned**: the low and the high ends between which the
  average is expected 8 times out of 10 at each bar ahead (its quantiles 10 %
  and 90 %). They are the quantiles of the errors of the line on the training
  period in units of the volatility at t, times a factor that a small network
  gives from the recent volatility, the hour and the day of the week.
- **A correction of the line is optional**, a setting, zero by default: a
  small network forecasts the path of the price and the weights turn it into
  a correction. It is kept only if, on the validation period, the 90 %
  interval of its gain over the price held is above zero, measured over at
  least 20 blocks of positions. With fewer blocks the interval says nothing,
  and the validation of the settings refuses the correction.
- **The skill that counts is against the price held.** That against the
  average held is reported too, but it mostly measures the lag.
- **The weights come from Java**, the response of the chart's own indicator to
  one close (`AverageIndicator.getWeights`). First in a file of a dataset per
  average, of kind `averages`; since ADR 0040, the same day, given with the
  request of the training on a dataset of prices.
- **The bars back and the horizon are settings**, the author's decision: the
  bars back a number, at least the window of the average, proposed as four
  times the period; the horizon a fraction of them, proposed as 1/16, a
  quarter of the period (220 and 14 bars for a period of 55, 1508 and 94 for
  377). The bars back do not change the line, only the range and the
  correction. The volatility uses all of them, a change 200 bars back counting
  a third as much as the last one.
- **On the chart**, the interfaces of ADR 0037 take the closes and the time
  besides the curve (`ForecastInput`) and give a line with an optional range
  (`ForecastValues`), drawn as a shaded area. The dialog shows the skill
  against the price held, and the coverage and the gain of the range.

## Alternatives considered

- **The curve alone as input** (ADR 0032): it forecast worse than the
  arithmetic, since a smooth curve hides its last closes.
- **A larger network that forecasts the average directly**: it would have to
  learn the weights, that are known, and its skill against the average held
  would look good without any foresight.
- **The correction always on**: it adds noise, and suggests a foresight that
  was not found.
- **The horizon as a factor of the period, 0.5, and the context fixed at 513
  bars** (built first, the same day): at half a period the line ended too far
  from the final curve for the author. At a quarter its error is a third.
- **A volatility that fades in proportion to the bars back**: measured, the
  same range as with the fixed fading.
- **A range of fixed width, or one that only follows the volatility**: both
  are kept as references, and the learned one beats them.

## Consequences

- The line is as good as the price held, no better. With the closes alone, no
  forecast of the direction was found; if one is, the correction is where it
  enters, and the measures show it.
- **One run does not prove a correction.** On series without anything to
  foresee, about 1 in 20 is kept, as an interval of 90 % foretells: 2 of 54
  with the real changes of EURUSD in random signs, 4 of 69 random walks with
  just 20 blocks. None gained on the test period beyond 0.1 %. It has to be
  kept with several seeds and on several series.
- The best version of the correction is chosen on the same validation period
  that judges it, so the test period stays the final word.
- The weights are fixed, so any indicator that is a fixed sum of closes can
  join the scheme; one that is not, like an adaptive average, can not.
- The averages are no longer generated as datasets of kind `curves`. The scheme
  `forecast`, that trained on them, was removed the same day
  ([0041](0041-no-training-of-the-trend-spine.md)).
