# The trading agent: reinforcement learning

The knowledge gathered for the development of the trading agent, the second
main part of the trading tool (plan [4.2](project-plan.md)). Started on
2026-12-30, and updated as the design is discussed, so the development starts
from what was concluded and not from memory. Built so far: the simulator, where
the agent will be trained, and the player of the images, steps 1 and 2 of section 9
([ADR 0044](adr/0044-trading-agent-and-its-simulator.md)), the rules of a
position in Java, steps 3.1 and 3.2
([ADR 0045](adr/0045-rules-of-a-position-in-java-and-python.md)), and the view
where a person trades, step 3.3
([ADR 0046](adr/0046-a-person-trades-on-the-images.md)), and the monkey trader
([ADR 0047](adr/0047-the-monkey-trader.md)).

**Where we are (2027-01-02)**

- **Step 1**, the simulator, is built. The simple rules that traded in it, and the option
  of TRX that launched them, were removed on 2027-01-02: the author did not like them,
  the remains of an earlier approach. Nothing launches it until there is an agent.
- **Step 2**, the images in Java and their player, is built and accepted by the author.
- **Step 3 has changed** (author, 2027-01-01): instead of looking at the trades of the
  simple rules, a person trades in the player, in the place of the agent, and then
  sees their trades on the normal chart (section 9, "A person in the place of the
  agent"). Steps 3.1 and 3.2 are built (section 9, "Steps 3.1 and 3.2"), and the
  table of the database has the commission and the costs agreed. **Step 3.3 is built**,
  for the author to try it (section 9, "Step 3.3, trading on the images").
- **The monkey trader**, that decides at random, is built (section 9, "The monkey
  trader"), for the author to try it.

**Agreed on 2027-01-01, for step 3**

- **The action rules** of the two orders, the same for the person and the agent
  (section 4): suggested at the entry, changed there or later, the stop loss only
  towards the price, and no other restriction.
- **The entry and the close always at the next open**, less or plus the costs. If that open
  is beyond one of the two orders, the position is not opened.
- **A commission** added to `TRADING_PARAMETERS`, and the values of the costs of EURUSD
  (section 9).
- **How a person plays** (section 9): the player runs, the person stops it, and every
  decision pauses it by itself.
- **The order of the steps**: 3.1 to 3.5, then the agent, then 3.6.
- **The call at a level is left for later**: trading in the player works without it.

**What comes next**

**Step 3.4**, the trades on the normal chart, chosen by the author on 2027-01-02. It starts
with the strategies as programs and their sessions in two tables of the database, whose
design is agreed and not built (section 9, "The strategies and their sessions"). The
points still to answer are at the end of that section. Of the four points of step 3.3
that Claude chose at the request of the author, the folders of the sessions are
replaced by the tables, and the other three are still to be discussed.

**Open**

- **How the agent is judged**, without the simple rules as its rivals (section 9, "How a
  result is judged"); perhaps against the sessions of the author.
- How the agent points at a level for its two orders, before step 6.
- **Open, for step 4**: the size of the images of the training.

Each conclusion says how firm it is:

- **Agreed**: decided by the author. It can be reopened at any moment.
- **Proposed**: suggested by Claude, waiting for the author.
- **First version**: chosen by Claude at the request of the author, to be
  improved with the results of the tests (section 9).
- **Open**: a question without an answer yet.
- **To review**: agreed before, but something it depends on has changed.

The design goes backward and forward: defining a part may change another one
already defined. When that happens, the part is rewritten as it is now, those
that depend on it are marked to review, and the change goes to the record of
section 8 with its reason, so what was discarded, and why, is not lost.

## 1. The status of each part

| Part | Status | Defined so far | Missing | Depends on |
|---|---|---|---|---|
| Approach | Agreed, with its stages | Incremental: a simple agent first, more only when it passes (section 6) | The rules to pass from a stage to the next | |
| Source of profit | Open | Nothing; no direction to count on (section 7) | Where a profit could come from | |
| Transition | Agreed; time frame and episode, first version | A frame at every closed bar; the market is read, the account calculated; the order within a step (section 4); bars of H01, episodes of 2,500 bars (section 9) | | Reward, for the episode |
| Position and its prices | Agreed | Out, long or short, always with a stop loss and a stop profit; who ends it, the fills, the worst case; the initial rule of the two orders, and the action rules to change them: the stop loss only towards the price; spread, slippage and swap as parameters, with a multiplier (section 4) | | Transition |
| Observation | Agreed; its details, first version | Only an image of the chart, monochrome, a sheet for each object; the vertical scale logarithmic, relative to the last close, always at the middle of the height, with the highest and the lowest seen and a margin; the price as a line and as high to low (section 5); drawn like our charts at any size, with lines of one pixel; 610 bars, the grid (section 9); the sheets of the market built, in Java, with their player, and their look accepted by the author; those of the position built | The size of the images of the training; supports, trend lines and the forecast, later | Transition, position, actions, reward, source of profit |
| Actions | Agreed for stage 1; to review with the action rules | Out: stay out, open long, open short. In a position: hold, close (section 6), and move the two orders (section 4) | The distances to choose from, when the agent sets the two orders, and the moves it is offered | Position, source of profit |
| Reward | Agreed for stage 1 | A percentage of the position, the change of each bar, less the costs (section 6) | | Actions, transition |
| Policy and algorithm | First version | A small convolutional network, its eye trained first, then PPO (section 9) | | All the others |
| Training and evaluation | First version; to review | The periods, the trials, the rules to accept a result (section 9) | Who it is compared with, and the numbers of the acceptance, before the first run | All the others |
| Record and display of the trades | Required by the author; the record of a person built, in files; its tables agreed | Every trade recorded and shown on a normal chart of the same instrument and time frame; the sessions and their trades in two tables (section 9) | The tables, to build; the display, step 3.4: how it is drawn and chosen | Position |

Agreed on 2026-12-30: the reinforcement learning algorithm is the next target,
the transition is discussed first, and the development is incremental. On
2026-12-31: a frame arrives at every closed bar, and the position with its
prices and costs (section 4), the actions and the reward of stage 1 and the
stages (section 6). The author leaves the small pending details to Claude's best
judgement; they are written here all the same. Later on the same day the author
left to Claude too the network, its training and the rest of the pending points,
as a first step to be improved over executions of tests (section 9).

## 2. The theory in short

An **agent** acts in an **environment**, receives a **reward** and learns the
behaviour that collects the most reward over time. Nobody tells it the right
answer, as the forecast is told. It suits decisions in sequence, where each one
changes the situation of the next and its result may come much later.

### The parts of the problem

These are defined by us:

| Part | What it is | In trading, for example |
|---|---|---|
| Environment | All that is outside the agent, with its rules | The history, the costs, how orders are filled |
| State | The full real situation | The whole market and the account |
| Observation | The frame the agent receives, the part of the state it sees | Recent prices, the forecast, its open position |
| Action | What the agent can do | Buy, sell, hold, close |
| Step | One turn of the loop: a decision, time advances, a new frame | One bar, if the agent decides at every bar |
| Transition | The rule that leads from one situation to the next, given the action | The next bar arrives, the position changes |
| Reward | A number at each step | The change in profit, less the costs |
| Discount, γ | How much later rewards count, from 0 to 1 | 0.99 looks about 100 steps ahead |
| Episode | One full run, from its start to its end | A stretch of history, or a trade |

- **The observation must be sufficient.** The theory supposes that it holds all
  the past that matters. In a market it never does; a window of the history, or
  a network with memory, makes up for part of it.
- **The reward is the goal.** The agent maximizes what is written, not what was
  meant. Without costs in it, it learns to trade all the time.

### The parts of the agent

- **Policy**: the behaviour, which action in each situation. The final product.
- **Value**: the reward expected from a situation on, discounted.
- **Advantage**: how much better an action is than what the policy usually does
  there.
- **Model of the environment**, optional: a prediction of what will happen.

It learns by comparing, at each step, what it expected with what it got:

```
error = reward + γ · value(next situation) − value(situation)
```

A positive error raises the value, and makes the action that led there more
likely. That is how a late reward reaches the decisions that caused it.

### The families of algorithms

| Family | What it learns | Examples |
|---|---|---|
| By value | The value of each action, then takes the best | Q-learning, DQN |
| By policy | The behaviour directly | REINFORCE |
| Actor-critic | Both: the actor acts, the critic judges | A2C, PPO, SAC |

They also differ in whether they learn only from what the present policy does
(PPO) or from stored experience too (DQN, SAC).

### How the parts work together

In the training, over and over:

1. **Collect**: the policy acts, exploring, and each step is kept.
2. **Judge**: the critic measures how much better or worse each step went than
   expected.
3. **Improve**: the critic corrects its estimates, and the actor makes the good
   actions more likely.
4. **Evaluate**: from time to time, without exploring, on data never seen; the
   best version is kept.

In use only the policy remains. The training is less stable than that of the
forecast, because the policy changes the data it learns from, so results must
be judged over several runs.

## 3. What is special about trading

1. **Our actions do not move the price**, for small sizes. The history can be
   replayed, and the result of every action can be calculated, not only that of
   the one taken.
2. **Only the position and the costs link one decision to the next.** Without
   costs, limits or accumulated risk, each bar would be a decision of its own,
   and a supervised forecast would be enough. Reinforcement learning is worth
   its complexity in managing a trade: when to enter, how long to stay, how much
   to risk.
3. **There is one history, and it is noisy.** The agent goes over the same years
   again and again, and can memorize them. This is the main danger.
4. **It does not create information.** It finds the best use of what the
   observation holds.

## 4. The transition

It has two parts of a different nature:

- **The market**: the next bar arrives. It is read from the history, and the
  action does not change it.
- **The account**: the position, its open profit and the costs paid. It depends
  on the action, and is calculated exactly.

Nothing in it has to be learned or simulated.

### The order within one step (agreed)

1. Bar `t` closes.
2. The agent receives the observation, only with what is known at that close.
3. It decides an action.
4. The order to enter is filled, with its cost (see "The position and its
   prices").
5. Bar `t + 1` passes and closes; if it crossed the stop loss or the stop
   profit, the position ended inside it.
6. The account is updated and the reward calculated.
7. The new observation is made, and the loop starts again.

### The position and its prices

Defined by the author on 2026-12-31:

| Position | What it is | Stop loss | Stop profit |
|---|---|---|---|
| Out | No position and no order of any kind | | |
| Long | A contract bought at a time and price | A sell order below the entry | A sell order above the entry |
| Short | A contract sold at a time and price | A buy order above the entry | A buy order below the entry |

- **The entry**, only from out, is **always** filled at the open of the next bar, against
  us by the costs (confirmed by the author on 2027-01-01, for the person too). It is the close of the bar of the decision, or nearly, when the
  next bar follows at once, and the real price when a weekend comes between.
- **Who ends a position**: the stop loss, the stop profit, or the agent, which
  sees in the observation that the position is still open and can close it at
  any closed bar, filled like an entry.
- **A position is not inverted in one step.** When the agent closes, it waits for
  the next observations to decide whether to open another one.
- **The stop loss** is executed when the price reaches it, at its price with the
  slippage. If a bar opens beyond it, at that open with the slippage.
- **The stop profit** is a limit order, executed at its price or better, never
  with slippage against us. Within a bar the price has to go through it, not
  only touch it, and it is filled at its price. If a bar opens beyond it, at that
  open, a slippage in our favour.
- **The worst case, always.** When a bar crosses both orders, the stop loss is
  taken as the first.

A protected position limits the loss of a trade from the first stage, in the
training as in reality.

### The last details of the position (agreed)

1. **The two orders are measured from the price of the entry**, the one filled,
   and work from that same moment: the bar of the entry can already end the
   trade. They stay until the position ends, and disappear with it. Since
   2027-01-01 they can be changed in between, by the action rules below.
2. **When the agent closes**, the position ends at the open of the next bar, and
   the rest of that bar no longer counts for its two orders.
3. **When an order ends the trade within a bar**, the agent is out at the close of
   that bar, and can open again from there, with no forced wait.
4. **A position has no maximum duration.** The swap and the two orders already
   limit it.
5. **What a position keeps**: the side, the time and price of the entry, and the
   prices of its two orders. Once ended, also the time and price of the exit,
   the reason (stop loss, stop profit, the agent, the end of the data), the costs
   by kind and the result in points. The agent does not need all of it, but the
   evaluation does.

An episode that ends with a position open does not close it (section 9).

### The action rules (agreed)

Settled by the author on 2027-01-01. **They are the same for the person and for the
agent.**

1. **At the entry, the two orders are suggested and can be changed.** They are
   validated by their side: in a long the stop loss below and the stop profit
   above, in a short the other way.
2. **During the position, the two orders can be changed**, with the same validation.
3. **The stop profit moves freely**, normally to increase the profit, but not only:
   "let the profit run".
4. **The stop loss only moves towards the price**, following it, and never increases its
   distance: "cut the loss, never let it increase".

| | Stop loss | Stop profit |
|---|---|---|
| Long, at the entry | Anywhere below | Anywhere above |
| Long, during the position | Only up, below the price | Up or down, above the price |
| Short, at the entry | Anywhere above | Anywhere below |
| Short, during the position | Only down, above the price | Up or down, below the price |

**No other restriction, by decision of the author** (2027-01-01). The orders come from a
scenario, as technical analysis teaches, and not from a distance:

- **The scenario** is what is expected of the price, normally suggested by a pattern: a
  support, a resistance, a head and shoulders.
- **The stop loss goes at the price where the scenario is discarded.** Near or far, it is
  the pattern that says it.
- **The stop profit goes at the price the scenario is expected to reach.** What comes
  later may suggest that it will not be confirmed, so to bring the stop profit
  nearer is as valid as to move it away.
- **Any limit would take the freedom** from a person to decide with these patterns in mind,
  and from an agent to discover them.

So a widest stop loss, a warning about the stop profit brought nearer, a rival that
trails its stop loss and an order in which the agent learns the rules, all proposed
by Claude, are set aside. They come back only if the tests show a need.

What follows from it (agreed on 2027-01-01):

- **The orders are placed at a price, seen on the image**, and not as a number of units.
  The 2 and 4 units are only where they appear at first: they know nothing of the
  pattern.
- **The agent needs to be able to point at a level too.** A short list of distances, as
  proposed below, would be a restriction like the others. To settle with its
  actions, before step 6.

How the rules are read and completed (agreed on 2027-01-01, built in Java):

- **The distance grows by itself when the price moves in our favour**, and that is not a
  change. What is forbidden is to move the order away: once moved, there is no
  way back.
- **During the position the side is that of the last close, not of the entry.** So the
  stop loss of a long can go above its entry, and then it protects a profit.
- **A change is decided at the close of a bar and works from the open of the next one**,
  as any other action. If that bar opens beyond the order, it is executed there.
- **Closing by hand stays**, as until now.
- **Every change is kept in the record of the trade**, with its bar, for the chart and to
  compare the result with that of the orders never moved.

### The costs (agreed)

- **Spread and slippage are apart, and both are estimates.** A broker normally
  guarantees a maximum spread. The slippage varies with the orders that reach
  the broker, and grows in a panic, which cannot be foreseen: an average is used.
- **Both are parameters of the server and instrument.**
- **The spread is a fixed value to start with.** Most futures and CFDs that trade
  24 hours have a much greater spread while the underlying stock or index is
  closed, so a formula by the hour may come later.
- **The estimates are enough for swing trading.** They matter more in intraday
  trading, with several operations a day.
- **Bid, ask or mid: no difference is made** (first version). The author insists that
  these details matter little in swing trading: the spread is charged whole at
  the entry, for a long and for a short, and the orders are compared with the
  prices of the bars as they are. The total cost is the same; only the moment
  an order is reached may differ by a spread, 1 point against the 140 of a stop
  loss.
- **The swap is another parameter of the server and instrument.** It is the
  interest charged or paid for each night a position stays open, also called
  overnight financing or rollover. In forex it comes from the difference of the
  interest rates of the two currencies, in CFDs from the money the broker lends
  for the whole value of the contract, always with the margin of the broker. It
  is different for long and short. Futures have none, but a position held past
  the end of a contract has to be moved to the next one.
- **The swap is two fixed values**, long and short, in points for each night, and
  always a charge or zero, never a payment. Zero is for the instruments without
  swap. It is taken from the reward of the bar that passes the hour of the
  charge, normally 17:00 in New York; the nights of the weekend are charged
  together on one day of the week, a triple swap. The real values changed with
  the interest rates over the years of the history, even from a charge to a
  payment, so the agent must not learn to live on a payment that may not come.
- **The commission is one more parameter** (agreed on 2027-01-01, built): some
  instruments have it. In points, charged at every execution, the stop profit
  too, and zero where there is none. It is kept apart from the price filled, like
  the swap, so it does not move the two orders.
- **The values are estimates taken from what real brokers publish**, where possible
  (author, 2027-01-01).
- **A multiplier of the costs, a parameter**, to test how the agent reacts when
  they increase or decrease: 1 the estimates, 2 the double, 0 no costs.

### Possible enhancements

- A parameter not to open positions at the last bar of Friday.
- To invert a position in one step, from long to short or the other way.
- The spread by a formula of the hour, in the time zone of the market and not in
  UTC, because of the summer time.

### Who sets the prices of the two orders (agreed as a first approach)

| Option | What the agent does | For | Against |
|---|---|---|---|
| A. A fixed rule | Chooses only the side | The fewest actions, the easiest to understand | The agent learns nothing about the distances |
| B. The agent, at the entry | Chooses the side and one of a few distances for each order | Learns to separate the orders | More actions to learn from the same history |
| C. The agent, also during the trade | Moves them, too | Can protect a profit | Close to what closing by itself already gives |

The author expects the agent to learn to separate the orders correctly, with the
worst case as its guide. That needs B. Agreed: A first, as the rival to beat,
then B within stage 1. C was left for when something showed it was needed; since
2027-01-01 it is part of the action rules. In all of them:

- **The distances are multiples of the recent volatility**, not points, so they
  mean the same in calm and in moved periods, and in every instrument.
- **They are much greater than the range of a bar and the costs.** With a cost of
  2 points, a stop loss at 20 pays 10 % of its risk, and one at 100 pays 2 %.
- **The widest stop loss has a limit set by us.** A reward in points does not
  see the risk, so the agent may learn to put it as far as it can, winning often
  and losing much from time to time. Set aside on 2027-01-01: no limits at this
  point (the action rules). The danger stays noted, to be watched in the tests.

**The distances are to be trained and optimized** (author, 2026-12-31); the
initial rule serves only the first time. The only rule that always holds is the
side: in a long the stop loss is below and the stop profit above, in a short the
other way. Proposed by Claude: the agent chooses from a list of distances, which
sets by itself a nearest and a furthest one, since without a furthest one the
agent could put the stop loss so far that it is as if there were none. To review
since 2027-01-01: a list of distances limits where the agent can put its orders.

**The initial rule (agreed).** The unit is the range of a day, high less low,
averaged over the last 20 complete days before the entry. The stop loss goes at
2 units from the entry and the stop profit at 4, both parameters, fixed during
the trade. With days of 70 points in EURUSD, for example, 140 and 280 points.
Since the scale of the image is in percentage (section 5), the unit is the
average of the daily ranges in percentage, and the distances are applied as
percentages of the entry (agreed): the orders and the image have to share the
unit.

**The two orders do not create a profit.** With no direction foreseen, moving
them only exchanges how often a trade wins for how much: a loss at 20 points and
a profit at 40 wins one time in three, zero before costs. With a cost of 2 points
a trade, 38 won against 22 lost, it takes 36.7 % of wins not to lose. That
difference is what the agent has to find.

### To decide

1. **The time frame of the bars.** Shorter bars give more decisions, but the
   costs weigh more against each move. Proposed: H01, by the bars back of the
   image (section 5).
2. **Where an episode starts and ends.** A fixed stretch of history, or a trade
   from its entry to its exit. Left until the reward is discussed.

## 5. The observation (proposed)

The state, all that exists, is a term of the theory: nobody has it in a market.
What is designed is the observation, and it has two sources:

- **The market**: the same whatever the agent does, like the recent prices or
  the forecast.
- **The account**: the situation of the agent itself, the result of its actions.
  It must be in the frame: with the same prices, the right decision is not the
  same out of the market as with a position open.

**The account has the position and the distances from the price to its two
orders.** What matters is what the price does from now on, and the two orders
decide where the trade ends. The first proposal, only the position, was made
before the position had orders. The rest comes when another part needs it:

| Data | When it is needed |
|---|---|
| Open profit | With a reward that looks at the risk |
| Bars since the entry | With a maximum length of a trade |
| Size of the position, average price | With a variable size |
| Balance | When the size depends on it |

### The image of the chart (agreed, its details being discussed)

Agreed on 2026-12-31: **the observation is only the image**, without a list of
values beside it; it is **monochrome**, and its vertical scale has **no prices**. The
author foresees that an image is better than a series of values, as the study
quoted below reports.

Proposed by the author on 2026-12-31. A frame holds, apart from the situation of
the position:

- **An image of the last bars**, counted back from the last one received. How many
  is a parameter of the learning strategy, set by the time frame and the periods
  of the indicators.
- **In it, a list of objects chosen by configuration**: the bars, the indicators,
  the supports, resistances, trend lines and other drawings that bring out a
  behaviour of the price, and the forecast if it is in the list.
- **No axes of price or time**, so the last close, the position and its two orders
  are marked graphically: the position as a level, with a circle if its entry is
  within the image, and the orders as levels.
- **Optionally (set aside later), the closes of the frame** and values of the
  indicators, as numbers.

What it gives: objects of any number and shape, that do not fit in a fixed list
of values; no raw prices or dates by construction; and a person can look at what
the agent sees.

What to be careful with:

- **It adds no information**: all that is drawn is calculated from the same
  prices. It is another way to show it, perhaps an easier one to learn from.
- **The network has to learn to see before it learns to trade**, with tens of
  thousands of pixels and few independent trades. The danger of memorizing is
  greater than with a few values.

Suggestions of Claude (proposed):

1. **A sheet for each object** (agreed). It separates beforehand what the network
   would have to separate by itself, with more training and more errors
   (author). A monochrome image is one grid of numbers, 0 where there is nothing
   and 1 where there is a stroke. Instead of one grid with everything, a stack
   of grids of the same size, like transparent sheets, each with one object. The
   same cell is the same time and price in all, and the network receives the
   stack at once. The sheets put together are the image a person looks at.
   Objects of one kind, like the supports, share a sheet. The sheets to begin
   with:

   | Sheet | Object | When out |
   |---|---|---|
   | 1 | The line of the closes | Drawn |
   | 2 | High to low, a vertical stroke for each bar | Drawn |
   | 3 | An average | Drawn |
   | 4 | The slowest average, that of the greatest period plus smoothing | Drawn |
   | 5 | The position: its level, and a circle if the entry is within the image | Empty |
   | 6 | The stop loss, a level | Empty |
   | 7 | The stop profit, a level | Empty |
   | 8 | The grid (first version, below) | Drawn |

2. **The vertical scale** (agreed on 2026-12-31, after three versions, section 8).
   - **Logarithmic, over the prices of the instrument**, which are not visible.
   - **A height is a factor of the last close**: 1.00 the close, 1.05, 1.10
     above, 0.95, 0.90 below. So it serves for any instrument.
   - **The averages count for the limits too (first version)**: at the left edge
     they come from bars before the image, and may be beyond all its prices.
   - **The last close is always at the middle of the height** (author). Above it is
     dearer than now, below cheaper; the network finds the price always in the
     same place, and a move up takes as many rows as the same move down, so a long
     and a short are seen alike.
   - **The highest and the lowest of the bars back only have to be seen**, and the
     levels of the position and its orders too. The image reaches the same
     distance above and below, that of the value farthest from the last close,
     with a margin measured in average daily ranges, in percentage (one, to begin
     with). Nothing is cut or left out.
   - **What it costs**, measured on EURUSD H01, training and validation: the prices and
     averages of a typical image use 51 % of the height, and 72 % if the limits
     were fitted to them. The same detail takes 1.4 times the height.
   - **An entry older than the image** loses its circle and keeps its level.
   - **The grid.** The factors are not visible to the network, and with limits that
     follow the prices a calm month and a moved one fill the image the same. A
     sheet with horizontal lines shows the size: a continuous one through the last
     close and dotted ones at round percentages, the same above and below (author),
     close together in a moved image, far apart in a calm one.
   - **The interval of the grid is the same in all the images of a training.** If it
     changed from one to another, the agent could not know which one it sees, as
     it does not see the numbers. It is 1 % in EURUSD H01 (agreed): 9 lines in a
     typical image, from 3 to 17 in 9 of 10. Other instruments and time frames
     need another one.
3. **The bars back: a factor of the longest period of the indicators** (agreed),
   like 2 × 377 = 754, or 610 in the scale of Fibonacci.
   - **H01 with 610 bars (first version)**: some 25 trading days, a bit more than a
     trade lasts on average, with the averages studied in H01, the WMA of 89
     smoothed by 55 and the WMA of 377. It has some 140,000 frames in 23 years of
     EURUSD, and the H04 proposed before, with 120 bars, needed bars that are not
     downloaded.
   - The averages are calculated with the bars before the image, so they start at
     its left edge.
   - **The image is drawn like our charts** (author): it can have any width and
     height, each bar takes its share of the width, and every line is one pixel
     wide. It is drawn at its size and never enlarged.
   - **The size of the images of the training** is open, decided with the network
     (step 4): the more pixels, the slower the training. One of 1,800 by 800 has 12
     times the pixels of one of 610 by 200, where each bar has one pixel.
4. **The objects by an automatic rule, with only the bars known at the close.** A
   line drawn by hand has seen what came after, and nobody can draw the lines of
   tens of thousands of frames. Supports and trend lines need their rule defined
   first, so the first image has the bars and two averages.
5. **The market and the account apart.** The sheets of the market are nearly always
   the same whatever the agent does. Not always: when the levels of the position
   are beyond the prices, the scale widens and they are drawn again.
6. **The exact values beside the image**: discarded, the observation is only the
   image.
7. **The eye trained first**, with a task that has an answer at every bar, like
   which of the two orders would be reached first, and then used by the agent. To
   see with the algorithm.
8. **The image compared with the values**: discarded with them.

#### Bars, a line or points (agreed: the line, and high to low, two sheets)

Raised by the author on 2026-12-31: the decision relies only on the close, the
rest of the bar has to be analyzed by the network to find out whether it matters,
and one point for each close leaves more freedom for the number of bars and the
size.

- **The open says almost nothing** in a market of 24 hours: it is the close
  before.
- **The high and the low do say something**: how much the price moved within the
  bar, and what it reached and left. They also execute the two orders. But the
  orders are at 2 and 4 daily ranges, and a bar of H04 is about 0.4.
- **All that was tested for the direction were closes**, with no gain (section 7).
  The high and the low have not been tested, so they are not to be discarded
  for good.
- **Points alone are hard to see** for a network, which looks at small squares of
  the image: from a close to the next there are some 4 pixels in H04, so they
  would be loose points. A line joins them and shows the direction and the
  strength of each move, with the same information.

Agreed: a line through the closes, one pixel wide, and the high to low in a sheet of its own,
aligned with it, both from the beginning. The simulation goes on using the whole
bars to execute the orders.

What others found (excerpts read on 2026-12-31, not the full papers): Jiang,
Kelly and Xiu, *(Re-)Imag(in)ing Price Trends*, Journal of Finance 2023, forecast
the returns of US stocks from images of their bars, 3 pixels a day, with a moving
average; a review says that the images did better than the same data as series,
and a replication gives a direction right near 53 % of the times. They had
thousands of stocks to learn from; we have one series. For reinforcement
learning there are works with images of candles on stocks and cryptocurrencies,
but none was found that compares images and values on forex.

### The rules of the frame (proposed)

1. **Only what is known at the close of the bar.**
2. **No raw prices and no dates.** A price of 1.10 or a year identifies a period,
   and lets the agent memorize what came after. Everything is a distance or a
   change.
3. **One unit for all**, the average range of a day, the same that places the two
   orders. So a value means the same in calm and in moved periods, and compares
   directly with the distances to the orders.
4. **An object has to earn its place.** Objects are added one at a time,
   and stay only if they improve the result on data not used to train, over
   several runs.

**There are not many trades to learn from.** With no direction, a
trade with the orders at 2 and 4 daily ranges takes about 20 trading days to
reach one of them (calculated for a random walk, not measured on the history).
That is some 12 trades a year one after another, and fewer than 300 in the 23
years of EURUSD, although there are about 140,000 hourly bars. The agent closing
by itself makes them shorter, and trades started at other bars add some variety,
but they share the same prices.

### The values (discarded on 2026-12-31, kept as a reference)

| Group | Values | Number |
|---|---|---|
| Recent movement | The change of the price in the last 1, 5 and 20 days | 3 |
| The swings | The distance from the price to a fast and a slow average, and the slope of each | 4 |
| Volatility | The range of the last day and that of the last 5 days, against the average of 20 | 2 |
| Time | The hour and the day of the week, of New York | 2 |
| Account | The side (out, long, short), the distance to the stop loss, the distance to the stop profit | 3 |

In hourly bars, the fast average is the WMA of 89 smoothed by 55 (section 7) and
the slow one a WMA of 377, some 16 days.

### Left out at first (proposed)

- **The forecast.** Its line is calculated from the same closes, so it brings
  nothing the averages do not hold. Its range is learned and could say how much
  movement to expect, but it needs a model that was not trained on those bars.
  It is the first group, or object of the image, to try next.
- **The open profit and the time in the trade.** What was won or lost does not
  change what the price does from now on; the distances to the orders say what
  is left.
- **The costs.** They are fixed in a run, so they say nothing at each bar.
- **Other markets, news and interest rates.** The closes of other currencies did
  not help to foresee the direction (section 7).

## 6. An incremental approach and its stages (agreed)

The author's idea: to start with a position of one contract and a reward in
points, and leave for later the increase of a position, the average price, the
leverage, the currency and the balance.

**Why.** With a fixed size, points and currency differ only by a constant, so
nothing is lost. And the size multiplies a result, it does not create it: an
agent that loses with one contract, after costs, loses more with several. So the
first stage answers the question that decides all the rest, with the fewest
things that can fail.

| Stage | Adds | Question it answers |
|---|---|---|
| 1 | One contract with its stop loss and stop profit, one instrument, percentage less costs | Is there any profit after costs? |
| 2 | Risk: a reward that looks at the losses, limits over several trades | Is it bearable? |
| 3 | Variable size: average price, currency | Does the size improve it? |
| 4 | Capital: balance, leverage, margin | How much can be risked? |
| 5 | Several instruments | Do they compensate each other? |

A stage starts only if the one before passes rules written beforehand.

**What it costs.** An agent of one stage does not serve in the next: with other
actions and another observation it is trained again. And a simple stage can
discard an idea that needed something of a later one; when a stage fails, this
is asked before closing it.

### Stage 1

- **The actions depend on the situation (agreed)**, and those that make no
  sense are not offered, so there are no invalid orders:

  | Situation | Actions |
  |---|---|
  | Out | Stay out, open long, open short |
  | Long or short | Hold, close |

  To review: with the action rules of section 4, moving the two orders is an
  action of a position too.
- **The reward is a percentage of the position**, less the costs (agreed on
  2026-12-31, before in points). In points, the same move weighs more when the
  price is higher: in an index that has multiplied by five, the last years would
  weigh five times the first ones.
- **The reward of a bar is the change of that bar**, as a percentage of the price
  of entry, not the whole distance to it, which would count the same profit
  again at every bar: a trade that wins 1 % in its first bar and stays there three
  bars more would add up 4 % instead of 1 %. So the bars add up exactly to the
  result of the trade. The results are shown in points too.
- **The costs are there from the start**, in percentage too, each time the position
  changes. Without them the stage would answer another question.
- **A position is not inverted in one step** (agreed, section 4): wanting the
  other side while in a position is not among the actions.

### Waiting for the author

Where the discussion stands on 2026-12-31: the design of the first version is
complete and its steps accepted (section 9). Being discussed: the episodes, rounds
and passes of the training, and the images generated on the fly.

## 7. What is known before starting

From the forecast and its tests ([forecast-system.md](forecast-system.md),
section 15, and [direction-search.md](direction-search.md)):

- **Nothing tested foresees the direction of the price**: neither the closes of
  the series, nor those of other currencies, nor the gradients, the velocity or
  the acceleration of the averages. So the first question of the design is where
  a profit could come from: from how long to stay, when to leave, how much to
  risk, or from nothing.
- **A line of the average is not a line of the price.** The average going the
  way of its line does not make a trade win.
- **The forecasts must not leak the future.** The line is arithmetic and learns
  nothing. Its range is learned, so the agent must be given ranges of a model
  that was not trained on those bars.
- **The costs decide.** The spread almost doubles around 17:00 in New York.
- **An average to describe the big swings**, if the observation needs one: a WMA
  of 89 smoothed by 55, no other formula tried being visibly better.

And from the plan ([4.2](project-plan.md)):

- **Something to beat.** The agent is worth its complexity only if it beats
  something simpler after costs. What, is open since 2027-01-02 (section 9, "How a
  result is judged").
- **Care with luck.** The rules to accept a result written before seeing any; a
  trial on prices with nothing to gain and on others with something planted;
  several runs; evaluation only on later data, with a closed period.

## 8. Record of changes

What was agreed and later changed, with its reason, the newest last.

| Date | Part | Before | Now | Why |
|---|---|---|---|---|
| 2026-12-31 | Observation | A frame of 14 values, or both compared (Claude's proposal) | Only the image of the chart | The author foresees that the image is better, as a study on US stocks reports |
| 2026-12-31 | Observation, vertical scale | 7 average daily ranges up and down from the last close, at the center | From the lowest to the highest of the bars back, with a margin; heights as factors of the last close | It has to hold any number of bars back, a factor of the longest period (author) |
| 2026-12-31 | Observation, vertical scale | Fitted from the lowest to the highest, the last close at any height (Claude's choice) | The last close always at the middle; the highest and the lowest only have to be seen | The author expected it at the middle; the price now is always in the same place, and up and down are alike |
| 2026-12-31 | Observation, size | One pixel wide for each bar, 610 by 200, enlarged by the player (Claude's proposal) | Drawn like our charts, at any size, every line one pixel wide; the player fits its window | Enlarged, the lines were too thick compared with our charts (author) |
| 2026-12-31 | Observation, grid | Continuous lines every 2 average daily ranges (Claude's proposal) | The last close continuous, the others dotted, one every average daily range | The last close is told apart from the others, and there can be more of them (author) |
| 2027-01-01 | Observation, grid | A dotted line every average daily range | At round percentages, the same up and down, 1 % in EURUSD H01 | Round values, easier to read (author); and the same interval in all the images shows how moved the market is |
| 2026-12-31 | Observation, bars back | 120 bars of H04 (Claude's proposal) | A factor of the longest period of the indicators | The image has to be in accordance with its indicators (author) |
| 2026-12-31 | Episode | A position open at the end is closed at the last close (Claude's proposal) | It is not closed, the episode is only cut | The end is artificial, and closing would teach something false (question of the author) |
| 2026-12-31 | Reward | In points | A percentage of the position | The scale is in percentage, more generic (author) |
| 2026-12-31 | Steps | The trades on the chart second, the images third | The player of the images second, the trades on the chart third | The author expected to see first the sequence of images; it does not depend on the trades, and their opinion of the images may change the network |
| 2026-12-31 | Images | Drawn in Python, on the graphics card (Claude's proposal) | All built in Java; the agent passes its position to be added | An object defined in the Java program is not programmed again in Python (author) |
| 2026-12-31 | Position and its prices | A bar that opens beyond the stop profit fills it at its price (Claude's reading) | At that open, better than its price | A limit order is executed at its price or better (author) |
| 2027-01-01 | Position, its two orders | Fixed during the trade; moved only if something showed it was needed | Suggested at the entry and changed there or later, the stop loss only towards the price | "Let the profit run" and "cut the loss, never let it increase", for the person and the agent (author) |
| 2027-01-01 | Position, its two orders | A widest stop loss set by us | No limit but the side, and the stop loss only towards the price | The orders come from a scenario and its pattern; a limit would take the freedom to decide with it, or to discover it (author) |
| 2027-01-01 | Costs | Spread, slippage and swap | And a commission at each execution | Certain instruments have it (author) |
| 2027-01-02 | Training and evaluation | No trader at random after the removal of the rules | The monkey trader, in Java, watched on the images | Asked by the author |
| 2027-01-02 | Observation, averages and bars back | Fixed averages, fast and slow; the bars back of the monkey fixed | Chosen at the start, without labels: the slowest by its period plus smoothing | Asked by the author |
| 2027-01-02 | Training and evaluation | Simple rules as the rivals of the agent, with an option of TRX to simulate them | Removed; who the agent is compared with is open | The remains of an earlier approach, that the author did not like |
| 2027-01-02 | Record of the trades | A folder of files for each session, in `runs/trading` | Two tables, `TRADING_SESSIONS` and `TRADING_TRADES` (to build) | The sessions have to be chosen, listed and compared, and there will be more strategies (author) |
| 2027-01-02 | Strategies | A table of strategies and their versions | No table: the program owns its definition, and the session keeps what explains it | It would only copy what the programs say (author) |

## 9. The first version

On 2026-12-31 the author left to Claude the network, its training and the points
still pending, as a first step to be improved over executions of tests. All of
this is a starting point: nothing of it has been tried.

### The trades recorded and displayed (required by the author)

**Every trade is recorded and displayed on a normal chart of the same instrument
and time frame, to analyze the result by eye.** This is not negotiable.

- **The record**: a file of trades in the folder of each run, with the data of
  section 4 (what a position keeps), for the training, the validation and the
  final test apart. Since 2027-01-02, by design, in tables of the database ("The
  strategies and their sessions").
- **On the chart (first version)**: a layer with the entry and the exit of each
  trade as marks, up for a long and down for a short, a line that joins them, in
  one color if it won and another if it lost, and the levels of the stop loss
  and the stop profit while it was open. The run and its period are chosen from
  a dialog, and a list of the trades takes the chart to any of them.
- **Details (proposed on 2027-01-01, for step 3.4)**: the list under the chart, in the same
  view, with a divider; a row takes the chart to its trade with the zoom that fits
  it whole, since half of them last more than 300 bars; the two averages of the
  image on the chart from the start; the price scale fitted to the orders of the
  selected trade only; the lines of the orders with a step where they were moved.

### The choices

| Point | First version |
|---|---|
| Instrument and time frame | EURUSD, H01 |
| Image | 610 bars, a size to be decided in step 4 (610 by 200 pixels proposed before, a pixel a bar), the eight sheets of section 5 |
| Averages | WMA of 89 smoothed by 55, WMA of 377, proposed; chosen at the start in the three views (2027-01-02) |
| Grid | A line every 1 % from the last close |
| Unit | The average range of 24 bars over the last 480, in percentage: in H01 the daily range of 20 days; it replaces the day so it serves any time frame |
| Orders | 2 and 4 units, fixed; then the agent chooses the stop loss among 1, 2, 3 and 4, and the stop profit among 2, 4, 6 and 8 |
| Episode, training | 2,500 bars, some 100 days, from a bar at random, out at the start; a position open at the end is not closed, the episode is only cut |
| Episode, evaluation | The whole period, in one go; a position open at the end is valued at the last close, with the costs of closing it, and marked as open |
| Discount | 0.998 for each bar, which looks some 500 bars ahead, as long as an average trade |
| Periods | The cut of the datasets: 70 % to train, 15 % to validate, 15 % closed until the end |

### The network and its training

The network has two parts:

- **The eye**, a small convolutional network: small windows go over the image and
  recognize strokes, then combinations of strokes, until the image is reduced to
  a short list of numbers. Small on purpose, against memorizing.
- **The decision**: from those numbers, the probability of each action (the
  policy) and the result expected (the value). The actions that make no sense in
  the situation are not offered.

The training has two steps:

1. **The eye first, with known answers.** At every bar of the training period it
   can be calculated whether a long and a short opened there would have reached
   the stop profit before the stop loss. The eye learns to foresee it. It also
   says early whether the image holds something useful. Half of its images have
   a position drawn, opened at a bar at random, and the question is then whether
   that one reaches its stop profit first, so the eye learns to see the sheets of
   the position too.
2. **The agent, with PPO**, an actor-critic algorithm (section 2) known for being
   stable, with few actions like ours. It starts with the eye already trained.

**The image upside down.** In a pair of currencies, an image turned over with long
and short exchanged is another valid example, which doubles the variety. It is
not valid for indices, which tend to rise.

### Episodes, rounds and passes (proposed)

The training period of EURUSD H01 has 103,233 bars, from May 2003 to November
2019; validation 22,124 and the closed period 22,130.

| Word | What it is | First value |
|---|---|---|
| Episode | A stretch of history, from a bar at random | 2,500 bars, some five trades of average length |
| Round | Many episodes advance at once, a piece each; then the network learns from what was lived | 64 episodes × 256 bars = 16,384 decisions |
| Repetitions | How many times it learns from the same round before it is thrown away | 4 |
| Pass | As many decisions as bars has the training period | 41 episodes, 6 rounds |
| Limit of a run | When it stops, but it can be extended | 50 passes: 2,000 episodes, 5 million decisions |

- **The same episode is never repeated.** The start changes, so the cuts are others;
  the agent decides otherwise, so its positions are others; and half of the
  episodes go upside down. But the prices behind are the same, and after many
  passes it can memorize them.
- **An episode ends without closing the position** (raised by the author). Its end is
  not an event of the market, only the place where we stop looking. To close by
  force would charge costs and cut trades for a reason the agent cannot see, and
  would teach it something false. The critic gives instead the result it expects
  from that situation on, the value of section 2, and the learning goes on as if
  the episode continued.
- **The validation decides which version is kept, not when to stop.** Every 2 passes
  the agent trades the whole validation period, without exploring, and the best
  version is kept. The run goes on to its limit, or until the author stops it:
  in reinforcement learning the improvement may come after a long time without
  any, and a stop by itself after 10 passes, proposed before, could cut it.
- **More rounds do not bring more history.** In a game each play is new; here all of
  them go over the same 16 years. If the training keeps improving and the
  validation does not, it is memorizing, and going on does not help. The more
  versions are tried on the validation, the more likely the best one is luck,
  which is why the closed period is kept for the end.
- **The start of the behaviour matters.** An agent that does not know yet chooses at
  random at every bar: with one half for closing, its trades would last two hours
  and it would never see an order reached. So it starts very inclined to hold and
  to stay out, about one change in 200 bars, and learns from there.
- **The eye does not change at first.** While the agent learns, only the decision is
  trained, which is much smaller and memorizes less. Letting the eye go on
  learning is a later trial.
- **Each setting is run five times** with different starts.
- The eye has its own training: all the bars of the training period in a different
  order in each pass, 10 passes at the latest, with the same stop by validation.

### Stopping and continuing a training (required by the author)

A training can be stopped, saved, and continued later from the point where it was.

- **What is saved**, at the end of a round, is all that is needed to go on as if it
  had not stopped: the network, the state of the algorithm that adjusts it, the
  counters, the state of the random numbers, the bar and the position of each
  of the 64 episodes, the best version so far with its result, and the measures
  already taken. The network alone is not enough.
- **When (proposed)**: on Stop, after finishing the round, and by itself every 10
  minutes, so a power cut loses that at most. The file is written apart and then
  takes the place of the one before, so there is always a good one.
- **From TRX (proposed)**: Stop in the execution view, and Continue on a run that was
  stopped or reached its limit, where only the limit can be changed.
- **Any other change is a new run**, or the results could not be explained. It can
  start from the network of another one, and notes which.
- **How it is checked**: a training in one go and another stopped in the middle and
  continued have to give the same.

### The images are built in Java (agreed on 2026-12-31)

Decided by the author, against a first version of that day that drew them in
Python: **all the images, to be trained or not, are built in Java**. An object is
defined once, in the Java program, and never programmed again in Python. The
player needs no position. In the training the agent passes its position to Java,
which adds it to the image. Built, step 2 below.

### The images, generated on the fly (agreed; how they reach the training, proposed)

- **They cannot all be made beforehand**, because the position is in them. At each
  bar the entry could be any of the last hundreds of bars, long or short: some
  100 million different images.
- **The part of the market could be**: five sheets of 610 by 200 are 76 KB for each
  bar at one bit a pixel, 11 GB for the whole series. But when the levels of the
  position do not fit the scale widens and they change, and any change of the
  bars back, the averages or the size would need all of them again.
- **Made once, before**: the logarithms of the prices and the averages, and the unit,
  a few numbers for each bar.
- **An image is always the same for the same bar, position and settings**, so none
  is saved: that of any decision of any trade can be drawn again to look at it,
  beside the trade on the chart.
- **A player of the images** (asked for by the author on 2026-12-31): it shows them in
  sequence, bar after bar, without any position, with a small delay between one
  and the next, drawn by the same Java code that will draw those of the training.
  Later the same player can replay a trade with its position.
- **The speed of the drawing, measured on 2026-12-31**: from 10,000 to 17,000 images
  of 610 by 200 a second with the five sheets of the market, in one thread, and some
  3,500 of 1,800 by 800; several threads can draw at once. The 5 million of a run are some 5 to 8 minutes of one
  thread.
- **How they reach the training** (proposed, step 5): at each step Python gives the bar
  and the position of its 64 episodes, identified by the time of the bar, and Java
  returns the 64 images through memory shared by the two processes, some 8 MB.
  The images of a round are kept in the graphics card for its repetitions, some
  2 GB, so none is asked for twice. This passage is not measured yet, and it is
  before settling it.

### Watching the agent (asked for by the author on 2026-12-31)

A tool that, on request, shows the images of a training like the player does, with
the positions taken, which the agent passes back to Java, to understand by eye
what happens inside. Not planned yet. How it could be (proposed):

- **What is kept is not the images but the decisions**: the bar, the position, the action
  taken and how sure the agent was of each action. Java draws the same image
  again from the bar and the position, so little has to be written.
- **At the speed of a person**: the training takes thousands of decisions a second,
  which nobody can follow. The player shows one of the episodes from its
  decisions, at the delay chosen, while the training goes on without waiting.
- **Beside the image, not in it**: the action, how sure the agent was of each one, and
  the result of the trade so far. The agent does not see them.
- **The same tool for a finished run.**

### The averages and the bars back, chosen at the start (author, 2027-01-02)

In the player, in the view where a person trades and in the monkey's:

- **Two averages, always WMA**, each with its period and its smoothing, proposed as 89 and
  55, and 377 and 1, none.
- **They are not labelled fast and slow.** They can be written in any order: the slowest is
  that of the greatest period plus smoothing, and its sheet is always after the
  other, so the order does not change the image.
- **The bars back**, 610 proposed, from 50 to 2,000 and not less than the greatest of the
  periods and the smoothings.
- **Each session keeps them** in its `settings.json`.

The averages need bars before the image, so these values change the first bar with an
image, where the monkey starts: the same seed gives other trades with other values, and
two monkeys are compared only with the same ones.

### A person in the place of the agent (idea of the author, 2027-01-01)

The trades of simple rules have no reasoning behind them, so looking at them
teaches little (author), and the rules were removed on 2027-01-02. Instead, a person plays in the player: buys, sells,
closes or waits, with the same image, rules and costs as the agent. The author
sees three uses:

- **To look at trades that were thought**, on the normal chart.
- **To train people.** In production the bars arrive so slowly that there is time to
  change a decision, and to end with the wrong one.
- **To compare a person with the agent.**

How it could be (proposed):

- **In the player, not in a dialog at each bar**: buttons and keys, the position
  drawn on the image, the result beside it. Nothing pressed is to wait.
- **A suggestion that can be hidden**: the crossing of the averages now, the agent
  later, and a pause when it changes, if wanted.
- **Neither the date nor the price shown until the end**, and the start at random, since
  a person may remember the history.
- **Every decision is kept**, not only the trades. So each close made by hand can be
  compared with what the two orders would have done alone: what it cost, or saved,
  to change the decision. This measures what the speed of the player alone does not
  train: with the bars fast there is no time to doubt.
- **The result beside that of random traders over the same bars**, since with few trades
  luck is large (step 1).
- **Compared with the agent only over bars it was not trained with**, the same for both.
  The closed period stays closed for people too.

#### How a person plays (agreed on 2027-01-01)

**The player does not wait for a decision at each bar.** It runs, and the person stops it
when there is something to decide: in H01 nearly all the bars ask for nothing, a
trade lasts some 300, and to confirm each one would tire and teach nothing.
Three ways to advance, changed at any moment:

- **Running**, at the delay chosen, which can be changed while it runs.
- **Paused**, with the space bar, for as long as wanted.
- **Bar by bar**, with the right arrow, for the moments that need attention.

**Every decision pauses by itself**, so nobody is late because of the speed:

1. **Buy or Sell** pauses, and the two orders appear on the image at their suggested
   places, over the last close.
2. **The lines are dragged** to the levels seen. Beside them, what would be lost and won,
   in percentage.
3. **Accept or cancel.** Accepted, the next bar arrives and the entry is filled at its
   open. Cancelled, nothing happened.
4. **In the position**, to press on a line pauses, and it is dragged within the action
   rules. Close is filled at the next open.
5. **When an order ends the trade it pauses**, and shows how it ended and the result.

- **Until the next bar arrives, a decision can be undone.** Once it arrives there is no
  going back, neither to the bar nor to the decision.
- **A call at a level** (left for later, agreed on 2027-01-01): the person puts a line where
  the scenario would begin, and the player runs fast and pauses when a bar reaches it. In production it is the
  alert of a platform.
- **The orders are prices, not distances from the entry.** If the next bar opens beyond
  one of them, after a weekend, the position is not opened: the
  scenario was discarded, or fulfilled, before entering. The automatic rules are
  not affected: their orders are measured from the entry.
- **In real trading that needs the program to wait for the first price** of the new bar,
  compare it with the two orders, and only then send the entry. If the entry were
  sent before, with the market closed, it would be executed first, since the two
  orders only exist once there is a position, and the one already passed would
  close it at once: a loss of the costs, some 2 points, and nothing more.
- **On the screen**: the image with the strip of percentages; above it the buttons and, in
  a row of their own, how the trade and the session are going (author, 2027-01-02).
  All in percentage, no dates and no prices. The message beside the buttons was
  removed, and in its place a bar tells the percentage advanced, from the bar where
  the session starts to the last of the training period (author, 2027-01-02).
- **The session** starts out, at a bar at random, and ends when the person wants. A
  position still open is valued at the last close, and marked as open. Then
  the trades are seen on the normal chart, with their dates.

The steps, each one seen by the author before the next (their order agreed on
2027-01-01: 3.1 to 3.5, then the agent, then 3.6):

| Step | What it builds | What the author sees |
|---|---|---|
| 3.1 | The commission and the values of the costs, in the table, in Java and in Python | The table with its values |
| 3.2 | The rules of the position in Java, for one position | The trades of the rules equal, one by one, to those of Python |
| 3.3 | Trading in the player | The author trades |
| 3.4 | The trades on the normal chart, with their list | Their trades, as required above |
| 3.5 | The report: the decisions changed, and the session beside the monkeys, to review | How good the session was |
| 3.6 | The training of people: exercises, the progress over the sessions | After the first agent, when it can be compared too |

**To take into account in the plan of 3.1 and 3.2**:

- **The startup creates tables but does not change them**, so the new column needs its own
  change of `TRADING_PARAMETERS`, which has one row.
- **With the new costs the results of step 1 change**, and its table was made again with a
  new run. The trades to compare are those of always long, always short and the
  crossing, some 1,230; the trades at random are not compared, since the random
  numbers of Java and Python are different.
- **The rules in two languages** is a decision of architecture:
  [ADR 0045](adr/0045-rules-of-a-position-in-java-and-python.md).

#### Steps 3.1 and 3.2 (built on 2027-01-01)

- **The commission**, in the definition of the table and in the simulator of Python. The table of the database changed on 2027-01-02.
- **The rules in Java**, the package `app.trx.trading.position`, without JavaFX:
  `TradeReplay` holds one position at most, takes a decision at the close of a bar
  (wait, open, close, move the orders) and replays the next one.
- **The same trades as Python**: 1,233 compared, those of always long, always short and the
  crossing in both periods, and none different. The test that compared them went away
  with the simple rules on 2027-01-02; the cases written by hand stay in both.
- **The orders moved and those placed at a price** are checked with cases written by hand,
  as Python does not have them until step 6.
- **A detail of the entry at prices**: it is not opened either if the costs take the price
  filled up to the stop profit or beyond it, since it could only lose.

#### Step 3.3, trading on the images (built on 2027-01-02)

**First version**: the author left these four points to Claude, to discuss them once
tried:

1. **A view of its own**, Training > Trade on the images..., with the same image as the
   player. The player goes back, to a date and shows the time; who trades can do
   none of it.
2. **Accept plays the next bar.** A decision is prepared on the image, and Cancel undoes
   it. Accepted, the next bar arrives at once and the view stays paused to see
   what happened. There is no third state, accepted and still waiting.
3. **Only the training period**, the first 70 % of the bars, with the start at random and
   2,500 bars ahead at least. The validation is kept to compare with the agent,
   and the last 15 % stays closed.
4. **Every session is saved** in a folder of `runs/trading`, like the runs of Python, with
   its trades and its decisions, written after each one.

**How to use it**: in TRX, Training > Trade on the images..., with a series whose
instrument has its costs in `TRADING_PARAMETERS`. Every button has its key:

| Key | What it does |
|---|---|
| Space | Plays and pauses |
| Right arrow | One bar forward |
| B, S | Prepares a long or a short, with its orders at 2 and 4 units |
| C | Prepares to close the position |
| Enter, Esc | Accepts or cancels what is prepared |

An order is moved by dragging its line, before the entry or during the position, when
it pauses by itself. Each line tells the result of the trade if it is executed, after
costs and without the nights to come.

**What was built**:

- **The sheets of the position** in the images (section 5): the entry with its circle, the
  stop loss and the stop profit. The methods of `ImageObject` receive the position,
  null when out, as the training will give it. The scale widens to hold them.
- **The lines that are dragged** are scene nodes over the image, in muted colors, only for
  the person. The scale does not change during a drag, and is fitted when it ends.
- **How it is going** (`PracticeBar`, asked by the author on 2027-01-02), the second row of
  the toolbar: the trade open, with its result after costs and how far the price is
  from each stop; the trades ended, those won and their result added up; and the
  total of both. The distance is what the price has to move from the last close, so
  it is not the number on the line of the order, the result of the trade if it is
  executed. It follows the orders while they are dragged.
- **How far an order goes**: a point from the last close at least, and the stop loss of a
  position never away from the price. To go farther than the image shows, it is
  released at the edge, the image is fitted, and it is dragged again.
- **The session, without JavaFX** (`PracticeSession`): the replay of 3.2, the decisions and
  the totals. Its files (`PracticeFiles`), in a folder named like
  `2027-01-02-103000-person-TD-EURUSD-H01`: `settings.json`, `decisions.json` and
  `trades-training-person.json`.
- **Left out**: the chart (3.4), the decisions changed (3.5), the suggestion of the
  averages, the call at a level.

#### The monkey trader (agreed and built on 2027-01-02)

A trader without any judgement, asked by the author, to see what luck and the costs
give by themselves. What it does (agreed):

- **The entry**: at the first close it tosses a coin, long or short, and enters at the
  next open.
- **The orders**: at 2 and 4 units by default, changeable when it starts and the same for
  the whole session, with the unit of the moment, as those suggested to a person. They
  do not move.
- **The exit**: only by one of the two orders.
- **The wait**: a number of bars at random, from none to those of the trade that ended by
  a factor, all equally likely, so on average half the factor by what the trade lasted.
  The factor is chosen at the start, from 0, never to wait, to 10, and 2 is proposed: on
  average, as long as the trade. Then it tosses the coin again.
- **The period**: the whole training period from the first bar with an image.
- **The costs and the files**: those of a person, the files under the name `monkey`.

If the next bar opens beyond one of the orders there is no entry, and it tosses again at
the next close.

**How to use it**: in TRX, Training > Monkey trader..., the series, the averages and the bars
back, the two distances, the longest wait and the seed, a number proposed at random that
repeats the same monkey when written again with the same values.
Space plays and pauses, the right arrow plays one bar, and "Run to the end" plays all
the bars left at once. When a trade ends it goes on.

**Checked** on EURUSD H01 with 300 monkeys, seeds 0 to 299, 2 and 4 units, a wait of up
to twice the trade:

| | With costs | Without costs |
|---|---|---|
| Trades of each | 97 | 97 |
| Trades won | 31.5 % | 31.5 % |
| Result, average | -24 % | -10 % |
| Result, 9 of 10 between | -65 % and +17 % | -52 % and +31 % |
| Monkeys that won | 56 of 300 | 107 of 300 |

A third of the trades won is what a walk at random gives with these distances. All of
them trade on the same prices, so they are far from 300 independent cases, and the
-10 % without costs may be only that. Nothing in TRX shows this table: running many
monkeys at once is a second step, if the author wants it.

### The strategies and their sessions (agreed on 2027-01-02, not built)

The person and the monkey are the first two strategies, and the agent will be the next.
The author expects to develop and investigate others, perhaps with defined rules, like
the crossing of averages. All of them have parameters, with default values or set for the
execution, and each one is supported by a program, that may change even after it is
considered finished.

**The strategies are programs** (agreed):

- **The code owns the definition.** Each program gives its identifier, its version, a title, a
  detailed description, and its parameters with their labels, descriptions, types and
  accepted values.
- **There is no table of strategies** (the author's question, after a first design with one).
  It would hold the same information in two places, and a row without its program
  cannot be executed. What it gave, to understand an old session whose program has
  changed or gone, is given by the session itself. If notes or states of a strategy are
  wanted later, the table can be added then.
- **All the programs are under one package**, and the strategy to execute is chosen from the
  list of programs.
- **The versions are decided by us**, the author and Claude, and not by rules. TRX checks
  nothing about them. So two sessions of the same version may come from different code,
  and the moment they started is the only clue.
- **Shared functionality goes wherever it avoids repeating it**, a parent class or a separate
  piece. A version may extend the one before.

**The tables**, in `TRX_DAT`, to be defined in `CatalogProviderTRX` (agreed):

`TRADING_SESSIONS`, one row for each session executed, with `SESSION_ID` as its key:

| Column | Content |
|---|---|
| `SESSION_ID` | Generated, in order of time, like the `LOG_ID` of `LOGS` |
| `STRATEGY_ID`, `STRATEGY_VERSION`, `STRATEGY_TITLE` | What was executed; the identifier a short code, like `PERSON`, `MONKEY` or `AGENT`, and the version an integer |
| `USER_ID`, `START_TIME` | Who and when |
| `SERVER_ID`, `INSTRUMENT_ID`, `TIME_FRAME_ID` | The series |
| `PERIOD` | Training, validation or test |
| `FROM_TIME`, `TO_TIME`, `ENDED` | The bars played, and whether the session reached its end |
| `PARAMETERS` | JSON: the name, label and value of every parameter, those left by default too |
| `COSTS` | JSON: the costs applied, with the size of a point |

`TRADING_TRADES`, one row for each trade, with the session and the number of the trade as its
key:

| Column | Content |
|---|---|
| `SESSION_ID`, `TRADE_NUMBER` | The session, and the number of the trade in it |
| `SIDE` | Long or short |
| `ENTRY_TIME`, `ENTRY_PRICE`, `STOP_LOSS`, `STOP_PROFIT` | The entry, with its two orders as they were then |
| `EXIT_TIME`, `EXIT_PRICE`, `EXIT_REASON`, `BARS` | The exit, and the bars the trade lasted |
| `SPREAD`, `SLIPPAGE`, `SWAP`, `COMMISSION` | The costs paid, in points |
| `RESULT_POINTS`, `RESULT_PERCENT` | The result |
| `DETAILS` | JSON: the changes of the two orders and, later, why the strategy entered |

- **The series, the dates and the costs are of the session**, not parameters of the strategy.
  The bars back and the averages are parameters, of the monkey too, because they decide
  its first bar.
- **All the values are kept, those by default too**, and the costs are copied from
  `TRADING_PARAMETERS`: a default or a cost changed later does not alter what an old
  session means.
- **JSON for what differs from a strategy to another**, in columns of type `OBJECT`. The query
  classes cannot filter by a value inside it, so TRX reads the sessions and filters
  them in Java, enough for some thousands.
- **The startup creates tables but does not change them**, so the columns have to be right
  before they are created.

**Proposed by Claude, without an answer yet**:

1. That TRX creates the two tables at its next start, which needs the permission of the
   author.
2. One option, Training > Strategies..., in place of the two of today, with one dialog for
   all: the strategy, its description, the series and its parameters. For it, `Column` would
   get a minimum and a maximum, which it does not have.
3. The sessions already made stay out of the tables, with their files where they are: they
   were trials, and the older ones lack some parameters.
4. A trade is written once, when it ends; one still open when the view is closed is written
   then, as open. An entry accepted and not filled is no longer kept.
5. The trades of the agent, which trains in Python, are imported by Java, only those of the
   runs worth keeping.
6. The chart of a session, at its end, opened with a button and not by itself.
7. The package `app.trx.trading.strategy`, and one class that lists the programs, as
   `TradingImages` lists the objects of the images.

**The order of step 3.4 (proposed)**: the tables and the strategies that save to them; the
trades drawn on the chart; the view with the chart and its list of trades; an option to
open any session saved. An ADR is written when it is built, and it will replace what
[ADR 0046](adr/0046-a-person-trades-on-the-images.md) says of the files.

### How a result is judged

- **Who it is compared with: open.** They were to be simple rules, always long, always
  short, entries at random and the crossing of the two averages, removed by the author
  on 2027-01-02. To be decided when the agent comes, perhaps with the sessions of a
  person. What does not change: without trading nothing is lost, so it has to win
  after costs.
- **Two trials before the real prices**: on prices at random, where it must find
  nothing, and on prices with a pattern planted, which it must find. If it fails
  them, the fault is in the method.
- **Five runs with different starts**, judged together, since one can be luck.
- **It passes if it wins after costs in the validation**, and still wins with the costs
  multiplied by 1.5; the rest, when it is decided who it is compared with. The numbers are fixed before the first
  run. The closed period is used once, at the end.

What to expect: nothing tried so far foresees the direction (section 7), so it
may well find nothing. The steps are ordered to know it as early as possible.

### Future enhancements: more prices to learn from (author, 2026-12-31)

The image is relative, with no prices and in units of the daily range, so it
means the same in any instrument. That opens two ways out of the 16 years.

**1. Training with several instruments.** The same agent goes over the history of
many. What to take care of (Claude):

- **How much it adds.** EURUSD has some 200 trades of average length one after
  another in its 16 years; twenty instruments would have some 4,000. But they do
  not all count: the pairs of the dollar move together, and so do the indices.
  It is better to mix kinds: currencies, indices, commodities, bonds.
- **The same dates for all.** The datasets are cut by shares of each series, so
  each has its validation in other years. Training on GBPUSD of 2022 and
  validating EURUSD in 2022 would show the agent the answers. A single calendar
  cut for all is needed.
- **The costs are not in the image**, and differ between instruments in daily
  ranges. Either they are similar, or the agent has to see them.
- **An instrument never used to train** says whether it learned something general.
- The files of the hourly bars of eight are already downloaded: EURUSD, EURJPY,
  GBPUSD, AUDUSD, USDCHF, DAX, NASDAQ100 and SP500.

**More quotes, intraday too** (author): many more series can be downloaded from
other sources. What it brings and what it asks for (Claude):

- **A shorter time frame has more trades in the same years**, if the orders shrink
  with it. For EURUSD, one after another, in the training period:

  | Time frame | Trades | Stop loss at 2 units | A cost of 2 points, against the stop loss |
  |---|---|---|---|
  | H01 | 210 | 140 points | 1.4 % |
  | M30 | 420 | 99 points | 2 % |
  | M05 | 2,500 | 40 points | 5 % |

  (Calculated for a random walk, with days of 70 points.)
- **The unit has to depend on the bars and not on the day (proposed)**: the average
  range of 24 bars, over the last 480. In H01 it is the daily range of 20 days,
  the one agreed; in M05 it is that of two hours. So the image and the orders
  mean the same in any time frame, and it can be done from the first version.
- **The costs weigh more**, so an agent that learns in M05 lives in a harder market.
- **It is not sure that they behave alike.** That a wave of M05 is like one of H01 is
  a supposition: the measure is whether the agent does better in the validation
  of H01 after learning with M05.
- **A first test needs no download**: there are files of M05 and M30 of EURUSD,
  EURJPY, DAX, NASDAQ100 and SP500.
- **Each source, a server of its own**, as the tables of quotes already have it, and
  checked before use: the time zone, the gaps, whether the prices are bid or
  mid, and what its terms of use allow.

**The files of VisualChart** (`E:\TRX_TEST\VCHART`, looked at on 2026-12-31). They
are the cash indices, only in the hours of their market:

| File | From | To | Bars | Bars a day |
|---|---|---|---|---|
| DAX 5 minutes | 2000-05-15 | 2026-06-09 | 720,618 | 102 to 106, 136 until 2003 |
| DAX 60 minutes | 2000-05-15 | 2026-06-09 | 61,848 | 9, 12 until 2003 |
| SP500 60 minutes | 1983-02-01 | 2023-04-06 | 81,349 | 7 of the session |
| NASDAQ100 60 minutes | 1997-01-02 | 2023-04-05 | 45,160 | 7, the last one of half an hour |

- **Good quality**: in order, nothing repeated, no days missing but holidays, one
  bar in 720,618 with a high below its open. The biggest jumps are of days known
  for them (1987, 2001, 2008, 2016, 2020, 2025).
- **They agree with Dukascopy** in the common years: the closes differ typically by
  0.01 %.
- **The time is that of Spain, at the end of the bar**; ours is UTC, at its start.
- **The volume is always zero.**
- **To clean in the SP500**: after the close it has one or two bars that repeat
  the price (23:00 and 23:59).
- **NASDAQ100 lacks the movement of the last half hour until the end of 2008**: its
  bar does not exist until the middle of 2000, and from then on most of them
  hold a single price, that of the close.
- **The open of the SP500 is not real**: the index opens almost at the close of the
  day before (0.05 % typically, against 0.25 % in the DAX and 0.32 % in the
  NASDAQ100), because its stocks have not all traded yet. An entry at that open
  would be at a price nobody could get, and would win falsely.
- **There is a jump every night**, so the orders are executed at the open, beyond
  their price, more often than in EURUSD.
- They are indices, not something that is traded: the costs would be those of a
  CFD or a future.

**The DAX of Dukascopy, in H01** (looked at on 2027-01-01, after the author saw many
horizontal sections in the player). What was found (Claude):

- **They are not empty bars**: 244 of 70,115 have the high equal to the low, nearly all
  alone.
- **The price hardly moves at night**, from 1:00 to 7:00 in Germany, with its market
  closed: half the range of the bars of the day, as in EURUSD, but only a quarter
  in 2014.
- **Its hours changed**: some 21 bars a day in 2014, 14 in 2016 and 2017, without the
  night, and 19 since the middle of 2018. So 610 bars, and the 24 of the unit, do
  not hold the same time in all the years.
- **The grid of 1 % is too close for it**: the highest and lowest of a typical image are
  6 % away, against 3 % in EURUSD.
- **To decide before training with it**: all its hours, or only those of its market.

**2. A generator of quotes.** It defines waves at random, and over them, also at
random, the deviations of the price, to make as many series as wanted. What it
can and cannot give (Claude):

- **It cannot tell anything about the real market.** The agent learns the rules of
  the generator, the ones we put. If its waves are easier to follow than the real
  ones, the agent wins there and loses outside. A profit on generated prices
  proves nothing, and the validation and the final test are always on real ones.
- **It can teach the trade**: to see a wave, hold a position, put the orders, bear
  the costs, before going to the real prices, where history is scarce. Variety
  is what matters: waves of many lengths and strengths, and stretches without
  any, so it learns to stay out.
- **It can say how strong a wave has to be.** Lowering the strength of the waves
  until the agent stops winning after costs gives a limit, and then it is
  measured whether the real prices have waves as strong as that.
- **It has to look like the real ones**: calm and moved periods that last, sudden
  big moves, the rhythm of the hours, and highs and lows that agree with the
  closes. If not, the agent could learn the defects of the generator.
- **A variant**: to cut the real prices in pieces of days or weeks and join them
  in another order. It keeps their real look, and breaks what lasts longer
  than a piece.

**Order (proposed)**: the two trials of step 4 already need a simple generator, at
random and with a pattern planted, and it is written so that it can grow into
this one; then several instruments, which are real prices; then the training on
generated prices before the real ones. And the simulator takes the instrument
and its costs as parameters from step 1.

### The steps

1. **The simulator** of positions, orders and costs, and the record of the trades.
2. **The images**, drawn, and looked at in sequence with their player.
3. **A person trades** in the place of the agent, and sees their trades on the chart
   ("A person in the place of the agent"). The rules of the position are checked by
   eye before there is any network.
4. **The eye**, on the two trials and on the real prices.
5. **The agent with fixed orders.**
6. **The agent that chooses its orders.** To review: and that moves them, by the action
   rules of section 4.

The author accepted this scheme on 2026-12-31. Each step waits for the author to
see the result of the one before.

**Checked for step 1** (2026-12-31), over the 147,487 bars of EURUSD H01:

- **The prices of the dataset are bid**, all equal to those of the bid file, although
  its manifest says mid. The simulator makes no difference (section 4); the wrong
  line is removed from the generator, and stays in the datasets already made,
  which are never rewritten.
- **The real spread**, from the bid and ask files: a median of 1 point until 2010
  and 0.3 since 2013; 0.5 over the whole history, with a mean of 0.8. Since 2015,
  2.4 points in the bar of 16:00 of New York and 1.7 in that of 17:00, which are
  the ones around the end of the day.

### The costs of EURUSD (agreed on 2026-12-31)

A spread of 1 point, a slippage of 0.5 and a swap of 0.5 points a night on both
sides, estimates for the test server. They are kept as parameters of the server
and instrument, and changed when there is a production broker. A point is a pip
in forex and one unit of the price in the rest: 10 to the power of minus the
`PIP_DECIMALS` of the instrument, which is zero out of forex.

**From real brokers** (looked up on 2027-01-01, mostly in reviews, to be checked with the
broker chosen). Values agreed on 2027-01-01, used in the runs since then:

| Cost, in points | Published | Before | Agreed |
|---|---|---|---|
| Spread | Dukascopy some 0.4 on average, up to 1.2 in Asian hours; 0.5 is the median of our own history | 1 | 0.5 |
| Commission, each execution | Dukascopy 35 dollars a million, some 0.35; Interactive Brokers 0.2 basis points, some 0.23, with a minimum of 2 dollars an order | None | 0.35 |
| Slippage | Not published | 0.5 | 0.5 |
| Swap of a long | A charge from 0.55 to 1.06 a night | 0.5 | 0.5 |
| Swap of a short | A payment of up to 0.3 in most | 0.5 | 0.5 |

- **The spread and two commissions add up to 1.2**, near the 1 of now, which already had
  them in it.
- **The swap of today is not put over the whole history.** It comes from the interest rates of
  today, the dollar above the euro, and in other years it was the other way. With
  a charge for the long and none for the short, the agent would learn to prefer
  the short because of it. The same value for both does not lean to any side.

### Step 1, the simulator (built on 2026-12-31, its simple rules removed on 2027-01-02)

**The parameters**, in Java: a new table `TRADING_PARAMETERS` in `TRX_DAT`, defined in
`CatalogProviderTRX` and created when TRX starts, as any missing table. Key:
server and instrument. Columns: `SPREAD`, `SLIPPAGE`, `SWAP_LONG` and `SWAP_SHORT`, in points,
and `COMMISSION` since 2027-01-01. A table apart and not
columns of `INSTRUMENTS`, because the startup creates tables but does not change
the existing ones. With its first row, for EURUSD of the test server.

**The simulator**, in Python: a package `msfx.trading`, beside `averages`.

| File | What it holds |
|---|---|
| `costs.py` | `Costs`: the parameters and a multiplier, in prices |
| `position.py` | `Action`, `Reason`, and `Trade`, the record of a trade |
| `market.py` | `Market`: the bars, the unit of each one and the nights it passes |
| `simulator.py` | `Simulator`: the rules of section 4, for many episodes at once |

- **It does not know who decides**: it takes an action for each episode. Long and short
  are not classes: they are a sign, +1 and -1, in the same formulas.
- **Nothing launches it yet**: the training of the agent will, in step 5.
- **The swap**: one charge for each night passed at 17:00 of New York, those of the
  weekend together in the bar that crosses it. The total is that of the triple
  swap, without a day of the week as another parameter.
- **The tests**, with prices written by hand and results calculated by hand: each
  rule of section 4, the bars that open beyond an order, both orders in a bar,
  a weekend, and that the rewards of the bars add
  up to the result of the trade. And on prices at random, a hundred traders that enter
  at random have to win nothing without costs, and lose the costs with them.

**What was removed on 2027-01-02** (author: a consequence of an earlier approach): the
simple rules, always long, always short, entries at random and the crossing of the
averages; the option "Simulate trading rules..." with its dialog; the command
`simulate` of the launcher, its run, its report and the folders it left. They are in
the history of Git, up to the commit 839c370.

**What they taught, for EURUSD H01**, with the stop loss at 2 units and the stop profit at 4:

- **All of them lost**, near what they paid in costs, as a walk at random does.
- **Luck is large.** Of 100 traders at random, 9 of 10 ended the training period between
  -82 % and +38 %, and 29 won; in the validation, between -26 % and +16 %, and 34 won.
  So one good run of the agent, or a good session of a person, proves little.
- **The costs weigh**: a trade paid some 0.13 % of the price, and about nine tenths of it
  was the swap, since it lasted some 500 bars, a month. The swap is an estimate,
  so the row of the table matters more than the spread.

The numbers of the acceptance are fixed before step 5.

### Step 2, the images and their player (built on 2026-12-31)

**How to see it**: in TRX, Training > Player of images... It asks for the series, any
with quotes, the two averages, the bars back (610) and the interval of the grid (1 %). In the view: one bar back,
play or pause, one bar forward, the delay, a date to go to, a slider over all the
bars, and each sheet shown or hidden. Several players can be open, to compare.

- **All in Java**, without Python: the player reads the quotes of the database, like a
  chart, and draws each image when it is shown, at the size of its window in pixels
  of the screen, and again when the window changes. It shows what the agent will
  see, but not at the size of the training, which is not decided.
- **An object is a class** (`ImageObject`, in the package `app.trx.trading.image`, without
  JavaFX): it draws its own sheet, and says which prices the image has to hold. The
  averages are computed by the indicators of the chart. The list of the objects of
  the agent is in one place, `TradingImages`: adding one there shows it in the
  player and gives it to the training.
- **The five sheets of the market**: closes, high to low, the two averages, the slowest
  the last one, and grid. Those of the position come with the agent, which is the first to have
  one.
- **The time of the last bar is shown to the person**, and the agent does not see it.
- **The percentage of each line of the grid**, too, in a strip at the right of the image
  (2027-01-01): the change from the last close, like +2.00 %. It would give nothing
  away, as it holds no price, but a small network reads shapes and not digits.
- **All the bars of the series are shown** (author): it is only a tool to see beforehand
  what will be sent to the training. The closed period too, which stays closed for
  the simulation and the training.
- **Checked** with bars whose rows are known: every line in its row and one
  pixel wide at any width, the last close always in the same row, the same moves turned over giving the image turned over,
  an average beyond the prices not cut, the same image at another level of prices,
  and that what comes after a bar does not change its image. The first version in
  Java, with the scale and the strokes of that moment, was compared with 500
  images drawn in Python: 472 equal, and 51 pixels of 4.8 million different in the
  rest, by the rounding.
- **The unit is calculated in two places**: in Java for the margin of the
  images, and in Python for the orders of the simulator. The tests of both hold the
  same bars and the same numbers, so one can not change alone.

**Accepted by the author on 2026-12-31**: they like how the image looks. The 610 bars, the
two averages stay as the first version, and the grid was changed on 2027-01-01.
