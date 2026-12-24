# 0036. Training launched from TRX, Python as the engine

- Date: 2026-12-22
- Status: Accepted; the context and the horizon as factors of the width of
  the curve, see the note of 2026-12-23 at the end

## Context

The training ran by hand, `uv run python -m msfx.forecast.train`, with the
first scenario fixed in constants on both sides and the root of the data,
`F:\TRX_TRAIN`, written in the code of Java and Python. The author wants TRX
to be the only interface (no Python window), the runs followed in the
execution view (ADR 0035), and no absolute path in the code. Plan 4.4 agreed
the parts on 2026-12-20; the author settled the open points on 2026-12-22.

## Decision

**Python is the engine, through a launcher of commands.** TRX runs
`python -m msfx.launcher --root <root> <command>` with the Python of the
module's environment, from the module's folder:

- `datasets`: every dataset of every kind, with its description, the scheme
  that trains on it and the settings proposed, or why nothing can be trained
  on it (a kind no scheme trains on, or a manifest without its kind).
- `validate`: the problems of the settings in plain words, the valid
  positions of each period, and the total work of the run.
- `run`: the training, with its progress.

**A protocol of lines.** The answers and the progress are lines of the
standard output that start with `@msfx ` and a JSON object; every other line,
the report and the errors (merged), goes to the console. A request (kind,
dataset, settings) is the first line of the standard input. A run tells its
folder, its total, the batches done, a message, and its end, succeeded or
stopped.

**The stop through the standard input.** Stop writes a `stop` line; the end
of the input stops the run as well, so a run never outlives TRX unseen. The
run stops at its next batch and goes on as if the training had ended there:
the best version validated is measured and exported (before the first
validation, only the settings and the log remain), and the view shows
"Stopped". A failure is an exit code other than zero, the traceback in the
console.

**The total is the latest end, revised at each validation.** The work is
counted in training batches. A training stops when the validation has not
improved in `patience` validations, or at the most epochs: its total is the
batch of the validation where the patience would run out, exact at the stop
(`msfx.forecast.schedule`). The validation gives the first total; at each
validation the run sends the new one, and the task revises its total
(`Task.reviseTotalWork`, ADR 0035). An improvement pushes the end further, and
the bar goes back: the honest picture of how close the stop can be. The
measures and the export at the end are not counted.

**Schemes as a closed list.** `msfx.schemes` lists the schemes, each with the
kinds of datasets it trains on, its settings proposed from the manifest (the
forecast: context 2w, horizon w/4 for a curve of width w, the rest the
defaults; factors of the width since the note at the end), its validation
and its run. The manifest of a dataset tells its
`kind`, the name of its folder and its reader.

**No absolute path in the code.** Java finds two folders in its class path,
each by a file it holds, as every file the code reads (ADR 0004): the root of
the training data by `msfx-training.json`, the Python module by
`src/msfx/launcher.py`. Java passes the root to every command; the commands
run by hand take `--root` too, and pytest `--root=<root>` for the real
dataset.

**TRX.** Training > Train a model lists the datasets in the background, then
a dialog asks for the dataset and its settings, one field per setting with
its description as a tip; OK checks the types, then the launcher validates in
the background, the problems keeping the dialog open. A valid run opens its
execution view, ready to start. The pool has two places: two runs at a time
share the GPU, a third waits. The process task (`TaskTrainModel`), the
launcher, the dialog and the folders are in `app.trx.training`: this
training is particular to TRX, and common parts move to the library only when
several training scenarios show them.

## Alternatives considered

- **A stop file in the run folder** (the plan of 2026-12-20): it races with
  the creation of the folder, leaves a file behind, and a run would go on if
  TRX ended.
- **An indeterminate bar, or a fixed total of the most epochs**: the first
  says nothing of the end; the second crawls to a few percent and jumps to
  the end at the early stop, with an expected end far too late.
- **A separate Validate button**: OK validates, so a run is never opened with
  settings not validated.
- **Java reading the folders of the datasets**: Python knows which kinds have
  a scheme and what to propose.
- **A general process task in `lib.task`, a record dialog in `lib.ui.form`**:
  with a single user, kept in TRX until another one comes.
- **The settings as arguments of the command line**: the quoting of JSON on
  Windows is fragile; the first line of the input is not.
- **One run at a time**: simpler, but comparing settings, which needs several
  runs each (the variation between runs is large), takes twice as long.

## Consequences

- The datasets need their `kind`: those exported before are exported again
  (the folder removed by hand, as a dataset is never rewritten).
- The names of the runs end with the seed, `<moment>-<dataset>-s<seed>`, so
  two runs of a dataset started at the same second differ.
- The texts of the settings come from Python, in English, not localized.
- A run takes about 20 seconds on the GPU with the first scenario; two at a
  time took 21 seconds together in the first check. The gain of two at a time
  is to be measured on longer runs.
- The console shows the warnings PyTorch writes while exporting to ONNX.
- An execution waiting for a free place shows the state "Counting".

## Note, 2026-12-23: the context and the horizon as factors of the width

- **The settings are factors of the width of the curve**, the main
  parameter, the period of its indicator: Context factor and Horizon factor,
  numbers, proposed as those of the scenario, 4 and 1.5, for any dataset. The
  scheme turns them into bars with the width from the manifest, rounding half
  up: 1508 and 566 bars for a width of 377 (1.5 × 377 = 565.5 gives 566).
- **The validation checks the bars**: the context at least the provisional
  bars of the curve and the 11 bars B1 needs for its last slope, the horizon
  at least one bar.
- **The run keeps both**: `config.json` has the bars and the factors, and the
  contract of the model (format 3) adds the factors as information; the chart
  uses the bars.
- **The skill summary** reports the bars at a quarter, a half, three
  quarters and the whole of the horizon, and the bar t when the curve has
  provisional bars, instead of fixed distances.
- With a horizon of 1.5 widths the far bars of the forecast lie past
  everything known at t: their skill is expected near zero, and the skill per
  bar shows where it ends for each curve.

## Note, 2026-12-24: the average in the request

- The request of `validate` and `run` has a fourth entry, `average`: the
  average to train with its weights, computed by the library, or null for a
  scheme that needs none ([0040](0040-one-dataset-of-prices.md)). `datasets`
  tells for each dataset whether it needs one.
- `datasets` lists in the order of the schemes, the datasets that nothing
  trains on at the end.
- A setting can be proposed as a number of periods of the average (`periods`),
  so the dialog proposes it again when the average changes.

The context and horizon factors of the note of 2026-12-23 were settings of the
scheme `forecast`, removed the same day
([0041](0041-no-training-of-the-trend-spine.md)).
