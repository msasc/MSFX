# 0002. The application in msfx.app.trx; the library never imports it

- Date: 2026-12-06
- Status: Accepted. What an application holds, changed by
  [0048](0048-trading-in-the-library.md): the trading is in the library.

## Context

`msfx.lib` is the base of a large internal application, and further
applications may be built on it. The first one, the trading application,
starts now as a desktop skeleton where the desktop components are developed
and tested.

## Decision

- The trading application lives in `msfx.app.trx`, its main class is
  `TRXApp` (JavaFX), and its own metadata providers are in `app.trx.md`.
- `msfx.lib` never imports from `msfx.app`. What is generic goes to the
  library (for example `Session`, `Files`, `DBMetadata`, the docks); what
  belongs to one application stays in it (its connection file, its catalog
  providers, which engines it owns).
- Desktop components are built in the library (`msfx.lib.ui`) only as the
  application needs them.
- JavaFX runs from the module path (`--module-path java/lib/javafx/lib
  --add-modules javafx.controls`), set in the launch configuration.

## Alternatives considered

- **Application code inside the library**: faster at first, but every later
  application would inherit TRX specifics.
- **A separate repository for the application**: unnecessary while one
  person develops both, and it would slow down changing the library for the
  application's needs.

## Consequences

- Library classes take what they need as parameters or interfaces, never by
  reaching into the application.
- The application keeps a few switches that only it can make, such as which
  catalog providers each engine gets.
