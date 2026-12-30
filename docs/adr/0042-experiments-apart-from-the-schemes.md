# 0042. Experiments apart from the schemes

- Date: 2026-12-24
- Status: Accepted

## Context

The search for the direction of the price
([direction-search.md](../direction-search.md)) asks a question that may end
in nothing. It needs prices that TRX does not have, bid and ask of five
currencies, and it trains many small models that nobody will use on a chart.
The organization of the training code
([0033](0033-organization-of-the-training-code.md)) foresaw experiments as a
package beside the schemes, without saying what they are.

## Decision

- **A package `msfx.experiments`**, with one package per experiment; the first
  is `direction`. An experiment is not a scheme: TRX does not list or launch
  it, and it exports no model. It has its commands, its tests and a document
  in `docs` with its question, its rules and its results.
- **Its data may stay out of the database.** It reads the files of the
  provider directly. They go into TRX only if the experiment succeeds.
- **The rules to accept a result are written before seeing any**, and are in
  the code as they are in the document. The method is checked first on prices
  made for it, with nothing to find and with something planted.
- **A closed period is protected by the reader**, which drops its bars as it
  reads them, instead of trusting that nobody looks.
- An experiment uses `msfx.common`, never a scheme, and no scheme uses an
  experiment. What succeeds is written again, in its place, as part of a
  scheme.

## Alternatives considered

- **A scheme launched from TRX**: dialogs, contracts and progress for
  something that is run once or twice.
- **Loading the new prices into TRX first**: a second kind of quotes, mid
  prices beside the bid ones of the test server, before knowing whether they
  are of any use.

## Consequences

- An experiment that fails can be deleted without touching anything else; its
  document stays, so the same question is not asked again.
- Its commands are run by hand, with the folder of the files and the root of
  the training data as arguments.
