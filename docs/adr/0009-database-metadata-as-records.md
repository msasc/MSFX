# 0009. Database metadata read as records with the standard JDBC columns

- Date: 2026-12-11
- Status: Accepted (first stage)

## Context

Tables defined in the catalogs must be checked against the database, and md
has always promised that a `Table` can also be read from the database. JDBC
offers `DatabaseMetaData` (tables, columns, keys, indexes) and
`ResultSetMetaData` (the columns of a query).

## Decision

`msfx.lib.db.DBMetadata`, created from an engine, returns `List<Record>` per
kind of information, with a fixed list of the standard JDBC columns that
describe what md defines, with fixed types:

- `getTables(schema)`: TABLE_SCHEM, TABLE_NAME, TABLE_TYPE (tables only).
- `getColumns`: also COLUMN_NAME, ORDINAL_POSITION, DATA_TYPE, TYPE_NAME,
  COLUMN_SIZE, DECIMAL_DIGITS, NULLABLE, COLUMN_DEF.
- `getPrimaryKey`: COLUMN_NAME, KEY_SEQ, PK_NAME.
- `getIndexes`: INDEX_NAME, NON_UNIQUE, ORDINAL_POSITION, COLUMN_NAME, the
  primary key's index included, the statistics rows left out.
- `getForeignKeys`: FKTABLE_SCHEM, FKTABLE_NAME, FK_NAME, KEY_SEQ,
  FKCOLUMN_NAME, PKTABLE_SCHEM, PKTABLE_NAME, PKCOLUMN_NAME.

Column names are constants, null strings read as empty and null numbers as
zero, names are exact (wildcards escaped), each call uses its own pooled
connection. No engine-specific code.

## Alternatives considered

- **`ResultSetMetaData`**: rejected because the library has no execution of
  hand-written queries; every select comes from `QSelect`, which knows its
  columns as md.
- **Every column the driver returns**: records would differ between SQL
  Server and Oracle in columns and types.
- **Returning md `Table`s directly**: deferred; building md objects is a layer
  on top, with the type mapping per adapter.

## Consequences

- Records describe whatever the database has, so nothing is rejected at this
  level.
- Pending: the layer that builds md tables from the records, with the type
  mapping abstract per adapter (lossy: booleans read as strings, Oracle
  `NUMBER(10,0)` as INTEGER).
