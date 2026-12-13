# 0011. Localized strings in a system table, created from the code

- Date: 2026-12-09 (agreed), 2026-12-11 (implemented)
- Status: Accepted; partly superseded by
  [0026](0026-texts-owned-by-the-code.md): the code owns the English text,
  texts are `Text` constants read with `getString(Text)`, no placeholders, and
  keys start with their owner (`lib.`, `trx.`).

## Context

The user interface needs localized strings. Defining them in resource files
and then using them in the code duplicates the work, and files are awkward
to edit and translate.

## Decision

- Strings live in the system table `STRINGS`: STRING_KEY (1024, 100 until
  2026-12-12), LANGUAGE (3, first level only, like `en`, `es`), STRING_TEXT
  (no length since 2026-12-12, 2000 before: the large type of every engine,
  see [0016](0016-localized-texts-as-large-strings.md)), primary key on
  key and language.
- They are created from the code. `Session.getString(key, def)` inserts `def`
  as the English text if the key has none, and replaces an English
  placeholder; `getString(key)` inserts the key itself as the English
  placeholder. The default is written once, at one call; other calls pass
  only the key.
- The database owns the text: a default changed in the code later does not
  change the stored text. A system utility will edit the strings.
- Resolution: the working language of the session, then English (always the
  default language). Regions are not used.
- Cached lazily per key with [LazyMap](0007-lazy-map.md) (all the languages of
  a key, read in one select); written with a MERGE (`QSaveBatch`).
- Without system tables, or when the database fails, the default or the key
  is returned and nothing is kept.

## Alternatives considered

- **Resource files**: the duplication this decision avoids.
- **Constants holding key and default**: compile-checked, but the author
  preferred passing only the key after the first call.
- **Locales with regions**: not needed.

## Consequences

- Until the call with the default has run in a database, the key shows on
  screen, which makes the gap visible; a mistyped key shows too.
- Keys share one namespace: prefixes like `ui.` for the library and `trx.`
  for TRX.
- STRING_KEY was widened to 1024 on 2026-12-12 for the keys of table and
  column texts, built from names of up to 128 characters. In SQL Server the
  clustered primary key holds at most 900 bytes and strings are NVARCHAR, so
  the table is created with a warning and a key longer than about 447
  characters fails on insert; the expected keys stay far below. A future
  MariaDB adapter would fail to create the table: its key limit is 3072
  bytes, 768 characters with utf8mb4.
- Later: the translator (filling other languages, skipping placeholders),
  the editor, messages with arguments, changing the locale while running.
