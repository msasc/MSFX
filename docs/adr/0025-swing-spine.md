# 0025. Swing spine: a bilateral filter that keeps the swings

- Date: 2026-12-13
- Status: Rejected, removed the same day: compared with the trend spine on
  real charts, the author saw no real improvement and preferred not to add
  possibilities. The decimal parameters went with it, with no other user.
  Kept as the record of what was tried.

## Context

The trend spine ([0024](0024-trend-spine.md)) is a centered weighted
average: with short periods, like 21 or 34, it keeps small vibrations, and
with longer ones it flattens the big swings, cutting their peaks and troughs
short. The author asked for a fit that smooths the small vibrations but not
the big swings, without polynomials, kept apart from the trend spine so the
two can be compared on the same chart.

## Decision

- **A bilateral filter**, a new kind named the swing spine (`SwingSpine`,
  `SWING_SPINE`, "Swing spine"): one pass where the weight of each bar of the
  window is its weight in time, the Gaussian bell of the trend spine, times
  a weight in price, a second bell of the distance between its price and the
  price of the bar fitted. Prices close to each other keep their weight and
  are averaged away; across a big swing the bars on the far side weigh little
  and do not flatten it. It is not applied after the Gaussian: the Gaussian
  would already have flattened the swings, so the decision of what is noise
  is made on the raw prices.
- **The width in price relative to the volatility**: the tolerance times the
  mean range (high less low) of the bars of the window, from running sums,
  so one tolerance works on any instrument and time frame. Default 2.0,
  chosen from renders at period 34: at 1.0 the curve follows nearly every
  bar, at 2.0 it is smooth in the chop and keeps the depth of the swings,
  from 3.0 it gets close to the trend spine.
- **The rest from the trend spine**, its subclass: the price of a bar (the
  mean of the four prices), the window and its cut at the ends, the bars back
  and ahead, the provisional values at the end of the series.
- **Decimal parameters** in `ParameterDialog`, `Types.DOUBLE` columns, read
  with a decimal point or comma.

## Alternatives considered

- **An adaptive width** by the efficiency ratio (net move over the path, as
  in Kaufman's adaptive average, made centered): a narrow bell in clean
  swings, a wide one in the chop. Two widths and a window for the ratio, more
  parameters and a less direct effect.
- **A short running median before the Gaussian**: removes short wiggles and
  keeps steps, but tells swings apart by duration, not by size, and gives
  angular corners.
- **The bilateral weights against a pre-smoothed price** (cross-bilateral),
  or **repeated passes**: refinements to try if a single pass is not enough.
- **The tolerance in tenths as an integer**: no change to the dialog, but a
  clumsy entry; decimals will be needed by other indicators.

## Consequences

- The filter is not linear: no fast running-sum form, a cost per bar of the
  window times one exponential, fine for what is drawn.
- With a small tolerance a gentle trend can turn into flat terraces; the
  tolerance is tuned by eye.
- After a sharp move the older bars weigh less, so the provisional stretch
  at the end of the series lags less than the trend spine's.
