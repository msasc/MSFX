# 0003. Desktop layout: a tree menu and views, no menu bar or toolbar

- Date: 2026-12-06
- Status: Accepted (the frame and docks exist; the views are to build)

## Context

The application will have hundreds of options and several kinds of work
open at once: charts, tables, long processes, forms. Screen space matters,
especially for charts.

## Decision

- No multiple-document interface with a menu bar and a toolbar on top: they
  take too much space and a menu bar does not scale to hundreds of options.
- The options live in a **tree menu with a search**, which is itself a view.
- Everything is a **view**: the tree menu, a console any thread can write to,
  charts, tables (the table maximized, status and action bars at the bottom,
  an optional top form), a processes view for long executions, and forms
  (modal or not, including record forms built from md metadata with automatic
  layout and foreign key lookups).
- The menu can't be lost, and the application keeps total control of the
  views.
- The author lists the views; they are not proposed by Claude.

## Alternatives considered

- **Classic menu bar and toolbars**: familiar, but wasteful and hard to
  navigate with many options.

## Consequences

- The record form needs md metadata rich enough for labels, validation and
  foreign key lookups; the library may grow for it.
- How views are arranged is decided in [0006](0006-docking.md).
- Security and log-in were postponed when this was decided; see
  [0014](0014-users-identification-first.md).
