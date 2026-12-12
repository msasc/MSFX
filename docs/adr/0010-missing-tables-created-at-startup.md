# 0010. Missing tables created at startup, only on owned databases

- Date: 2026-12-11, refined 2026-12-12
- Status: Accepted

## Context

Tables defined in the catalogs (the application's and the system ones)
should exist without manual DDL, so that a new table is created the next time
the application starts.

## Decision

- `DBEngine.createMissingTables()`: for each schema of the engine, the
  catalog tables whose names are not among `DBMetadata.getTables` (ignoring
  case) are created with `QCreateTable`, with their primary key and indexes.
- At startup only missing tables are created. Existing tables are not
  compared with their definitions.
- It is called only on the engines of databases the application owns: TRXApp
  calls it for `MSFX`, never for `CMA`, whose catalog would otherwise create
  tables in the CMA database.
- An "Update database" process will come later to ensure the integrity of
  the tables, and the startup check may then be limited to the system tables.

## Alternatives considered

- **Adding missing columns at startup** (with `DBMetadata.getColumns` and
  `QAddColumn`): left to the later "Update database" process by the author.
- **Manual DDL scripts**: lose the single definition in the catalog.

## Consequences

- Until "Update database" exists, a column added to an existing table needs
  a manual ALTER, so column lists are settled before a table is created.
- The first run of a new table is DDL on the database, done only with the
  author's permission.
