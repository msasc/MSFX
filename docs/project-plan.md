# MSFX: project target and plan

Running record of the overall target and plan of the MSFX project, built up
step by step in conversation. Claude compiles what is stated and agreed; edit
freely. Each item says whether it is agreed or still open.

Started 2026-12-06.

## 1. Target

Agreed (2026-12-06):

- **Main goal: explore the possibility of building a trading system based only
  on the time series of financial instruments.**
- **Only prices.** Volume is left out: on instruments other than shares it is
  inaccurate or doesn't exist. The series are the open, high, low and close
  of each period.

Stated earlier (2026-11-10 and 2026-11-13), as background:

- `msfx.lib` is the base of a large internal application. It is not a public
  library; it may be shared openly later, with no responsibility toward
  outside users.
- Financial charts (quotes, indicators, supports and resistances) are drawn
  by the desktop package; their images feed neural networks in Python, toward
  an analysis, forecast and trading system with several training parts.

Open:

- Whether volume is left out for shares too, so that every instrument is
  treated the same way; and the tick volume some brokers give (the count of
  price changes), which is derived from prices.
- Whether the series are only the instrument's own prices, or also the prices
  of other instruments and indices. News and fundamentals are taken as
  excluded.
- What answer the exploration must give: a criterion that says the system is
  possible, or not, such as a positive result after trading costs on data
  not used to build it.
- What the trading system does: signals for a person to act on, or orders
  sent by itself.
- How the CMA work (the CMA catalog, 310 tables, used as test data) relates to
  the project.

## 2. Components

| Component | Language | State |
|---|---|---|
| `util`, `md`, `db`, `db.query`, `db.query.sa` | Java 25 | Built |
| `task` (concurrency, progress) | Java 25 | Built |
| `desktop`: menus, forms, tables, drill-in and drill-out navigation, simplified layouts | Java 25, JavaFX | Next |
| Financial charts in `desktop`: quotes, indicators, supports and resistances | Java 25, JavaFX | After `desktop` |
| Neural networks: definition, training, use; chart images as input | Python | Later |

Databases: SQL Server is the development and test target, Oracle is kept
correct for portability, and PostgreSQL or MariaDB may come if licensing costs
demand it.

## 3. Pending in the library

Collected on 2026-12-06 from the code and earlier sessions. Not ordered.

- Logger: three `// TODO Use Logger` spots (ConnectionPool, Task, TaskPool).
  Tasks have no name yet, which may matter for the log.
- Localized messages: library messages default to English for now.
- `QTransaction`: chains DML statements through a package-private
  `execute(DBConnection)`. Not started.
- Analyzer: `TO_STRING` not implemented in either adapter; `getLiteralSQL`
  doesn't handle BINARY or OBJECT.
- md review list for `Types`, `Value` and `Binaries` (2026-10-30), to be
  checked again.
- Sequential batch processes: a list of tasks or groups run one after another,
  with an overall progress and a group progress. Announced, not designed.
- Execution history: a task table by key, the basis for choosing an estimate
  model.
- Read progress and cancel for `QSelect.readList`, left for the user interface
  design.
- PostgreSQL adapter, tested by moving data from SQL Server.

## 4. Plan

How the goal is to be reached, as stated by the author, step by step.

### 4.1 A forecast system of short-term moves

Stated (2026-12-06):

- First, develop a system that forecasts new short-term moves from the past
  moves.
- The instruments have a long history, so fragments of the past are taken to
  train it to forecast the next short-term moves.

Points to review when the forecast system is designed (2026-12-06). The
author has them in mind; they are noted here so they are not lost, and are
not to be settled before then.

1. **The terms of a fragment.** The period of the bars (minutes, hours,
   days), how many past bars a fragment holds, and how many bars ahead "short
   term" means. They interact: five bars ahead means something very different
   on one-minute bars than on daily bars, and trading costs weigh more on
   small moves, so a very short horizon can be accurate and still lose money.
2. **What is forecast.** The direction, the size of the move, or both; a
   single value or a probability. A probability lets the system act only when
   it is confident. The choice shapes the model and how it is judged.
3. **Comparable fragments.** Price levels can't be compared across epochs and
   instruments. Relative changes (percent change from bar to bar, or prices
   divided by the last price of the fragment) let the model learn shapes of
   movement, not levels.
4. **Honest evaluation.** The fragments used to judge a model must be later
   in time than all the fragments it learned from; a random split leaks the
   future, because neighbouring fragments overlap and look alike. A model is
   worth something only if it beats simple forecasts (no change, the last move
   goes on) on that later data. This is where the success criterion of the
   goal takes shape.
5. **One instrument or many.** A model per instrument sees less data and may
   learn its quirks; one model over many instruments sees far more fragments
   and must learn patterns that hold everywhere, which fits the choice of
   prices only.
6. **Numbers or images.** A fragment can reach the model as a sequence of
   numbers or as a chart image. Numbers are direct and cheaper to train on;
   images can carry what a chart shows at a glance (supports, resistances,
   indicators).
7. **Changing markets.** A long history is valuable but not uniform: patterns
   learned from old years may no longer hold. The evaluation by time will show
   it.

## 5. Change log

- 2026-12-06: document started with what was stated in earlier sessions.
- 2026-12-06: main goal stated; open points on the series used, the success
  criterion and the scope of the trading system.
- 2026-12-06: only prices; volume left out.
- 2026-12-06: plan, first step: a forecast system of short-term moves trained
  on fragments of the past.
- 2026-12-06: points to review for the forecast system noted, deferred until
  it is designed.
