# 0027. Time axis with or without the empty slots

- Date: 2026-12-13
- Status: Accepted. Amends [0021](0021-chart-view-canvas-layers.md): every
  slot of the time frame is shown only when the chart is opened so.

## Context

[0021](0021-chart-view-canvas-layers.md) shows every slot of the time frame,
slot and x related by arithmetic. On an intraday chart of an index, like the
DAX, each weekend is a wide empty band (576 slots on M05), and the lines of
the indicators cross it flat even with the faint joins of
[0023](0023-chart-indicators.md). Most charting programs remove the empty
slots. They can not always be removed, though: two series of the same time
frame superposed, one quoted every day and the other not, must stay aligned
by time.

## Decision

- **Positions instead of slots on the axis.** `SlotIndex`, without JavaFX,
  maps the positions of the axis to slots: with all the slots a position is
  its slot (the identity, the behaviour of 0021); without the empty slots
  the positions are the slots with a bar, in order. Beyond the first and the
  last bar positions and slots go one by one; an empty slot between bars
  takes the position of the next bar.
- **`TimeScale` works in positions** (`toX`, `toPosition`, the pan, the zoom,
  the scroll bar), and converts slots through its index: `slotX(slot)`, and
  the first and last visible slots. The layers keep reading their bars by
  slot ranges (`readBars`, `BarsAround`, the indicators) and only draw at the
  positions of their slots; the faint joins appear where positions, not
  slots, are skipped.
- **The slots with a bar** come from `BarSource.readTimes()`, the times of
  all the bars, read once when the chart opens: in TRX only `BAR_TIME` of the
  series along the primary key, streamed with `QSelect.readCallback`, kept
  as a `long[]` of slots (about 14 MB for the largest M05 series).
- **The rule for several series**, when superposition comes: the axis keeps
  every slot where at least one series has a bar, the union of their slots;
  a series shows its own gaps with the faint joins.
- **The labels of the time axis**: the calendar boundaries are computed as
  before; without the empty slots, one that falls in a removed gap goes to
  the next bar and shows the time of that bar, and a label closer than half
  a step to the previous one is left out.
- **Chosen when the chart is opened** (`TimeAxisMode.ALL_SLOTS` or
  `BAR_SLOTS`): in TRX a check box of the series chooser, "Remove the empty
  slots (weekends, nights, holidays)", on by default, the last choice kept.
  No separators at the removed gaps for now: the labels show the jumps.

## Alternatives considered

- **Only the faint joins**, keeping every slot: the weekend still takes most
  of an intraday chart.
- **Always without the empty slots**: superposed series with different
  sessions could not be aligned.
- **Trading calendars computed from session rules**: miss holidays and gaps
  in the data.
- **Reading the slots with a bar lazily, in windows**: the scroll bar and the
  zoom to fit need the total number of positions.

## Consequences

- Opening a chart without the empty slots costs one read of all its bar
  times and the memory of their slots.
- New bars arriving while a chart is open, when they come, must be appended
  to the index.
- A toolbar toggle between the modes is possible later: only the index
  changes, keeping the bar at the right edge in view.
- Separators at the removed gaps can be added if the author misses them.
