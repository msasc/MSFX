# 0041. The trend spine is not trained: one scheme, the averages

- Date: 2026-12-24
- Status: Accepted; replaces
  [0032](0032-forecast-of-a-curve-from-its-points.md)

## Context

The first scheme, `forecast`, forecast a curve from its own points (ADR 0032).
It was built for the trend spine, centered, whose last half window is
provisional and had to be given to the model as known at each bar. Since the
averages have their own scheme
([0039](0039-forecast-of-an-average-from-the-closes.md)), the spine was the
only curve it still served.

The author will never train a trend spine: it does not fit his goals. It is a
curve fitting to read the chart, and what it shows at the last bars changes as
new bars come (see [forecast-system.md](../forecast-system.md), section 10).

## Decision

- **The scheme `forecast` is removed**, with the reader of its datasets,
  `msfx.data.curves`. The scheme `averages` is the only one for now; the closed
  list of schemes stays, for those to come.
- **The generation writes only prices** (ADR 0040): its dialog asks for the
  series and nothing else.
- **The forecast on the chart has no provisional bars**: the curve of a model
  looks only back, so its values up to *t* are final, and the forecast starts
  at *t* + 1. The model is given the closes and the time. The computation of an
  indicator as known at a bar is removed, since nothing else used it.
- **The trend spine stays as an indicator** of the chart
  ([0024](0024-trend-spine.md)), as it was: its band, and its provisional
  values drawn fainter.

## Alternatives considered

- **Hiding the spine in the dialogs and keeping the scheme**: more than three
  thousand lines to maintain without a use. They are in the history of Git
  (commit 49579c8) if a centered curve is ever forecast.

## Consequences

- One path to understand, from the prices to the forecast.
- The models trained with the scheme `forecast`, in `runs\forecast`, are not
  listed on the chart any more, those of a simple moving average included. The
  datasets of kind `curves` are listed as having no scheme. The folders can be
  removed by hand.
- The models of the scheme `averages` keep working. The entry `tail` of their
  contract, always zero, is no longer written or read.
