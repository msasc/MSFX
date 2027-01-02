# 0045. The rules of a position, in Java and in Python

- Date: 2027-01-01
- Status: Accepted; completes [0044](0044-trading-agent-and-its-simulator.md). **Changed on
  2027-01-02**: the simple rules were removed, and with them `CheckTradeReplay`, the
  second of the two tests below. The cases written by hand hold both languages.

## Context

The simulator of the trading agent is in Python, many episodes at once, because
the agent will ask it for millions of steps. A person is going to trade in the
player of images, in the place of the agent, with the same rules and costs, and
the player is in Java. The person also moves the two orders of a position during
the trade, which the simulator does not do until the agent learns to.

## Decision

- **The rules are written twice**, once in each language. In Java, for one position,
  the package `app.trx.trading.position`, without JavaFX: `TradeReplay` takes a
  `Decision` at the close of a bar and replays the next one. In Python,
  `msfx.trading.simulator`, for many episodes at once.
- **Two tests hold them together.** The cases written by hand are the same in both,
  with the same bars and numbers (`TestTradeReplay` and `test_trading.py`). And
  `CheckTradeReplay` plays again a run of the simple rules made by Python and
  compares it trade by trade: always long, always short and the crossing of the
  averages. A change of a rule is made in both, and the two are run.
- **The simple rules stay in Python.** In Java they are only in that test.
- **Moving the orders is only in Java for now**, the stop loss only towards the
  price and the stop profit freely, working from the open of the next bar. So are
  the orders placed at prices, with no entry if the next open is beyond one of
  them. Both go to Python when the agent sets and moves its orders.
- **The commission is a cost of its own**, a column of `TRADING_PARAMETERS`, in points,
  charged at the entry and at any exit. It is kept apart from the price filled,
  as the swap is, so it does not move the orders, which are measured from the
  entry.

## Alternatives considered

- **The player asking Python at each bar**: one set of rules, but a process running
  behind a view, its start and its failures, for some additions and comparisons.
- **The simulator in Java for both**: each step of the training would cross from one
  process to the other (ADR 0044).
- **The commission within the price of the entry**, like the spread: simpler, but the
  price shown would not be the one filled, and the exit by a stop profit would not
  be at its price.

## Consequences

- At the start both agree in the 1,233 trades of EURUSD H01 that can be compared, in
  every value written.
- The trades at random can not be compared: the random numbers of the two languages
  are different.
- The orders moved are checked only by the cases written by hand until Python has
  them.
- The startup creates tables and does not change them, so the column is added to an
  existing table by hand, with `RunTradingParameters`.
