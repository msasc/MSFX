# 0015. Logging to a system table, written in the background

- Date: 2026-12-12
- Status: Accepted (retention and a viewer pending)

## Context

The library had only `// TODO Use Logger` placeholders printing stack
traces. Log files need roll-over strategies; a table removes them, since old
entries are deleted by date. Under [0012](0012-sessions-self-contained.md)
each session logs to its own system database.

## Decision

- System table `LOGS`: LOG_ID (a time-ordered UUID, 36), LOG_TIME, LOG_LEVEL
  (ERROR, WARNING, INFO, DEBUG, TRACE, as possible values), SESSION_ID,
  USER_ID, HOST_NAME, THREAD_NAME, SOURCE (normally the class), MESSAGE
  (2000, cut if longer), EXCEPTION (the stack trace, no length limit).
  Primary key LOG_ID, index on LOG_TIME. Reserved words avoided.
- `msfx.lib.log`: `Log`, the narrow interface lower packages receive
  (`error`, `warning`, `info`, `debug`, `trace`), `Level`, and `ConsoleLog`
  (standard error).
- The session's log builds each entry when it is written (with the writing
  thread), queues it, and a background thread of the session inserts the
  entries in batches with `QInsertBatch`; closing the session writes what is
  left. Writing to the log never waits for the database and never fails.
- Before the system tables are set, after closing, or when a batch fails,
  entries go to the standard error; the log never writes its own failures to
  the table.
- Minimum level INFO by default (`Session.setLogLevel`).
- Identifiers from `util.UUIDs.timeOrdered()` (version 7 layout, random bits
  from `ThreadLocalRandom`, so no static state).

## Alternatives considered

- **Files with roll-over**: the complexity this avoids.
- **Synchronous inserts**: every log call would wait for the database, and a
  database failure would reach the code that logs.
- **An identifier of an instance plus a counter**: two columns and a counter
  to keep; a random UUID would fragment the clustered key.
- **The user packed into SESSION_ID**: see
  [0014](0014-users-identification-first.md).

## Consequences

- Swallowed exceptions are written to the log (rule in CLAUDE.md).
- Pending: retention (a periodic delete, perhaps per level) and a log viewer
  in the application.
- A bug surfaced: a column whose possible values have no label can't be
  copied, since `Copier` rejects the null labels; the levels got labels, and
  the bug is reported, not fixed.
