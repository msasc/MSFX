# 0029. A cache of the bars of a chart, by blocks read when needed

- Date: 2026-12-18
- Status: Accepted; replaces the "no cache" point of
  [0021](0021-chart-view-canvas-layers.md) and
  [0023](0023-chart-indicators.md)

## Context

The chart read every range from the database on every redraw: one select for
the bars shown and one or more for each indicator, its bars back and ahead
too, in growing windows. A pan of a few pixels read the whole range again, and
with the bars and three indicators a redraw was four or more selects over
mostly the same rows. The local SQL Server is fast, but the small time frames
have millions of bars, and the author wants what was read to be kept, without
reading all the data at the first access. The machine has 128 GB of RAM, and
more if it changes: the limits are to be generous.

## Decision

- **One cache per chart, under the layers.** `CachedBarSource`, in
  `lib.ui.chart`, implements `BarSource` over another source; the pane wraps
  the source of the application once and gives it to every layer, the series
  and the indicators. The sources of the application read what they are
  asked, with no cache of their own, and the layers don't know about it.
- **Blocks of 1024 slots**, aligned on slot zero, each a `Bars` with NaN in
  its empty slots: the dense form of the chart, copied with `arraycopy`. A
  block is read the first time a range needs it, never in advance; the
  missing blocks next to each other are read in one read of the source, so a
  full zoom-out is one select, not hundreds.
- **The times of the first and the last bar are read once.** The times of
  all the bars, for the axis without empty slots, are read once when the
  chart opens and not kept.
- **A limit as a share of the heap**: the blocks least recently used are
  dropped beyond an eighth of the maximum heap, per chart (a `LinkedHashMap`
  in access order). With no `-Xmx`, Java takes a quarter of the physical
  memory: 32 GB here, 4 GB per chart, about 130 million slots, while EURUSD
  M01 over twenty years is about 10.5 million. A bigger machine gives bigger
  caches without changing the code.
- **Nothing shared.** The cache lives with its chart and goes with it; two
  charts of the same series have one each. No static state.
- **No locks**: the layers read in the redraw timer, on the FX thread.

## Alternatives considered

- **The whole series read at opening**: the author's rule is not to read all
  the data at the first access.
- **A cache in the source of the application** (`QuotesBarSource`): each
  source would repeat it; under the layers it serves every source.
- **`LazyMap`**: made for concurrent use, it never drops a value and can't
  read a run of missing blocks in one read.
- **Ranges of any size merged in a list**, instead of fixed blocks: more
  code to cut and merge intervals, for no gain.
- **Only the bars present in a block** (times and prices), instead of the
  dense slots: less memory on series with long closed hours, but each copy a
  loop placing the bars by their slot; with this memory, not worth it.
- **A fixed limit in slots**: it wouldn't grow with the machine.

## Consequences

- A pan or a zoom over slots already seen reads nothing; the indicators read
  their windows from the blocks the series has read.
- The first full zoom-out of a small time frame still reads the whole
  series. If it is slow, the answer is a level of detail (a larger time frame
  or an aggregate when the slots are narrower than a pixel), not the cache.
- A bar added to the source after its block was read is not seen: the quotes
  are closed bars. When live bars come, only the last block and the last time
  will be read again.
- The memory can be raised with `-XX:MaxRAMPercentage` in the launch
  arguments, if ever needed.
