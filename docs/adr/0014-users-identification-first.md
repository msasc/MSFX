# 0014. Users: identification first, access control later

- Date: 2026-12-12
- Status: Accepted (first stage)

## Context

Several users may run the same application against the same database. The
log needs to know who did what, and every desktop session has the same
identifier, `MASTER`. Security was postponed in
[0003](0003-desktop-layout.md).

## Decision

- Separate identification (who is this) from access control (what may they
  do). Identification now; permissions later, in their own tables.
- System table `USERS`: USER_ID (30, upper case, primary key), USER_NAME
  (100), LANGUAGE (3). Email, phone and the rest come with security.
- `Session.setUser(userId)`, after the system tables are set: the user is
  read in upper case and its language becomes the working locale; ADMIN is
  created if missing, so a new database is usable; any other unknown user is
  rejected. The row is kept as a `Record` (`getUser()`, `getUserId()`).
- Development runs with ADMIN until there is a login.
- The session's registry identifier stays `MASTER`; the user is a property
  of the session.

## Alternatives considered

- **The user as a suffix of the session identifier** (`MASTER.ADMIN`):
  rejected for the log in favour of a USER_ID column, easier to filter; two
  desktops with the same user are told apart by HOST_NAME.
- **A password column now**: deferred until the login is chosen (a dialog
  with a password, or the operating-system user mapped to an application
  user).

## Consequences

- New user columns need a manual ALTER until "Update database" exists (see
  [0010](0010-missing-tables-created-at-startup.md)).
- Access control will be its own design.
