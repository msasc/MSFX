# 0006. Docking: views in docks of one frame, detached views as free windows

- Date: 2026-12-09
- Status: Accepted (first-stage sample in `msfx.lib.ui`)

## Context

The views of [0003](0003-desktop-layout.md) should be arranged in the style
of VS Code: docks with tabbed views placed and split along the main window,
and views detached to get the most space. JavaFX has no docking framework.

## Decision

- Our own docking in `msfx.lib.ui` (`View`, `Dock`, `DockPane`,
  `DockManager`, `ViewWindow`), no external library.
- **Only one frame has docks**: the main window, a tree of split panes whose
  leaves are tab panes. A tab dropped on the centre or the tab row of a dock
  joins it; dropped near an edge, it splits the dock.
- **A detached view is a free window** out of any tab pane: undecorated,
  with a thin bar of its own (title, maximize or restore, close). Dragging
  it by the title moves it; released over a dock of the frame, the view
  returns there. Maximizing covers the screen's working area.
- Free splits rather than fixed areas; no saved layout yet.

## Alternatives considered

- **External libraries** (DockFX, TiwulFX, BentoFX): not needed, and the
  author prefers controlling the library.
- **Detached windows that hold docks**: rejected for one framework.
- **A drag strip and a return button inside a decorated window**: kept the
  native border but cost space, which detaching is meant to gain.
- **`StageStyle.EXTENDED` with a `HeaderBar`**: a JavaFX 26 preview feature
  that failed at runtime; dropped for the undecorated window.

## Consequences

- Undecorated windows lose native edge resizing and Windows snap; resizing
  by the edges can be added if needed.
- The tab row is always the join zone; edges are measured below it.
- `test.claude.ui.TestDocks` drives the real mouse and is run by hand.
- Open: saving and restoring the layout, which needs a registry of view
  types; the menu movable but not closable; the active view.
