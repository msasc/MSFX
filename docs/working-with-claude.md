# Working with Claude: notes for a guide

Running notes on the working method of the MSFX library, collected while it is
built, as material for a guide on coding efficiently with Claude. Each entry
states the practice, why it works, and an episode where it showed.

Started 2026-11-15. Claude adds entries as new observations come up; edit
freely.

## 1. Key concepts in steps, each with its reason

**Practice.** Present a design one key concept at a time, with the reason
behind it, and ask for feedback on that step only.

**Why it works.** A single concept with its motive gives Claude a clear frame:
it works out the direct consequences and stops there. Given the whole problem
at once, it explores every branch and the design grows heavy with machinery
nobody asked for.

**Episode.** Table equality, in four steps: equality must be by value because a
front end and a back end lose object references; the structure of a column is
name, type, length and decimals; an engine is identified by a key built from
adapter, host, port and database; a table equals another by key, schema and
name. Each answer was short, and the result is simple and complete. An earlier
attempt to lay out the whole QSelect design at once had to be stopped.

## 2. Analysis first, code on "go on"

**Practice.** On design questions, ask for analysis and feedback first; say
"implement" or "go on" only when the design is agreed.

**Why it works.** It keeps half-agreed designs out of the code, and the
discussion stays cheap: changing a paragraph costs less than changing a class
and its tests.

**Episode.** The union wraps of QSelect (alias in the call, aliases enforced,
types not validated) were settled in text over several messages, then written
in one pass with their tests.

## 3. Corrections are discussed before editing

**Practice.** When a remark points at something wrong in code just written,
discuss the correction first, as any design question, and edit only on the
go-ahead.

**Why it works.** A quick fix on top of a fix piles up changes before the
design is settled ("corrections over corrections tend to be bad").

**Episode.** QSelect.getColumnList first took aliases, then became a member
list, then lost the aliases; and the rule "all columns with a domain or none"
was first fixed on the spot and interrupted. Discussing it showed a simpler
check, written by the user, based on the sizes of two lists.

## 4. Skeleton code first

**Practice.** Start from the outline of a class or method (signatures, the
core lines) before the full code. When the design is clear in mind, the user
writes the skeleton and asks Claude to comment, validate and test it. When it
is not, the user asks Claude for a skeleton, to get ideas, and shapes it from
there.

**Why it works.** Code carries the intent faster and more precisely than
prose: names, call order and usage are all in it. A skeleton is also cheap to
change, so it is a good place to try ideas before the Javadoc, the
validations, the error messages and the tests are written in the project
style.

**Episode.** QInsert (into, columns, values, select), QSelect.readList and the
Numbers utility class all started as user skeletons, completed by Claude.

## 5. Rules recorded the moment they are stated

**Practice.** When a decision is general ("this can be a general rule"), have
it written into CLAUDE.md right away.

**Why it works.** CLAUDE.md is read at the start of every session, so the rule
holds from then on without being repeated, and the code stays consistent.

**Episode.** Locals for step-by-step debugging, utility functions in their util
class, external names after an underscore, and the exceptions rule all went
into CLAUDE.md as they were stated.

## 6. Numbered questions, numbered answers

**Practice.** When Claude lists several open points, answer them by number,
one line each.

**Why it works.** Several decisions travel in one round trip, and nothing is
left unanswered by accident; Claude then lists only what is still open.

**Episode.** The design of QInsert columns, values and select was closed in a
few exchanges of "1. ... 2. ... 3. ...".

## 7. Explicit scope for database work

**Practice.** State exactly what Claude may do against a database: which
database, which tables, which kind of statement.

**Why it works.** Claude does not run DDL or change data without permission.
A clear scope turns that caution into real tests instead of offline ones.

**Episode.** "You can freely create a copy of TPIECES as TPIECES_TMP" allowed
the QInsert test to fill a table row by row and from a select, and compare the
result, on the local SQL Server.

## 8. Short reasons unlock better designs

**Practice.** Give the reason behind a preference, even in one sentence.

**Why it works.** A reason applies beyond the case at hand, so Claude can
settle related questions with it instead of asking each one.

**Episode.** "Metadata nullable flags may not match the database" settled at
once the null checks, the omitted-column checks and the type checks of
QInsert: all left to the database.

## 9. Changes across many classes, left to Claude, checked by the tests

**Practice.** Once a change is agreed, let Claude carry it through every class
it touches (signatures, callers, Javadoc and tests), and run the whole test
suite after each set of changes.

**Why it works.** A change that ripples through several classes is the most
error-prone kind to make by hand: a caller, a comment or a test is easily
missed. Claude updates them all in one pass and keeps the wording consistent,
and the compiler and the tests catch what slips through. The design discussion
that comes before, with the pros and cons of each option, is what keeps these
passes small and well defined.

**Episode.** In one day the task package went from a progress started after
counting to one progress in two phases, then gained the cancel from the
execution, the execution state with its final messages, the rename of State to
TaskState, a guard against nested waiting and the cause of a failure. Each
change touched four to six classes and the tests, which grew from 606 to 691
checks, run three times after each change. In the words of the author, a
self-described dinosaur developer: changes that "when made manually are by
default error prone" came out fast and right.

## 10. A running plan, compiled by Claude, kept in Git

**Practice.** Talk through the project's goal and plan one part at a time, and
let Claude record each part in a plan document as it is stated, with its
comments noted as points to review later. Commit and push after each round.

**Why it works.** The talk stays free and quick, because nothing has to be
settled on the spot: what is agreed is marked agreed, and what belongs to a
later step is noted with its reasons and left for then. Claude's comments
arrive while the idea is fresh and are not lost, and the document in Git
survives sessions and a change of computer.

**Episode.** In one morning the plan grew from the main goal (a trading system
built only on price series) to a forecast system, a reinforcement learning
agent, the split between a Java and a Python module, the hardware, and chart
images rendered in Java. The author deferred every design question to its
moment, but asked for each comment to be noted, as "of great help when we
arrive to that point".

## 11. A visible step at a time, tried right away

**Practice.** For user interface work, ask for one small visible feature at a
time, try it in the application, and answer with what you see ("the cursor
value doesn't fit", "I nearly can't see the drawing"). Claude renders each
visual change off screen and looks at the image before handing it over.

**Why it works.** A look settles in seconds what a description can't: a
contrast, a width, a position. Small steps keep each correction small, and the
off-screen rendering catches the obvious defects before the author spends a
try on them.

**Episode.** In one session the chart got a logarithmic scale, a series
chooser, a price axis, a time axis with two-line labels, a toolbar with
icons drawn in code, a Log/Lin button and a scroll bar. The open drop-down
first had a light list where the gray icons nearly disappeared; rendering it
off screen showed the cause at once, and the fix was checked the same way.

## 12. Every change confirmed, not only code

**Practice.** Claude asks before any change, whatever it touches: files,
settings, installs, the editor, the machine. It states exactly what it will
do, where, what comes along with it and how to undo it, and waits for a yes.
A request phrased as a question ("Can you…?") gets the plan as its answer,
not the action.

**Why it works.** The author keeps control of the environment as well as of
the code, and sees the side effects before they happen. A plan stated in a
few lines costs a round trip; an unwanted change in the editor or the machine
costs a search to find it and undo it.

**Episode.** Asked "Can you add the pending extensions for me?", Claude
installed four VS Code extensions at once, and one of them brought a fifth,
Python Environments, on no list the author had seen. The author: "You should
always ask confirmation before any changes!" The rule went into CLAUDE.md the
same day, as entry 5 recommends.

## 13. A sentence of intent, then the consequences laid out

**Practice.** State a change of direction in a few lines with its numbers
("Trend spine 377, the main parameter; context 377 × 4; horizon 377 × 1.5,
the factors as parameters"), and ask for feedback before anything is built.

**Why it works.** Claude works out what follows from it across the chain (the
positions lost at each boundary, the size of the model, what the horizon
means for each curve, what nothing reads any more) and brings the questions
back numbered. The answers then reshape the change before it is coded.

**Episode.** The question "where is sigma used?", asked while answering the
open points, showed that σ as known at each bar was two thirds of every
dataset and read by nothing since the forecaster saw only the curve. It was
dropped in the same change, and the moving average came in as a second
curve, without provisional bars, its forecast starting at t + 1.
