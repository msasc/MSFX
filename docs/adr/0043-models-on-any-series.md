# 0043. A model forecasts on the chart of any series

- Date: 2026-12-24
- Status: Accepted; amends [0037](0037-forecast-on-the-chart.md)

## Context

A chart listed only the models trained on its own series: the same server,
instrument and time frame. The models of the averages
([0039](0039-forecast-of-an-average-from-the-closes.md)) do not need it. The
line is arithmetic, the same for every series, and the range is learned in
units of the volatility. The author wants to try a model trained on EURUSD H01
on a chart of 30 minutes, or of another instrument.

Measured on the test bars of six series, with models of WMA 55 smoothed by 5,
220 bars back and 14 ahead: the line gives the same with any model. The range,
which should hold the average 80 % of the time, holds it from 78 to 80 % with
the model of EURUSD H01, and from 74 to 79 % with that of SP500 M30.

## Decision

- **Every chart lists all the models of averages**, the newest first,
  whatever series they were trained on. `ModelCatalog` is the `ForecastModels`
  of every chart.
- **The model runs on the bars of the chart.** Its context, its average and
  its horizon count bars of the chart: a model of LSMA 377 on a chart of 30
  minutes forecasts the average of 377 bars of 30 minutes.
- **The dialog only selects.** The dates of the periods and the test measures
  it shows are those of the series of the training, whose name is in the name
  of the run. How to document the selection is left for when the same average
  is trained on several instruments and time frames.
- **The periods of the training are not shaded any more**, on any chart, and
  the check box of the dialog is removed.

## Alternatives considered

- **Shading the periods on the charts of the same instrument**, whose history
  the model did see: two behaviours to explain. The dates stay in the dialog.
- **The models of the series of the chart first**, or a row with the series of
  the training: the name of the run already says it.

## Consequences

- One model of each average can serve many charts.
- A forecast on a bar the model learned from is not marked on the chart: to
  judge a range, choose a bar after the dates of the training in the dialog.
