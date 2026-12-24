# 0032. The forecast of a curve from its own points

- Date: 2026-12-20
- Status: Replaced by [0041](0041-no-training-of-the-trend-spine.md) on
  2026-12-24: the scheme was removed

## Context

The first training of plan 4.4 forecast the trend spine and its deviation σ,
the band being spine ± kσ, from six series of the context: the open, high,
low and close of the bars, and the spine and σ as known at *t*. It beat the
baselines on the test period, but it was not what the author intended. The
author wants a system that forecasts **a curve**, be it the trend spine, a
moving average or any other curve developed on the chart data, **from the
points of that curve alone**. The band is not forecast.

## Decision

- **One series in, the same series out.** The input of a set is the curve of
  the context as known at *t*: final up to its provisional bars, then the
  provisional values. The output is the final curve from its first
  provisional bar to *t* + horizon. Neither the prices nor σ are used, though
  the dataset keeps them (ADR 0031) and its checks still read them.
- **The scale comes from the curve.** Each set is normalized by the mean
  absolute change of the log of its curve from one bar to the next over the
  context: a move of 1 is one typical bar of that curve, in a calm year or a
  volatile one. The errors of the forecast and of the baselines are measured
  in the same unit.
- **The provisional bars are the only number that depends on the curve.**
  For the trend spine they are its half width (188 for a width of 377): the
  model corrects them and extends the curve. A curve that only looks back,
  like a moving average, has none: its known values are final and only the
  future is forecast. The valid positions and the gap at the boundaries of the
  periods follow from that number (282 bars for this scenario, 470 when σ was
  forecast).
- **The model stays the same in shape**: corrections to the baseline B0 (the
  provisional curve, then its last value held), one convolutional channel
  instead of six, the normalization inside, exported to ONNX with one input,
  `curve_known`, and one output, `forecast`.
- **The export stays as it is** for the first scenario: the curve is the
  final spine and the provisional spine of the dataset. It becomes a generic
  curve file, with the curve's own number of provisional bars, when a second
  curve is exported.

## Alternatives considered

- **The spine and σ, from prices, spine and σ** (the first training): a
  model of the spine and its band, not a forecaster of curves; its results
  stay as a reference.
- **The curve, from the prices too**: the prices may carry what the curve
  smooths away; whether they help is an experiment to make, not part of the
  definition of the system.
- **The upper and lower lines as outputs**: the band is not forecast.

## Consequences

- The same code forecasts any curve the chart can compute, once it is
  exported with its known values.
- The first run of this design is compared with the first training, which
  saw more; the difference measures what the prices and σ were adding.
- The chart of step 4 draws one forecast line over the final curve.

## Note, 2026-12-24: not for the averages that look only back

This decision stays for the curves with provisional bars. An average that
looks only back is forecast from the closes, by a scheme of its own: its
curve alone hides the last closes, that decide its next bars
([0039](0039-forecast-of-an-average-from-the-closes.md)).
