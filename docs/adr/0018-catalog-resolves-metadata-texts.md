# 0018. The catalog resolves the metadata texts lazily, one table per read

- Date: 2026-12-12
- Status: Accepted; the keys read are now owner first
  (`<ns>.md.table.<T>.`), and changed English defaults are stored as well as
  missing ones, see [0026](0026-texts-owned-by-the-code.md)

## Context

The texts of tables, columns and domains are defined in English in the
providers and must be shown in the language of the session, from `STRINGS`
with the keys of [0017](0017-keys-of-metadata-texts.md). The catalog keeps
tables lazily because a provider may read them from a database, and the
production CMA has more than 800 tables; reading every text at startup would
undo that. `md` can't import `lib.app`
([0013](0013-reaching-the-session.md)), and each session has its own
catalogs ([0012](0012-sessions-self-contained.md)). Through a VPN a round
trip costs 20 to 50 ms, so one select per key is not an option.

## Decision

- **A narrow interface in md, `Localizer`**: `getLanguage()` (null while the
  texts can't be resolved) and `localize(language, prefix, defaults)` /
  `localize(language, defaults)`, returning the texts by key, or null when
  they can't be read now. The session implements it in a package-private
  `SessionLocalizer` and gives it to the catalog of each engine it adds.
- **Lazy, by language.** The catalog keeps each table and domain with the
  language of its texts. `getTable` and `getDomain` resolve them when the
  language of the session differs from the kept one; a change of language
  (`setUser`, `setLocale`) is applied at the next request. A copy already
  returned is never changed: a new language gives a new copy. Domains are
  copied like tables.
- **One table at a time, one read.** The texts the table defines itself are
  read in one pass by the prefix of their keys:
  `STRING_KEY LIKE 'md.<ns>.table.<T>.%' AND LEFT(STRING_KEY, n) = 'md.<ns>.table.<T>.'`
  and `LANGUAGE IN ('en', <language>)`, with the query classes. The `LIKE`
  lets SQL Server and Oracle seek the primary key up to the first wildcard;
  the `LEFT` makes the read exact, since `_`, frequent in the names, is a
  wildcard of `LIKE`.
- **Domains with the table.** A column created from a domain remembers it
  and which texts it took from it; those texts use the keys of the domain.
  The domains not yet resolved are read in the same request, by their exact
  keys (`IN`, groups of 1000, the limit of Oracle), and kept resolved, so
  later tables don't read them again.
- **Missing English texts** (or placeholders) are stored in one `QSaveBatch`,
  synchronously, in the same call: once per key in a database. A failure to
  store is logged and the defaults are used; a failure to read keeps the
  English copy, and the next request tries again.
- **`CatalogProvider.getNamespace()`**, abstract: `sys`, `trx`, `cma`.

## Alternatives considered

- **Everything at startup, or by namespace**: tens of thousands of rows,
  seconds and megabytes for tables never opened.
- **One key at a time (`getString`)**: 100 to 300 round trips per table.
- **Exact keys only (`IN`)** for the table too: exact and portable, but wide
  tables need several selects (CMA's widest has 643 columns).
- **`LIKE` alone**: `_` matches any character, and the analyzer has no
  `ESCAPE`.
- **`ESCAPE` with an escaping method per engine** (`%`, `_`, and `[` in SQL
  Server; Oracle allows escaping only `%`, `_` and the escape character):
  correct, but machinery this read doesn't need.
- **`LEFT` alone**: a function on the column prevents the index; every first
  read of a table would scan `STRINGS`.
- **A range (`>=` / `<`) on the prefix**: wrong with linguistic collations,
  which may ignore punctuation.
- **Translating in place the tables already returned**: concurrent changes to
  md objects in use.
- **A background writer for the English rows**: a thread and a queue to save
  one round trip, once per key and database.

## Consequences

- `STRINGS` gets the English rows of a table only once someone opens it. A
  utility that walks the providers and resolves every table will fill them
  before translating (TODO).
- PostgreSQL uses an ordinary index for `LIKE` only with the C collation or a
  `text_pattern_ops` index: to settle with its adapter.
- Found on the way: the SQL Server `MERGE` of `QSaveBatch` has no
  `WITH (HOLDLOCK)`, so two sessions inserting the same new key at once may
  fail with a primary key violation; harmless here (logged, retried), to be
  corrected in `QSaveBatch` on its own.
- Labels of possible values are not localized yet (TODO in 0017).
