# 0040. One dataset of prices per series, the average given with the training

- Date: 2026-12-24
- Status: Accepted; replaces the datasets of kind `averages` of ADR 0039

## Context

The scheme of the averages ([0039](0039-forecast-of-an-average-from-the-closes.md))
trained on a dataset per average: the bars of the series, the curve, and the
weights of the closes in it. The model sees only the closes, and the curve is
the closes by the weights, so all but the weights was the same in every
dataset of a series. Trying another period meant generating again, and the
folders multiplied. The author asked whether one dataset of prices for a time
frame could serve to train several averages, and decided who computes the
weights: TRX and the library.

## Decision

- **One dataset per series, of its prices**: kind `prices`, format 1, in
  `datasets\prices`, named after the server, the instrument and the time
  frame, like `TD-EURUSD-H01`. It holds `time.npy`, `bars.npy` and the
  manifest with the calendar cut. It replaces the kind `averages`, that is no
  longer generated or read.
- **The average is chosen when training**: its kind, its period and its
  smoothing, at the top of the dialog of the run, checked with the same rules
  as on the chart. The bars back proposed follow it, 4 times the period.
- **The weights are computed by the library**
  (`AverageIndicator.getWeights()`), asked for by TRX (`TrainingAverage`) and
  given to Python in the request of the validation and of the run, with the
  kind, the code, the period and the smoothing. Python has no formula of any
  average: it computes the curve as the closes by the weights, and only checks
  that they add up to one.
- **The request always has the entry `average`**, null for the schemes that
  need none, and the launcher tells for each dataset whether it needs one.
- **A run keeps its average**: `average.json`, with the weights, in its
  folder, and its code in the name of the folder, like
  `2026-12-24-153641-TD-EURJPY-H01-WMA55S5-s0`. The contract of the model does
  not change, so the models trained before keep working on the chart.
- **The trend spine keeps its datasets**, of kind `curves`: its values as
  known at each bar are not a fixed sum of closes, and computing them is the
  work of the library. The generation asks which content is wanted, the
  prices or the trend spine with its period (`DatasetContent`). Removed the
  same day, with the training of the spine
  ([0041](0041-no-training-of-the-trend-spine.md)).

## Alternatives considered

- **A dataset per average**, as before: the same bars again for each one.
- **The weights computed in Python** from the kind, the period and the
  smoothing: a second definition of each average, that could drift from the
  one the chart draws.
- **The weights of several averages in the dataset**: the dataset would again
  decide what can be trained.

## Consequences

- A series is generated once, and any average of it can be trained. The
  dataset of EURUSD H01 is 6 MB.
- A new average in the library needs nothing in Python if it is a fixed sum
  of closes.
- The datasets of kind `averages` made before are listed as having no scheme,
  and can be removed by hand. Trained on the same series, average, settings and
  seed, the new dataset gave the same results as the old one.
- The generation no longer checks the curve against the weights; the test of
  the chart (`TestChart`) checks that the weights of every kind give the value
  of the indicator.
- The waves, the spread of two averages, can use the same dataset.
