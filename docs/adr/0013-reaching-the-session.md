# 0013. Reaching the session: current on the desktop, passed in when shared

- Date: 2026-12-12
- Status: Accepted

## Context

Code needs its session for strings, the log, the user and the engines. On a
desktop there is one session; on a server, deep code doesn't know which
request it serves. `Session` lives in `lib.app`, which depends on `db`.

## Decision

- Functionality developed for the desktop uses the current session,
  `Session.getMaster()`.
- Functionality that might be shared between the desktop and a backend
  server receives the session, or what it needs of it, passed in. Whether it
  might be shared is analyzed case by case.
- Lower packages (`db`, `task`) never import `lib.app`: they receive narrow
  interfaces that the session implements, like the `Log` of
  [0015](0015-logging-to-a-system-table.md).

## Alternatives considered

- **Passing the session everywhere**: explicit but heavy for desktop code.
- **A current session everywhere** (thread or scoped binding): convenient,
  but shared code would depend on a binding a server must manage; kept for
  later as `getCurrent()`.
- **Passing the whole `Session` to lower packages**: would make `db` and
  `lib.app` depend on each other.

## Consequences

- `ConnectionPool`, `Task` and `TaskPool` might be shared, so they receive a
  `Log`: an engine gets its session's log when the session adds it, and a
  task pool when created.
- Each new shared component needs an explicit decision on what it receives.
