# 0048. The trading functionality in the library, `lib.trade`; the applications only orchestrate it

- Date: 2027-01-02
- Status: Accepted. It changes [0002](0002-application-package-and-library-boundary.md)
  (what an application holds), [0005](0005-catalog-providers-and-system-tables.md) and
  [0020](0020-charting-data-tables.md) (where the tables of the trading are defined) and
  [0034](0034-user-interface-packages-by-component.md) (where the chart is).

## Context

TRX was where the possibilities were investigated, the first interfaces built and the
communication between Java and Python framed. So most of it, some 12,000 of its 14,000
lines without the CMA catalog, was functionality that any other trading application
would need: the quotes, the images, the rules of a position, the training, their views.
The author wants TRX to be only an orchestrator, with the possibility of building
others, and all the charting, indicators, trading and what is related owned by the library.

The library had a mixture of its own: of the 52 classes of `lib.ui.chart`, 34 did not use
JavaFX, and the rules of a position, which draw nothing, imported the bars from a
package of the user interface.

## Decision

- **A root package for the trading, `msfx.lib.trade`**, with its own user interface:

  | Package | What it holds |
  |---|---|
  | `md` | The catalog provider of its tables |
  | `market` | The series, the bars, the slots, the sources of the quotes |
  | `indicator` | The indicators and the averages |
  | `forecast` | The forecast at a bar and the models that give it |
  | `position` | The rules of a position, and the costs of an instrument |
  | `image` | The images the agent sees |
  | `strategy` | The strategies and their sessions |
  | `training` | The datasets, and the training in Python |
  | `ui` | All the JavaFX: the chart (`ui.chart`), the views, the dialogs, the actions |

- **`lib.ui` stays for the components shared by every application**: the desktop, the docks,
  the actions, the menu, the view of an execution. The chart goes to `lib.trade.ui`, because
  it only draws prices.
- **Three rules**, checked by the test `test.claude.app.TestLayers` in the compiled classes:
  1. The library never uses an application.
  2. The rest of the library never uses `lib.trade`, so an application that does not trade is
     not affected by it.
  3. In `lib.trade`, only `ui` uses JavaFX and the desktop, so the rest serves a program
     without screens, like a server that executes a strategy.
- **What an application owns**: its connection file and its engines, the names of its schemas,
  its menu, its title and its own texts, and its samples and temporary tools. To tell where
  a class goes: would a second application have to copy it? Then it belongs to the library.
- **All of it moves**, and not only what is stable: the parts depend on each other, and being in
  the library does not freeze the code. From now on what is new is written in `lib.trade`, and
  only the trials that may be thrown away start in an application.
- **The definition of the tables moves, not the tables.** The provider receives its schema, like
  that of the system tables, and TRX gives it `TRX_DAT`, so no quote is moved.
- **The actions are in the library too** (`ui.action`), so an application only hangs them from its
  menu, with its own texts. They receive the desktop and a `TradeDatabase`, the engine and the
  schema of the tables.
- **Python does not move**: its module already works as a library.

## Alternatives considered

- **Everything left in TRX**: a second application would have to copy it or depend on TRX.
- **Only the stable code**: the library would need what was left in TRX.
- **A second library beside `msfx.lib`**: the three rules give the same separation within one
  root package, and it could be split later.
- **The chart left in `lib.ui.chart`**, with the other components: it draws only prices, and the
  rest of the library would know about the trading.

## Consequences

- It was done by steps, each one compiled, tested and committed: the chart, the market, the
  indicators and the forecast; the tables and the data; the trading without screens; the
  training; the views, dialogs, actions and texts; TRX left as an orchestrator. Nothing
  changes its behaviour: the same monkeys, datasets, forecasts and images before and after.
- TRX was left with some 1,800 lines, without the CMA catalog, and `lib.trade` has some 25,700.
- The keys of the texts that move change their owner, from `trx.` to `lib.trade.`. The English
  texts are created again by themselves, and the old rows of `STRINGS` are left unused.
- The names of packages in the decisions before this one are those of their time.
