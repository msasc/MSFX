# 0035. A view per execution, with its console

- Date: 2026-12-22
- Status: Accepted

## Context

Long executions (the export of the training data, the training runs, later
the batch processes of the application) need a place to follow them. Plan 5.2
first imagined a single processes view, a table of forms, one per execution.
The export printed its steps to the standard output, without any view. The
task package had a progress (`Execution.getSnapshot()`) but no way for a task
to write lines for the user, as a training writes its figures.

## Decision

The author changed the first idea (2026-12-22): **one view per execution**,
docked like any view, several executions as several tabs. The view,
`ExecutionView` in `ui.task` (ADR 0034), has three bands:

- **At the top, a form with the progress**: the state and the message, a bar
  (determinate or not) with its percentage, the work done over the total, the
  start, elapsed and pending times and the expected end, then "Ended", and the
  failure only when the execution failed. The message and the bar take the
  width up to the times.
- **In the middle, the console**: the lines the tasks write, in a list that
  draws only the lines shown, in a fixed width font, following the end unless
  the user scrolls up; the stack trace of a failure is added at its end.
- **At the bottom, Start, Stop and Close**, enabled by the state. The view
  opens with the execution prepared and Start submits it, once; Stop is the
  cancel request of the task package, the tasks ending at their next check;
  Close once ended. The view can not be closed while it runs, from its tab or
  from the button of its free window. **No pause** for now.

A timer refreshes the view four times per second until the end: a snapshot,
then the new lines of the console.

**The console belongs to the task package.** `Task.notifyConsole(String)`
writes a line from any task of the group, in any phase, never blocking it.
The progress keeps the lines numbered in a ring of the last 10,000, written
without locks (a counter gives each line its number and slot; a slot is never
overwritten by an older line), the oldest dropped and counted. The view reads
from a position, `Execution.getConsole(fromLine)`, which returns the lines,
always consecutive, and the next position: nothing is consumed, so any number
of readers can follow the same execution.

**A total revised as the work goes** (added with the training, ADR 0036): a
task that learns its total while it works revises it with
`Task.reviseTotalWork(long)`, and the total of the group changes by the
difference; the estimates follow, and a total below the work done leaves
nothing pending until the end.

## Alternatives considered

- **A single processes view, a table of forms**: one place for every
  execution, but each form small, without room for a console; the docks
  already give tabs, free windows and closing.
- **The console in the view only, fed by a callback of the task**: the task
  would depend on the user interface, and an execution followed by nobody, or
  by two views, would need more machinery. Kept in the progress, the lines are
  read like the snapshot.
- **A queue consumed by the view**: lines read once are gone for a second
  reader, and a view opened late sees nothing.
- **Pause**: the tasks have no pause point yet; it comes when a process needs
  it.

## Consequences

- `View.setClosable`, `DockManager.closeView` and the button of a free window
  bound to the closable property of its view; `Dates.toHMS`; the texts of the
  view in `LibTexts.Execution`.
- TRX: Samples > Sample task tries the view; the export of the training data
  runs in it, its steps on the console instead of the standard output.
- A task in a pool of one thread that runs a parallel stream must give it the
  common pool: a parallel stream runs in the pool of the thread that starts
  it (the export went from 5 to 55 seconds before that).
- An execution waiting in its pool for a free thread is in the counting
  state: its group's counting message tells it (the training runs say
  "Waiting for a free place for the run").
- Later: pause, the two-level progress of the batch processes, copying from
  the console, and exiting the application with an execution running, not
  handled yet.
