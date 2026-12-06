# MSFX: project target and plan

Running record of the overall target and plan of the MSFX project, built up
step by step in conversation. Claude compiles what is stated and agreed; edit
freely. Each item says whether it is agreed or still open.

Started 2026-12-06.

## 1. Target

Stated earlier (2026-11-10 and 2026-11-13), to be confirmed and completed:

- `msfx.lib` is the base of a large internal application. It is not a public
  library; it may be shared openly later, with no responsibility toward
  outside users.
- An analysis, forecast and trading system for market instruments, with
  several training parts, built on financial charts and neural networks.

Open:

- What the application is: its domain, its users, and whether the trading
  system is the application or one part of it.
- How the CMA work (the CMA catalog, 310 tables, used as test data) relates to
  the application.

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

To be built in the coming conversations.

## 5. Change log

- 2026-12-06: document started with what was stated in earlier sessions.
