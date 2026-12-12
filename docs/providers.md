# Providers: Interactive Brokers and Dukascopy

Analysis of the Java interfaces of the two servers, limited to what the first
tables need: the definition of an instrument, the periods, and closed bars of
1 minute, 5, 15 and 30 minutes, 1 hour, 4 hours, 1 day and 1 week
(2026-12-12). Only prices: open, high, low and close.

Sources:

- Interactive Brokers: TWS API, the legacy reference at
  `interactivebrokers.github.io/tws-api` (C# class pages and the guide pages
  with Java examples; the Java class pages and the IBKR Campus pages could not
  be read). The API is the same in Java (`com.ib.client`).
- Dukascopy: JForex SDK 2.13.99, Javadoc at
  `dukascopy.com/client/javadoc3/com/dukascopy/api` and the JForex wiki.
- Points marked **(unverified)** come from previous knowledge, not from the
  pages read.

## 1. Instruments

### Interactive Brokers

An instrument is a `Contract`; its full definition comes back in
`ContractDetails` from `reqContractDetails`.

- **Identification.** `conId` (int), "the unique IB contract identifier".
  Without it, a contract is specified by `symbol`, `secType`, `currency`,
  `exchange` and, by type, `primaryExch`, `lastTradeDateOrContractMonth`,
  `multiplier`, `localSymbol`, `tradingClass`.
- **Types** (`secType`, string): STK, OPT, FUT, IND, FOP, CASH (forex), BAG,
  WAR, BOND, CMDTY, NEWS, FUND, CFD, CONTFUT, CRYPTO, IOPT.
- **Forex**: `symbol` is the base currency, `currency` the quote currency,
  `exchange` IDEALPRO: EUR.USD is `symbol("EUR")`, `currency("USD")`,
  `secType("CASH")`.
- **Examples**: stock `SPY`, STK, USD, SMART with `primaryExch("ARCA")`;
  index `DAX`, IND, EUR, EUREX; CFD `IBDE30`, CFD, EUR, SMART; future `GBL`,
  FUT, EUR, EUREX, `202303`; gold `XAUUSD`, CMDTY, SMART.
- **ContractDetails**, relevant fields:
  - `minTick` (double): "the minimum allowed price variation"; it may vary
    with the price (market rules, `reqMarketRule`).
  - `priceMagnifier` (int): scale between the price of orders and that of
    market data in a few markets.
  - `longName` (string): descriptive name.
  - `timeZoneId` (string): time zone of the trading hours.
  - `tradingHours`, `liquidHours` (string): sessions of the current and next
    days, `20180323:0400-20180323:2000;20180326:0400-20180326:2000`.
  - `marketName`, `validExchanges`, `industry`, `category`, `subcategory`,
    `contractMonth`, `realExpirationDate`, `minSize`, `sizeIncrement`.
- No pip: the pip is a forex convention that IB does not give.

### Dukascopy

An instrument is an `Instrument` (a class with predefined constants, not an
enum).

- **Identification.** Constants like `Instrument.EURUSD`, and the name
  `"EUR/USD"`: `Instrument.fromString("EUR/USD")`. Stocks as
  `"MMM.US/USD"`.
- **Types** (`IFinancialInstrument.Type`): only FOREX, CFD and METAL.
  Finer groups in `IInstrumentGroup` (crypto among them).
- **Getters:**
  - `getPrimaryJFCurrency()`, `getSecondaryJFCurrency()`: the currencies of
    the pair.
  - `getPipValue()` (double), `getPipScale()` (int): "decimal place count of
    one pip".
  - `getTickScale()` (int): "decimal place count of instrument's tick size".
  - `getDescription()`, `getName()`, `getType()`, `getGroup()`,
    `getCountry()`.
  - `getMinTradeAmount()`, `getTradeAmountIncrement()`,
    `getAmountPerContract()`, `getMaxTradeAmount()`.
- **Values (unverified):** EUR/USD pip 0.0001, pip scale 4, tick scale 5;
  USD/JPY pip scale 2, tick scale 3.

### Common ground

| Concept | IB | Dukascopy |
|---|---|---|
| Identifier on the server | `conId` (int) | name `EUR/USD` (string) |
| Symbol | `symbol` + `currency` (`localSymbol`) | name |
| Description | `longName` | `getDescription()` |
| Type | `secType` (16 values) | FOREX, CFD, METAL |
| Currencies | `symbol` and `currency` for forex; `currency` | primary and secondary |
| Price precision | `minTick` (a size, double) | `getTickScale()` (decimals) |
| Pip | none | `getPipValue()`, `getPipScale()` |
| Sessions, time zone | `timeZoneId`, `tradingHours` | none per instrument |

A tick size and a number of decimals express the same precision for the
usual instruments: a tick of 0.00005 has 5 decimals. The number of decimals
is what a chart needs to label its price axis.

## 2. Periods

Both servers offer the eight periods of the first step:

| Period | IB `barSizeSetting` | Dukascopy `Period` |
|---|---|---|
| 1 minute | `"1 min"` | `ONE_MIN` |
| 5 minutes | `"5 mins"` | `FIVE_MINS` |
| 15 minutes | `"15 mins"` | `FIFTEEN_MINS` |
| 30 minutes | `"30 mins"` | `THIRTY_MINS` |
| 1 hour | `"1 hour"` | `ONE_HOUR` |
| 4 hours | `"4 hours"` | `FOUR_HOURS` |
| 1 day | `"1 day"` | `DAILY` |
| 1 week | `"1 week"` | `WEEKLY` |

- IB: bar sizes are fixed strings, from `"1 secs"` to `"1 month"`.
- Dukascopy: `Period` has a `Unit` (`Minute`, `Hour`, `Day`, `Week`...) and a
  number of units (`getNumOfUnits()`), and custom periods with
  `createCustomPeriod(Unit, int, JFTimeZone)`.
- Both reduce to a unit and a size: the eight periods are a closed list.

## 3. Bars

### Interactive Brokers

- `reqHistoricalData(tickerId, contract, endDateTime, durationStr,
  barSizeSetting, whatToShow, useRTH, formatDate, keepUpToDate,
  chartOptions)`; bars arrive one by one in `historicalData(reqId, Bar)`, then
  `historicalDataEnd`.
- `Bar`: `time()` (string), `open()`, `high()`, `low()`, `close()` (double),
  `volume()`, `wap()` (decimal) and `count()` (int), the last three only for
  TRADES.
- **What prices** (`whatToShow`): TRADES, MIDPOINT, BID, ASK, BID_ASK,
  ADJUSTED_LAST and others. By product:
  - forex: MIDPOINT, BID, ASK, BID_ASK; no TRADES, so no volume;
  - stocks and futures: TRADES, MIDPOINT, BID, ASK, BID_ASK;
  - indices: TRADES only;
  - CFDs: MIDPOINT, BID, ASK, BID_ASK.
  - BID_ASK bars are not plain prices: open is the time average bid, high the
    max ask, low the min bid, close the time average ask.
- **Time.** "The time zone of returned bars is the time zone chosen in TWS on
  the login screen." With `formatDate` 1 a string `yyyyMMdd HH:mm:ss`, with 2
  the epoch seconds in UTC (unverified). Intraday bars are stamped with their
  start (unverified).
- **Daily bars**: "A daily bar will refer to a trading session which may cross
  calendar days. In that case the date of the bar will correspond to the day
  on which the bar closes"; only `yyyyMMdd`. For futures, the close may be the
  settlement price. Forex sessions end at 17:00 New York (unverified).
- `useRTH`: only regular trading hours, or all.
- **Limits (unverified):** pacing of about 60 requests in 10 minutes for small
  bars; a maximum duration per bar size (one request of `"1 D"` for 1 minute
  bars, `"1 W"` up to `"1 M"` for 30 minute bars, `"1 Y"` for daily bars);
  `reqHeadTimestamp(tickerId, contract, whatToShow, useRTH, formatDate)` gives
  the earliest data available. History is limited: downloading years of 1
  minute bars from IB is slow.

### Dukascopy

- `IHistory.getBars(Instrument, Period, OfferSide, from, to)` and
  `getBars(Instrument, Period, OfferSide, Filter, from, to)`; `from` must be
  the exact start of a bar, `to` "the starting time of the last candle".
- `IBar`: `getTime()` (long, epoch milliseconds, UTC), `getOpen()`,
  `getHigh()`, `getLow()`, `getClose()` (double), `getVolume()` (double, "the
  sum of volumes of best prices for each tick in this bar"). The time is the
  start of the bar (`getBarStart`: "starting time of the bar that includes
  time").
- **What prices** (`OfferSide`): BID or ASK, one request each; no mid bars.
- **Flats**: `Filter.NO_FILTER` returns flat bars on weekends and market
  breaks; `Filter.WEEKENDS` removes them.
- **Time.** UTC; periods of two hours or more can be shifted by a
  `JFTimeZone`: with EET, daily bars start at 22:00 or 21:00 UTC, the
  17:00 New York close of forex. By default (UTC), daily bars start at 00:00
  UTC.
- History: years of free tick and bar history, downloaded and kept in a local
  cache (forex majors since 2003, unverified).

## 4. Consequences for the tables

1. **Server.** A short identifier (IB, DUKASCOPY, TEST) and a description.
2. **Instrument by server.** Our identifier (`EURUSD`), the identifier on the
   server (IB `conId` as text, Dukascopy `EUR/USD`), description, type,
   currencies, and the price precision as a number of decimals (the tick
   scale; IB's `minTick` gives it). The pip (scale or value) is optional: only
   forex, only Dukascopy.
3. **Periods.** A closed list of eight, a unit and a size. The names on each
   server are mapped in code.
4. **Bars.** Server, instrument, period and the bar's start time in UTC as
   key; open, high, low, close. Points to decide:
   - **Price side.** Dukascopy gives BID and ASK; IB gives MIDPOINT, BID and
     ASK for forex, TRADES for stocks. Decided (author, 2026-12-12): the bars
     hold only open, high, low and close, with no side in the key; where a
     server distinguishes sides, the mid point. On IB, MIDPOINT for forex
     and CFDs, TRADES where there is no mid (indices); on Dukascopy, the mid
     of the BID and ASK bars. Which prices are requested is a matter of the
     download, not of the tables.
   - **Day and week boundaries.** Daily and weekly bars differ by server: IB
     by trading session, dated the day of the close; Dukascopy at 00:00 UTC,
     or at the New York close with EET. Daily and weekly bars can be stored
     as given, or built from the intraday bars with one rule of ours.
   - **4 hour bars.** Aligned to UTC on Dukascopy; on IB, to the time zone of
     TWS and the session (unverified).
   - **Price type.** Both servers give `double`; stored as `DOUBLE` or as
     `DECIMAL` with a scale large enough for every instrument.
