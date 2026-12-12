# 0011. Localized strings in a system table, created from the code

- Date: 2026-12-09 (agreed), 2026-12-11 (implemented)
- Status: Accepted

## Context

The user interface needs localized strings. Defining them in resource files
and then using them in the code duplicates the work, and files are awkward
to edit and translate.

## Decision

- Strings live in the system table `STRINGS`: STRING_KEY (100), LANGUAGE (3,
  first level only, like `en`, `es`), STRING_TEXT (2000), primary key on key
  and language.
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
- Later: the translator (filling other languages, skipping placeholders),
  the editor, messages with arguments, changing the locale while running.
