# 0019. Desktop actions and exception reporting

- Date: 2026-12-12
- Status: Accepted (first-stage skeleton in `msfx.lib.ui`: `Action`,
  `Desktop`, `MenuOption`, `MenuView`, `ActionExit`)

## Context

The desktop launches every function from the tree menu
([0003](0003-desktop-layout.md)), and views will have actions of their own
(a bar of buttons, context menus, shortcuts). In Swing an action chain
started in a class implementing `Action.actionPerformed`; JavaFX has no
action abstraction: `Button` and `MenuItem` take a plain
`EventHandler<ActionEvent>`, `TreeView` fires no action at all, and the
shared presentation of a Swing `Action` (text, enabled state) is done in
JavaFX by binding control properties.

Handling and logging exceptions at every point they can be thrown makes the
code cumbersome. They should be reported in one place, and handled inside
the code only where catching and continuing makes sense.

## Decision

- **An abstract `Action` in `msfx.lib.ui`**, a template method like
  `Task.executeTask()` in `lib.task`:
  - `protected abstract void perform() throws Exception`: the work, which
    lets its exceptions pass;
  - `public final void execute()`: calls `perform` and catches `Exception`
    around it; no subclass can bypass it;
  - it implements `EventHandler<ActionEvent>` with a final `handle` that calls
    `execute`, so the same object is set on a `Button` or a `MenuItem`; the
    tree menu calls `execute` itself.
- **The desktop is given at construction**, so `handle` needs nothing else to
  call `execute`. The session is reached with `Session.getMaster()`
  ([0013](0013-reaching-the-session.md)).
- **One class per real action**, named and debugged step by step; an abstract
  class can't be a lambda.
- **Reporting.** The catch of `execute` writes the exception to the session
  log (`log.error`, the source being the action's class) and shows it in a
  dialog, with the message and the stack trace in an expandable area, its
  texts from `getString` with `ui.` keys. It catches `Exception`, runtime
  exceptions included (this is the end of the chain, where they are
  reported, not wrapped), never `Throwable`; an `Error` passes. An
  `InterruptedException` sets the interrupted flag again before it is
  reported.
- **The FX thread's own handler.** Code on the FX thread that is not an
  action (property listeners, cell factories, drag handlers, code passed to
  `Platform.runLater`) can only throw runtime exceptions, which are bugs. The
  desktop sets, at startup, an uncaught exception handler on the FX thread
  (`Thread.setUncaughtExceptionHandler`, on that thread, not the JVM-wide
  default) that reports them the same way. It is a hook, not a catch of
  `Throwable`.
- **Local handling only where continuing makes sense**: a batch where one
  failed record should not stop the rest, a cleanup after the work.
- **Long work** goes to `lib.task`: an action submits a `TaskGroup` to the
  session's `TaskPool` and returns. Exceptions inside the tasks don't reach
  `execute`; the task keeps them as its failure, shown from the `Execution`
  snapshot by the processes view or a view's status bar. `javafx.concurrent`
  is not used: `lib.task` does not depend on the user interface and serves a
  server as well.
- `execute` does only the exception handling for now. Access control (once
  there is a login) and logging the start of a menu option would go there;
  not opening a view twice belongs to the desktop method that opens views.

## Alternatives considered

- **Raw `EventHandler`s**: the JavaFX idiom, but no checked exceptions, and
  every handler would have to catch and report on its own.
- **A functional interface `Action` plus a single dispatcher** that calls it
  inside the `try`: keeps lambdas, but each caller must remember to go
  through the dispatcher; the abstract class closes that path.
- **ControlsFX `Action`**: rebuilds the Swing model, but it is an external
  dependency and an open design.
- **Catching and logging where the exception is thrown**: cumbersome, and
  reports would differ from one place to another.

## Consequences

- Application code throws: actions, tasks and FX callbacks don't catch,
  except where continuing makes sense.
- Shared actions of a view (one action on a button and a context menu item,
  with a common enabled state) are left for the table view, which needs
  them: then a text, a disabled property and an accelerator, with the
  controls bound to them.
- If many trivial actions appear, a small subclass taking a functional body
  can be added then.
- Open: a task's failure is kept in the task and the execution but not
  logged; the pool or the execution should log it, like the actions do.
