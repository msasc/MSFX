# 0044. The trading agent on an image of the chart, and its simulator

- Date: 2026-12-31
- Status: Accepted; completed by [0045](0045-rules-of-a-position-in-java-and-python.md),
  the commission and the rules of a position in Java too. **Changed on 2027-01-02**: the
  simple rules, the rivals of the agent, were removed by the author, as the remains
  of an earlier approach, with the command `simulate`, its option in TRX and the
  `Policy` they shared with the agent. The simulator stays, to train the agent, and
  nothing launches it until then. Who the agent is compared with is open.

## Context

The second main part of the trading tool is an agent that trades, trained by
reinforcement learning. It learns by trading over the history many times, so it
needs something that plays the market: it takes each action, executes the
orders, charges the costs and gives the reward. The rules of that simulator
decide what the agent can learn, and a mistake in them would make it win where
nobody can. The whole design, with what is agreed, proposed and open, is in
[trading-agent.md](../trading-agent.md).

## Decision

- **The observation is only an image of the chart**, monochrome, with a sheet
  for each object: the prices, the averages, the position and its two orders. It
  holds no prices, only heights relative to the last close, always at the middle,
  so it serves any instrument and time frame.
- **The images are built in Java**, all of them, those of the training and those of
  the player, so an object is defined once and never programmed again in Python.
  An object is a class that draws its own sheet (`ImageObject`), without JavaFX,
  and its averages are those of the indicators of the chart. An image is drawn like
  the charts, at any size and with lines of one pixel, never enlarged. The player
  draws, at the size of its window, those of all the bars of a series of the
  database, without a position; the size for the training is decided with the
  network. In the
  training the agent passes its position to Java, which adds it to the image.
- **The position**: out, long or short, one contract, always with a stop loss and
  a stop profit. A decision at each closed bar, executed at the open of the next
  one with the slippage against. A stop loss is filled at its price or at an open
  beyond it; a stop profit only if the price goes through it; both in one bar,
  the stop loss first.
- **The costs** are parameters of the server and the instrument, in points: spread,
  slippage and swap of a night, long and short. They are in a new table,
  `TRADING_PARAMETERS`, and each run can multiply them.
- **The simulator is in Python**, the package `msfx.trading`, many episodes at once,
  because the agent will ask it for millions of steps from the same process. TRX
  reads the costs, computes the weights of the averages
  ([0040](0040-one-dataset-of-prices.md)), launches it with the command
  `simulate` and shows it ([0036](0036-training-launched-from-trx.md)).
- **Who decides is a `Policy`**, the only hierarchy: the simple rules now, the agent
  later. The simulator does not know which one it is, so all are judged alike.
- **The simple rules are the rivals** the agent has to beat: staying out, always
  long, always short, the crossing of two averages, and a hundred traders that
  enter at random.
- **Every trade is recorded**, in a file for each rule and period in the folder of the
  run, to be drawn on a normal chart. The closed period of a dataset is never
  simulated.
- **A step at a time**: the simulator, the images, the trades on the chart, the eye of
  the network, the agent with fixed orders, the agent that chooses them. Each one
  waits for the author to see the one before.

## Alternatives considered

- **A frame of values**, some 14 numbers, instead of the image: easier to train.
  The author foresees that the image is better, and it is what a trader looks at.
- **The images drawn in Python**, on the graphics card, measured at some 76,000 a
  second and with nothing to pass between the processes: every new object of the
  Java program would have to be programmed in Python too.
- **The simulator in Java**: the rules beside the charts, but each step of the
  training would cross from one process to the other.
- **The costs as columns of `INSTRUMENTS`**: the startup creates missing tables and
  does not change the existing ones.
- **The bid and the ask apart**: the difference is minor in trades that last weeks.
  The whole spread is charged at the entry.

## Consequences

- A result can be explained trade by trade, and the costs of a broker are changed
  in a row of a table.
- On random prices every rule loses about its costs, which is a permanent test of
  the simulator.
- The instruments without a row in `TRADING_PARAMETERS` can not be simulated.
- Each step of the training goes from Python to Java and back with the images. Its
  cost is to be measured before the agent is trained.
- The unit, the average daily range, is calculated in Java for the images and in
  Python for the orders, with tests that hold the same numbers.
- `TaskPythonRun` follows any process of the launcher; the training and the
  simulation only start theirs.
