# 0016. Localized texts as large strings in every engine

- Date: 2026-12-12
- Status: Accepted

## Context

The text of a localized string (`STRINGS.STRING_TEXT`, 2000 characters) needs
room for long descriptions of tables and columns. A `Types.STRING` column
maps to the variable string of each engine up to its maximum, and beyond it,
or without a length, to its large type:

| Engine | Variable string, maximum | Large type |
|---|---|---|
| SQL Server | `NVARCHAR(n)`, 4000 | `NVARCHAR(MAX)` |
| Oracle | `NVARCHAR2(n)`, 2000 (default settings) | `CLOB` |
| PostgreSQL | `VARCHAR(n)`, 10,485,760 | `TEXT` |
| MariaDB | `VARCHAR(n)`, about 16,383 with utf8mb4 (row limit) | `TEXT` |

The large types of SQL Server and PostgreSQL behave almost like ordinary
strings: they are compared, sorted and grouped, and only can't be index
keys. Oracle's `CLOB` cannot be compared with `=`, sorted, grouped, used in
`DISTINCT` or set operators, in the `ON` clause of a `MERGE`, or in a key.

Oracle is expected only as an exception; the applications will mostly rely
on SQL Server or PostgreSQL.

## Decision

- `STRINGS.STRING_TEXT` has no length: the large type of every engine,
  `NVARCHAR(MAX)` in SQL Server, `CLOB` in Oracle, `TEXT` in PostgreSQL.
- A text that may grow without a clear bound uses the large type, as
  `LOGS.EXCEPTION` already did; the restrictions of Oracle's `CLOB` are
  accepted while Oracle is the exception.

## Alternatives considered

- **A fixed length, 2048**: still a bound, and `CLOB` in Oracle anyway.
- **One length for every engine, the lowest maximum (2000)**: Oracle would
  set the limit for the engines that are actually used.
- **A length per engine, each capped at its own maximum**: the catalog would
  need the engine, and one table would have a different definition on each
  engine.

## Consequences

- On Oracle, a query that compares, sorts or groups the text compiles and
  fails at run time; md has a single string type, so the query generator
  does not see it. Tools on `STRINGS` that compare or sort texts (the
  translator looking for the same English text, the editor) are written for
  SQL Server and PostgreSQL first.
- The text is never part of a key; `STRING_KEY` is limited by each engine's
  index key size, see [0011](0011-localized-strings.md).
