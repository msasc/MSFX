# 0034. User interface packages by component

- Date: 2026-12-22
- Status: Accepted. The chart is in `lib.trade.ui.chart` since
  [0048](0048-trading-in-the-library.md); `lib.ui` keeps the components shared by
  every application.

## Context

The chart view grew into many classes (the view, its panes, axes, layers,
indicators, tools, icons and the data without JavaFX), and they were moved to
`ui.chart` and its sub-packages. The rest of the user interface stayed in
`lib.ui`: the desktop and the docks, but also the tree menu and, recently, the
view of a long execution. As the views of plan 5.2 come (tables, forms), the
root package would mix the core of the desktop with every kind of view.

## Decision

The author takes it as a rule:

- **`lib.ui` holds only the core of the desktop**, what every component uses:
  `Desktop` (the frame and the reporting of exceptions), `Action` and
  `ActionExit` (an action belongs to the desktop, ADR 0019, whatever launches
  it: the menu today, buttons, popup menus or keys later), `Forms` (the rules
  of every form dialog), and the docks: `View`, `DockManager`, `Dock`,
  `DockPane`, `ViewWindow`.
- **Each component in its own sub-package**, with all its classes: a kind of
  view and what belongs only to it, its dialogs, styles and helpers.
  - `ui.chart`: the chart view, with its own sub-packages.
  - `ui.menu`: the tree menu, `MenuView` and `MenuOption`.
  - `ui.task`: the view of a long execution, `ExecutionView`, named after
    `lib.task`, whose executions it shows.
  - Later views follow the rule: a table view in `ui.table`, a form view in
    `ui.form`.
- **A component reaches the core only through public members.** Whatever a
  component needs of a view is a public method of `View`, like
  `setClosable`, not a package-private one opened for it.

## Alternatives considered

- **Everything in `lib.ui`**: the root would mix the core with every kind of
  view, and grow with each one.
- **The docks in their own `ui.dock`**: every view depends on `View` and
  `DockManager`, and the docks are linked by package-private members
  (`View.getTab`, `Dock`, `ViewWindow`) that would have to become public only
  to cross a package line. They are the frame itself, part of the core.
- **The actions in `ui.menu`**: the menu is only the first place that
  launches them.

## Consequences

- `MenuView` and `MenuOption` moved to `ui.menu`, `ExecutionView` to
  `ui.task`; `MenuView` makes its tab not closable through the public
  `View.setClosable`.
- The tests of the user interface stay in `test.claude.ui`, few merged
  classes as for the rest of the tests.
