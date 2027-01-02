# 0020. Charting data tables: servers, instruments, time frames and quotes

- Date: 2026-12-12
- Status: Accepted (schema `TRX_DAT`). Defined since
  [0048](0048-trading-in-the-library.md) in `CatalogProviderTrade`, of the
  library, in the schema given by the application.

## Context

The charting system needs its data before anything else: the quotes of the
instruments of each server in a few periods. The final goal is a portfolio
managed in a mid-term time frame; intraday data serves the tests. The first
data is uploaded from text files into a TEST server, to work off-line, but
the tables should follow what the real servers give. The Java interfaces of
Interactive Brokers and Dukascopy were analyzed for it
([providers](../providers.md)). Trades and anything else are left out.

## Decision

Four tables in `CatalogProviderTRX`, schema `TRX_DAT`, with the key columns
defined by the domains `SERVER_ID`, `INSTRUMENT_ID` and `TIME_FRAME_ID`:

- **SERVERS**: `SERVER_ID` (IB, DUKASCOPY, TEST), `DESCRIPTION`. Connection
  information comes later.
- **INSTRUMENTS**: `SERVER_ID`, `INSTRUMENT_ID` (ours, like EURUSD),
  `SERVER_KEY` (the identifier on the server: the IB contract identifier as
  text, `EUR/USD` on Dukascopy), `DESCRIPTION`, `INSTRUMENT_TYPE` (FOREX,
  CFD, METAL, STOCK, INDEX, FUTURE), `PRICE_DECIMALS` (the precision of the
  tick), `PIP_DECIMALS` (forex only, zero otherwise).
- **TIME_FRAMES**: `TIME_FRAME_ID` (M01, M05, M15, M30, H01, H04, D01, W01),
  `UNIT` (M, H, D, W), `SIZE`, `DESCRIPTION`. Units are a closed list of
  possible values, not a table: they must match the logic of the programs
  that download, and a new unit would mean changing programs.
- **QUOTES**: key `SERVER_ID`, `INSTRUMENT_ID`, `TIME_FRAME_ID`, `BAR_TIME`
  (the start of the bar, UTC, `DATETIME`); `OPEN`, `HIGH`, `LOW`, `CLOSE` as
  `DOUBLE`. Only closed bars.

Rules of the data:

- **Mid prices.** Only open, high, low and close, with no price side; where a
  server distinguishes sides, the mid point (IB `MIDPOINT` for forex and
  CFDs, traded prices where there is no mid; on Dukascopy, the mid of the BID
  and ASK bars). Which prices are requested is a matter of the download.
- **Daily bars** are one trading session of the instrument, dated by the day
  it closes (forex at 17:00 New York), stored as the servers give them, with
  the download set to that convention (Dukascopy with EET). 4 hour bars as
  given.
- **One QUOTES table**, clustered on its key, rather than one table per
  server, instrument and time frame.
- Prices are rounded to `PRICE_DECIMALS` when they are stored.

## Alternatives considered

- **The price side in the key of QUOTES**: two series per instrument where
  only one is used.
- **Daily and weekly bars built from 1 minute bars**: one rule for every
  server, but it needs 1 minute history as long as the daily history.
- **A table of units**: units are program logic, not data.
- **Time frames as possible values only**: the author wants the table.
- **A table per server, instrument and time frame**: tables generated
  dynamically, out of the static catalog providers.
- **`LONG` epoch milliseconds for the bar time**, as Dukascopy gives it: not
  readable in an SQL editor.
- **`DECIMAL` prices**: one scale for every instrument, larger rows.

## Consequences

- The eight rows of `TIME_FRAMES` must exist before the programs run; how
  they are inserted is to decide (startup creates only missing tables). The
  TEST server row is inserted by the upload of the text files.
- At about 7 million 1 minute bars per instrument over 20 years, QUOTES holds
  hundreds of millions of rows; the short codes keep its rows small.
- Currencies, trade sizes, sessions and volume are left out; currencies are
  the first candidates, for the portfolio.
- The tables are created by the next start of TRXApp, which needs the
  author's permission (DDL).
