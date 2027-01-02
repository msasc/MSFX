# 0026. Texts as constants, English owned by the code, keys owner first

- Date: 2026-12-13
- Status: Accepted. Supersedes in [0011](0011-localized-strings.md) the
  database owning the text, the placeholders and `getString(key, def)`; in
  [0017](0017-keys-of-metadata-texts.md) the form of the keys. The texts of the
  trading are in `TradeTexts` since [0048](0048-trading-in-the-library.md), with
  their keys starting with `lib.trade.`.

## Context

Under 0011 the database owned the text: a default changed in the code never
reached `STRINGS`, and correcting an English text meant editing the table by
hand. The author wants not to modify the default strings manually. Making the
code the owner of the English text raises a caveat: two calls passing
different defaults for the same key would overwrite each other. And the keys
mixed their owners: `ui.` for the library, `trx.` for TRX, and the generated
`md.<ns>.` for the metadata of both.

## Decision

- **Texts are constants** of key and English text, the record
  `msfx.lib.app.Text`, one per key: one class for the library,
  `msfx.lib.app.LibTexts`, and one per application, like
  `msfx.app.trx.TRXTexts`, with inner classes by area
  (`LibTexts.Chart.OBJECTS`). Each English text is written once, so no two
  calls can disagree. Code that chooses a text at run time takes a `Text`:
  `MenuOption(Text, Action)`, `IndicatorKind.getName()`, the problems of
  `IndicatorKind.validate`.
- **One method**, `Session.getString(Text)`; `getString(key)` and
  `getString(key, def)` are removed, so the compiler finds every call and no
  literal slips in. Without system tables, the English text of the constant
  is returned.
- **The code owns the English text**: a key without one, or whose stored one
  differs from the constant, gets the constant's, written once per change.
  The same holds for the metadata texts, whose English is the `set…Default`
  of their providers (`SessionLocalizer`). Other languages belong to the
  table. A change of an English text is logged at INFO, so its translations
  can be reviewed.
- **Every key starts with its owner**: `lib.` for the library, the prefix of
  the application (`trx.`), then the area and the name: `lib.chart.objects`,
  `trx.menu.exit`. The generated metadata keys start with the namespace of
  their provider, now owner first (`lib.sys`, `trx`, `trx.cma`; the tests
  `test`, `test.cma`), then `md` and the rest as in 0017:
  `lib.sys.md.table.LOGS.column.LOG_ID.header`,
  `trx.md.table.QUOTES.title`. The `md` segment keeps a generated key from
  colliding with a written one.
- **Migration**: the 130 rows of `STRINGS` in the development database, all
  English, were deleted on 2026-12-13 with the author's permission; the
  program writes them again under the new keys as it runs.

## Alternatives considered

- **A flag per call**, `getString(key, def, overwriteDefault)`: the decision
  scattered over the calls, three edits per changed text, and a flag
  forgotten on rewrites forever.
- **A switch of the session** to update the defaults: one place, but it must
  be turned off for production, where a release would then not deliver its
  text fixes.
- **The default at one call only**, the others with the key (the rule of
  0011): not enforced, and the key shows until the call with the default
  runs.
- **A first pass that declares every key at startup** and then calls without
  a default: kept for later; the constants are already the declarations it
  would iterate.
- **Metadata keys left as `md.<ns>.`**: no change to the catalog, but two
  prefixes per owner; the author chose the owner always first.

## Consequences

- English can no longer be corrected in the database: a correction is a code
  change, delivered by the next release.
- A translation may describe an older English text; the INFO lines of the log
  list the keys to review, until a column marks them (DDL, to discuss).
- Two constants with the same key and different texts would still fight;
  nothing checks it yet. A first pass at startup could.
- Translations are lost when a key is renamed: rename keys only before
  translating, or move their rows.
