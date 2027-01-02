# 0005. Catalog providers per engine, and a library provider of system tables

- Date: 2026-12-06 (application providers), 2026-12-09 (system tables)
- Status: Accepted. The tables of the trading, defined since
  [0048](0048-trading-in-the-library.md) by a provider of the library too.

## Context

A `DBEngine` needs at least one `CatalogProvider` to define its tables.
TRXApp has its own tables, uses the CMA tables for tests, and some tables
(localized strings, users, logs, later process traces) are needed by any
application built on the library.

## Decision

- Application providers live in the application: `CatalogProviderTRX` (its
  tables) and `CatalogProviderCMA` (a copy of the generated test catalog) in
  `msfx.app.trx.md`.
- System tables are defined once in the library, in
  `msfx.lib.app.md.CatalogProviderSYS`. The library can't know each
  application's schema names, so the provider receives its schema in the
  constructor and answers only for it (TRX installs it for `TRX_SYS`).
- An engine may have several providers: the `MSFX` engine has the TRX and the
  system providers; the `CMA` engine only its own.
- System tables so far: `STRINGS`, `USERS`, `LOGS`.

## Alternatives considered

- **System tables defined by each application**: duplicated definitions that
  would drift between applications.
- **A fixed system schema name in the library**: forces every application
  into one naming.

## Consequences

- A clash between an application table and a system table in the same
  schema is caught by the catalog, which rejects a table defined by two
  providers.
- A change to a system table reaches every application's database.
