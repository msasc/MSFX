# 0046. A person trades on the images, in a view of its own

- Date: 2027-01-02
- Status: Accepted, chosen by Claude at the request of the author, to be reviewed
  once tried; completes [0044](0044-trading-agent-and-its-simulator.md) and
  [0045](0045-rules-of-a-position-in-java-and-python.md)

## Context

Before an agent is trained, a person trades in its place: with the same images, the
same actions and the same costs. It shows whether the images say enough to
decide, and leaves trades to compare with those of the agent. The player of the
images goes back, jumps to a date and shows the time, which a person who trades
must not have.

## Decision

- **A view of its own**, `ImageTradingView`, opened from Training > Trade on the
  images... It shares with the player the image on the screen (`ImagePane`), what
  plays it (`PlayTimer`) and the dialog, and none of what the person must not see:
  there is no way back, and the dates are told only at the end. Prices are never
  shown, only percentages.
- **The sheets of the position belong to the images**: the entry with a circle at its
  bar, the stop loss and the stop profit, each an `ImageObject`. The methods of the
  objects receive the position, null when out, and the scale widens to hold its
  levels. The player draws without them, and the training will draw with them.
- **The orders are dragged on scene nodes over the image** (`OrderLine`), which are not
  part of it: only the person has them. The scale does not change during a drag.
- **A decision is a draft until it is accepted.** To accept it plays the next bar, where
  it is executed, and the view stays paused. There is no third state, accepted and
  still waiting.
- **Only the training period**, by the same cut as the datasets, from a bar at random
  with 2,500 bars ahead at least. The validation is kept to compare with the agent.
- **The session has no JavaFX** (`PracticeSession`): the replay, the orders suggested, how
  far they can go, the results.
- **Each session leaves a folder in `runs/trading`**, beside those of Python, written
  whole after each decision and each trade ended: the settings with the costs, the
  decisions, and the trades in the format of Python with the changes of their
  orders, under the name `person`. A session without decisions leaves nothing.

## Alternatives considered

- **A mode of the player**: one view less, but half of its controls would have to be
  hidden, and a mistake would show the future.
- **The orders dragged on the pixels of the image**: the image would be drawn again at
  each move, and the handles and the colors of the person would enter in what the
  agent sees.
- **The sessions in tables of the database**: nothing asks for them yet, and the trades of
  Python are in files; the chart of the trades will read both alike.

## Consequences

- A session can be closed at any moment without losing what was decided.
- The start is at random, so a person who repeats can fall on a period already seen;
  the images have no date or price to recognize it.
- The person sees the result of each order in percentage, which the agent does not.
- The times in the decisions are those of the bar at whose close they were taken; the
  execution is at the next one.
