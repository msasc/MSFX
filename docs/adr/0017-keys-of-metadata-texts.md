# 0017. Keys of the metadata texts in STRINGS

- Date: 2026-12-12
- Status: Accepted (resolution by the catalog in
  [0018](0018-catalog-resolves-metadata-texts.md)); the form of the keys
  superseded by [0026](0026-texts-owned-by-the-code.md): the owner-first
  namespace leads, then `md`, like `lib.sys.md.table.LOGS.title`, and the
  code owns the English text.

## Context

Tables have a title and a description; columns and domains a header (table
views), a label (form views) and a description; possible values a label.
They are written in English in the catalog providers and must be shown in
the working language of the session, through the localized strings of
[0011](0011-localized-strings.md). Each text needs a key in `STRINGS`.

## Decision

Keys are generated from the metadata, never typed:

```
md.<ns>.table.<TABLE>.title
md.<ns>.table.<TABLE>.description
md.<ns>.table.<TABLE>.column.<COLUMN>.header
md.<ns>.table.<TABLE>.column.<COLUMN>.label
md.<ns>.table.<TABLE>.column.<COLUMN>.description
md.<ns>.table.<TABLE>.column.<COLUMN>.value.<VALUE>
md.<ns>.domain.<DOMAIN>.header
md.<ns>.domain.<DOMAIN>.label
md.<ns>.domain.<DOMAIN>.description
md.<ns>.domain.<DOMAIN>.value.<VALUE>
```

- `md.` groups the metadata texts apart from the strings of the code
  (`ui.`, `trx.`).
- `<ns>` is the logical name of the catalog provider: `sys` for the system
  tables of the library, `trx` for TRX, `cma` for CMA. Never the schema nor
  the database alias: the system tables get a different schema in each
  application, and tables of the same name in two schemas share their texts.
- Kind segments (`table`, `column`, `domain`, `value`) precede the name they
  qualify; the attribute is always the last segment.
- Names keep their defined form (upper case); fixed segments are lower case.
- A column uses, attribute by attribute, its own key for a text it sets
  itself, the key of its domain for a text taken from the domain, and no key
  when it has neither (it shows its name). Possible values follow the same
  rule. Each domain text is translated once.
- The text written in the provider is the English default of
  `getString(key, def)`; once written, the database owns it.
- A copy of a table column (in a select) keeps the keys of its origin; texts
  set by a view get keys of the application (`trx.`), settled with the views.
- `STRING_KEY` was widened to 1024 for these keys (see 0011); the worst case
  with names of 128 characters is about 296.

## Alternatives considered

- **Keys without kind segments** (`md.sys.LOGS.LOG_ID.header`): shorter, but
  a table and a domain of the same name would share keys, and a name could
  not be told from an attribute.
- **The schema in the key**: the same table would be translated once per
  application and per schema.
- **One key per column for every text**: CMA has 4759 columns on 176
  domains; texts taken from a domain would be repeated and translated per
  column.
- **Lower-case names**: against the rule that external names keep their form;
  keys are generated, so case is always the same.

## Consequences

- md needs the namespace of the provider of each table and domain, and a
  column needs the name of its domain and whether each text is its own
  (done in [0018](0018-catalog-resolves-metadata-texts.md):
  `CatalogProvider.getNamespace()`, and `Column(name, domain)` records them).
- md keeps both versions of each text (done 2026-12-12): `set…Default` for
  the English definition, `set…Locale` for the text in the language of the
  session (set by the catalog, or by a view for its own columns), `get…Default`
  and `get…Locale` returning what was set, and the plain `get…` returning the
  locale text if set, otherwise the default, otherwise its fallback. The
  locale text is what STRINGS resolves, English when there is no translation.
- TODO: the labels of possible values have their keys, but are not localized
  in the first stage: it implies keeping the strings in step with changes in
  the list of values.
- The same column name in two tables has two keys; avoiding repeated
  translation of the same English text is a job for the translator.
