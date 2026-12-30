# The search for the direction of the price

Proposed on 2026-12-24 and agreed the same day for stage 1. The idea is
explained in [forecast-system.md](forecast-system.md), section 13; this
document fixes how it is done and, above all, the rules to accept or discard a
result, written before seeing any. **Stage 1 is done and its source discarded**:
section 11.

## 1. In short

- **The question.** Is there anything, known at a bar, that tells better than
  chance whether the price will go up or down in the next 14 bars?
- **First stage.** Only one source, the other currencies, on hourly bars. If
  it does not pass the rules, it is closed, and we decide whether to try the
  next one.
- **Before it.** Eight more files of prices from Dukascopy: with the series we
  had, a small effect would be missed half of the time (section 3).
- **What not to expect.** Even a success would not bring the line visibly
  nearer to the curve (section 2). It would matter to decide trades, not to
  look at the chart.

## 2. What a success would look like

The measure is the **gain**: how much smaller the squared error of the price
forecast is, compared with saying that the price stays where it is.

| Right direction | Gain | Error of the price, in size |
|---|---|---|
| 50 % (chance) | 0 % | the same |
| 52 % | 0.25 % | 0.1 % smaller |
| 53 % | 0.5 % | 0.25 % smaller |
| 54 % | 1 % | 0.5 % smaller |

If the error of the line at the horizon is 40 pips, a direction right 53 times
out of 100 leaves it at 39.9. For that reason the search is worth doing only
if the direction itself is of interest, as a help to decide trades.

## 3. How small an effect can be seen

Luck hides small effects, and only more years of test uncover them. The table
says how often a real effect in one series would pass the first rule of
section 6. It comes from a simulation: real EURUSD changes with their signs
made random, and a weak direction planted in them.

| Right direction | 2 years of test | 8 years | 16 years |
|---|---|---|---|
| 52 % | 9 % | 24 % | 49 % |
| 53 % | 18 % | 47 % | 82 % |
| 54 % | 30 % | 81 % | 99 % |

It supposes a model that uses the effect perfectly, so the real figures would
be somewhat lower. Two consequences:

- The indices start in October 2013 and allow about 8 years of test. The
  currencies start in 2003 and allow 16. **The currencies go first.**
- If nothing is found, it means "nothing of 53 % or more, most likely". An
  effect of 51 or 52 % could still exist without being seen.

## 4. The data

### What we have on hourly bars

| Series | From | Remark |
|---|---|---|
| EURUSD, EURJPY | 2003 | they share the euro |
| SP500, NASDAQ100 | October 2013 | almost the same market: their hourly changes have a correlation of 0.92 |
| DAX | October 2013 | 0.75 with SP500 |

From 2015 to 2017 the indices have only about 3,700 bars a year, instead of
5,800: many hours of the day are missing.

### What was missing

- **Other dollar currencies.** The idea is that a move of the dollar shows in
  one currency before another. EURUSD and EURJPY alone cannot test it. USDJPY
  would add nothing, since it is EURJPY divided by EURUSD. Proposed: **GBPUSD,
  USDCHF and AUDUSD**.
- **The ask prices.** All we had were bid prices. With bid and ask we use the
  **mid price**, their average, which does not move when only the spread does.

That is eight files of hourly bars: bid and ask of the three new currencies,
and the ask of EURUSD and EURJPY, downloaded on 2026-12-24. All start in 2003,
AUDUSD in August. The five currencies have 132,858 bars in common before 2025.

These files stay out of the database: the first stage reads them directly.
They go into TRX only if the source proves useful.

### The reversal at the end of the day

In EURJPY the change of the bar of 17:00 in New York tends to be undone in the
next one (correlation of −0.27; in EURUSD −0.13, against about zero over all
the hours). The first version of this document said that it came from the bid,
because the spread widens at that hour. **That was wrong**: with the ask
downloaded, the reversal is the same in the bid, the ask and the mid price. In
EURJPY a good part of it comes from the five largest cases. It is a feature of
the prices at an hour with few trades, and the spread is then almost twice as
wide, so earning from it is doubtful. It is no reason to discard a source, but
one must not rest on it: hence rule 4.

## 5. How it is tried

- **What is forecast.** The change of the mid price from bar t to 14 bars
  later, for each of the five currencies. Changes over 4 and 44 bars are
  reported too, only as information: they do not decide.
- **What the model sees.** First, the closes of the series itself; then the
  same plus the closes of the other four currencies, up to the same bar. The
  difference between the two is what the source gives.
- **Two models.** A linear one, simple and hard to deceive, and a small
  network, trained on the five currencies together with three seeds, whose
  mean is the forecast.
- **What is measured.** The moves of the last bar, the 3 before, the 12 before
  and the 48 before, and the change to forecast, all in units of the recent
  volatility, so that every currency and every year count the same. They are
  cut at six deviations (3 changes in 10,000): otherwise one hour, that of the
  Swiss franc in January 2015, would decide the result of years.
- **The periods.** Learn from everything before a date, test on the next two
  years, move forward two years and repeat:

  | Learn | Test |
  |---|---|
  | 2003 to 2008 | 2009 and 2010 |
  | 2003 to 2010 | 2011 and 2012 |
  | … | … |
  | 2003 to 2022 | 2023 and 2024 |

  They are eight tests, 16 years.
- **How much to trust what is learned.** Decided with the years before the
  test: they are left out in turn and forecast from the others. The linear
  model leaves out one year at a time; each of the three networks, a different
  third of the years. The first idea, only the last year, was too little: on
  the prices with a direction planted, the network missed much of it.
- **The closed period.** 2025 and 2026 are not touched until the end: the
  program drops those bars as it reads the files.

## 6. The rules, fixed before starting

A source is **accepted** only if one of its models meets all of these:

1. The gain against the price held, over the 16 years and the five currencies
   together, is above zero with its whole 98 % interval. It is stricter than
   the usual 90 % because there will be up to six attempts (three sources by
   two models): the chance that some worthless one passes this rule stays at
   about 6 %.
2. It is better than the same model with only the closes of the series.
3. The gain is positive in at least 6 of the 8 tests and 4 of the 5
   currencies.
4. It still holds leaving out the bars from 16:00 to 18:59 in New York.
5. It beats the controls: the same training with the other currencies moved
   to a different date, where there is nothing to find. 20 controls for the
   linear model and 5 for the network, and it must beat all of them.

Otherwise the source is **discarded, and not tried again with other
settings**. Changing things until something passes is how luck gets in.

Two more safeguards:

- **Before looking at any result**, a direction of 53 % is planted in the data
  to check that the method finds it. If it does not, the method is corrected.
- **The closed period** is looked at once, for an accepted source. Two years
  are too few to prove anything (section 3): they can only warn, if the result
  there is clearly bad. Besides, the forecasts of the averages have already
  been tested on part of it. The clean proof is the bars that arrive from now
  on.

## 7. The sources, in order

| Stage | Source | Data | When |
|---|---|---|---|
| 1 | Other currencies, H01 | the eight files | now, if agreed |
| 2 | Longer time frames: the same series by day and by week | built from the hourly bars | decided after stage 1 |
| 3 | The whole bar: open, high and low, besides the close | the same files | decided after stage 2 |

The indices are left for later: with 8 years of test they would only show a
strong effect.

## 8. What each result decides

| Result of stage 1 | What follows |
|---|---|
| Accepted | the closed period; then whether it covers the spread; only then its place in the training of TRX |
| Discarded | a decision of the author: stage 2, or stop here |

Whatever the result, the work goes on with the **waves**, the spread of two
averages. They do not depend on this search.

## 9. What is built

For stage 1, only the package `msfx.experiments.direction` of the Python
module, with its report. Nothing changes in TRX, in the database or in the
training of the averages. Its two commands, from the folder `python`:

```
uv run python -m msfx.experiments.direction.run planted --quotes E:\TRX_TEST\DUKASCOPY --root <root>
uv run python -m msfx.experiments.direction.run real --quotes E:\TRX_TEST\DUKASCOPY --root <root>
```

`planted` checks the method on prices made for it: the real changes with
their signs made random, alone or with a direction planted. `real` answers
the question. Each one leaves its log and its results in `runs\direction`.

## 10. What was decided

On 2026-12-24 the author agreed to stage 1, with GBPUSD, USDCHF and AUDUSD as
the new currencies, the change over 14 bars as the one that decides, and the
rules of section 6.

## 11. The result of stage 1

Run once, on 2026-12-24. **The other currencies are discarded: they do not
tell the direction of the price.**

### First, does the method work?

On prices made for it, how many times the five rules accepted the source:

| What was planted | Linear model | Network |
|---|---|---|
| Nothing | 0 of 30 | 0 of 8 |
| A direction of 52 % | 58 of 60 | 7 of 16 |
| A direction of 53 % | 60 of 60 | 16 of 16 |

It sees more than section 3 supposed, because the five currencies are judged
together. What was planted was the same in all the years and in the five
currencies, which is the easy case.

### The real prices

| Change over 14 bars | Linear model | Network |
|---|---|---|
| Gain with the other currencies | −0.15 % (−0.28 to −0.02) | −0.12 % (−0.21 to −0.03) |
| Gain with only the currency itself | −0.01 % | 0.00 % |
| Gains of the controls | −0.02 to +0.01 % | −0.03 to 0.00 % |
| Right direction | 50.1 % | 50.1 % |
| Tests with a gain | 1 of 8 | 1 of 8 |
| Currencies with a gain | 0 of 5 | 0 of 5 |
| Rules met | none | none |

Over 4 and 44 bars, only as information, nothing appears either: no gain above
zero, and the direction right from 50.0 to 50.5 % of the times.

### Why it is worse than nothing

The result is not zero but a little below, more than any control. Looked at
afterwards, only to understand it: 2007 and 2008, the years of the financial
crisis, have a relation in common, and each one could be forecast from the
rest of 2003 to 2008 with a gain of about 1.7 %. It did not last. What is
learned in 2003 to 2008 loses more than 1 % in the years after, and the
weights learned in 2003 to 2008, 2009 to 2014 and 2015 to 2024 have nothing in
common (correlations from −0.08 to 0.09). The models trusted a relation that
was already gone.

### What it means

- There is no relation between these currencies, lasting over the years, that
  tells the direction 53 times out of 100, and most likely not 52 either.
- A relation that appears for a year or two and goes is not excluded, but it
  could only be known too late.
- By the rules, this source is not tried again with other settings. The closed
  period has not been used: it stays closed for another source.
