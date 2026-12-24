# 0033. Organization of the training code: schemes, runs, experiments

- Date: 2026-12-20
- Status: Accepted; moves the folders of ADR 0031 under their kind

## Context

The Python module began with one training, the forecast of a curve (ADR
0032), written as if it were the only one. The author expects several
training schemes: tests of the performance of a main scheme, and entirely
different ones, like reinforcement learning to trade an instrument from chart
images and curve forecasts, or a portfolio over subsystems trained per
instrument. How they will finally be is not known; the code must make room
for them without designing them ahead.

## Decision

- **The vocabulary.** A **scheme** is a family of trainings with its own
  purpose, data, models, training loop and evaluation (the word module is
  left to Python files). A **run** is one training of a scheme with one
  configuration, leaving a folder. An **experiment** is a set of runs of a
  scheme that vary something, compared on validation. A **dataset** is data
  exported by Java, of a kind. A **model** is what leaves Python: an ONNX file
  and its contract.
- **The packages of `msfx`:**
  - `common`: what every scheme uses, nothing specific to one: the folders of
    the training data (`paths`), the run folder, its settings and its report
    (`runs`), the export of a model to ONNX checked against ONNX Runtime
    (`onnx`).
  - `data`: one reader per kind of dataset, mapping and checking it, whatever
    the scheme that uses it: `curves` today, chart images later.
  - `forecast`: scheme 1, the forecast of a curve from its own points:
    `config` (the first scenario as defaults, the `Config` of a run), `sets`
    (positions and sets cut from a dataset of a curve), `baselines`, `model`,
    `train`.
  - `experiments`, `trading` and `portfolio` come with their work, not
    before: an experiment is a script that runs a scheme several times and
    writes a comparison; trading would train an agent on a replay of the
    history, its inputs including the forecast models of scheme 1;
    portfolio would combine the models of the other schemes per instrument.
- **A reader never depends on a scheme.** How a scheme cuts its sets is the
  scheme's own: the positions and sets of the forecast are in
  `forecast.sets`, not in `data.curves`.
- **The data on `F:\TRX_TRAIN`** is kept by kind and by scheme:
  `datasets\curves\…`, `runs\forecast\…`, and later `experiments\<scheme>\…`
  and a `models` folder of named pointers to runs, the models in use, which
  other schemes and Java ask for by name.
- **The model of one scheme can be the input of another**: it leaves its run
  as a self-contained ONNX file with its contract, the joint with Java too.

## Alternatives considered

- **One package per scheme with its own copy of the run, export and reading
  code**: each scheme would repeat it.
- **All the future packages created empty now**: design ahead; they would be
  guesses of what is not known yet.
- **The positions and the sets in the reader of the dataset**: the reader
  would depend on the forecast scheme, and another scheme would cut the same
  data differently.

## Consequences

- The commands are `python -m msfx.forecast.sets` (summary and checks of the
  dataset) and `python -m msfx.forecast.train`.
- The Java export writes to `datasets\curves`.
- A new scheme adds a package beside `forecast`, and a new kind of data a
  reader in `data`; a second scheme that needs the same thing as the first
  takes it into `common` when it comes.

## Note, 2026-12-24: a second scheme

`msfx.averages` is the second scheme
([0039](0039-forecast-of-an-average-from-the-closes.md)), with the reader
`msfx.data.prices` ([0040](0040-one-dataset-of-prices.md)). What both need went
to `common`: `schedule`, that was in `forecast`, and `factors`, the factors of
the width turned into bars.

Later the same day the first scheme, `forecast`, and its reader were removed
([0041](0041-no-training-of-the-trend-spine.md)): `averages` is the only one
for now, and the organization stays.
