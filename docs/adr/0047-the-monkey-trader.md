# 0047. The monkey trader, in a view that shares its parent with that of a person

- Date: 2027-01-02
- Status: Accepted; completes [0046](0046-a-person-trades-on-the-images.md)

## Context

The result of a person or of the agent says little without knowing what luck gives by
itself, with the same costs. The author asked for a trader that decides at random, the
monkey, to be watched on the images like a session of a person. Entries at random
existed in Python among the simple rules, removed on 2027-01-02.

## Decision

- **What it does** (the author): at the first close it opens a long or a short at random, and
  holds it until one of its two orders ends it. Then it waits a number of bars at
  random, from none to those of the trade by a factor, all equally likely, and starts
  again. The factor is chosen when it starts, 2 by default, and kept in the settings
  (until later on 2027-01-02 it was fixed at 2). A position not opened, because the bar opens beyond one of its orders,
  is decided again at the next close.
- **Its orders by the same criterion as those suggested to a person** (the author): 2 and 4 units
  by default, changeable when it starts and the same for the whole session, with
  the unit of the bar where it decides. The same method calculates both
  (`PracticeSession.suggest`).
- **In Java, over the same session as a person** (`MonkeyTrader` over `PracticeSession`, without
  JavaFX): the same replay, costs and files, these under the name `monkey`.
- **The whole training period**, from the first bar with an image, and a seed, kept in the
  settings, that repeats the same monkey. The first bar with an image depends on the
  averages and the bars back, chosen at the start, so the seed repeats it only with
  the same ones, and with the same orders and wait.
- **A view of its own with a common parent**: `PracticeView` holds what both have (the
  reading, the playback, the image, the lines of the position, the results, the
  files); `ImageTradingView` adds the decisions of a person, and `MonkeyView` a button
  that runs to the end.

## Alternatives considered

- **A mode of the view of a person**: its drafts, keys and drags would have to be switched
  off one by one.
- **The entries at random of Python again**: they could not be watched on the images, and
  would bring back what was removed.

## Consequences

- One monkey is one case of luck. The spread of many is what a result has to be compared
  with, and it is left for a second step.
- A change in the common parent affects both views, so the off-screen tests of both are run
  after it.
