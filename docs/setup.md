# Setting up the development machine

What a new machine needs to build and run MSFX, beyond cloning the
repository. Windows, with VS Code. The workspace recommends its extensions
(`.vscode/extensions.json`): install them when VS Code offers it.

## Java module

The JDK and JavaFX are large binaries, not in Git: download them and unpack
them into `java/lib`, with these folder names.

| What | Version | Folder |
|---|---|---|
| JDK (Oracle) | 25.0.5 | `java/lib/jdk` |
| JavaFX SDK | 26.0.1 | `java/lib/javafx` |
| ONNX Runtime, CPU (`com.microsoft.onnxruntime:onnxruntime` from Maven Central) | 1.32.0, the version of `onnxruntime` in `python/uv.lock` | `java/lib/onnxruntime` |

ONNX Runtime runs in TRX the models trained in Python. Its jar carries the
native libraries of every platform, 55 MB. Download it from
`https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime/1.32.0/`
and check its SHA-1 against the `.sha1` file there. When Python's
`onnxruntime` is upgraded, upgrade the jar to the same version.

The JDBC drivers are in Git, in `java/lib/drivers`: SQL Server
(`mssql-jdbc` 13.6.2) and Oracle (`ojdbc11` 23.26). The connections of TRX
are in `java/res/trx/cn/connections.json` (local databases only). Run
`TRXApp` from the launch configuration of the same name.

## Python module

The environment is built by uv from `python/uv.lock`, with the exact
versions, Python itself included ([ADR 0030](adr/0030-python-environment.md)).

1. Install uv: `winget install astral-sh.uv`, then open a new terminal so the
   path is updated.
2. In `python`, run `uv sync`. It installs Python 3.13 and builds
   `python/.venv` with PyTorch for CUDA 13.2 (a few GB to download). No CUDA
   toolkit is needed: the PyTorch packages carry the CUDA runtime. The
   NVIDIA driver must support CUDA 13.2 or later (`nvidia-smi` shows it).
3. Check it: `uv run python -m msfx.check` prints the versions and the GPU
   and times training steps on the GPU and the CPU; `uv run pytest` runs the
   tests.

If Windows opens the Microsoft Store when `python` is typed, that is the
alias of the Store, not an installed Python: use `uv run python`, or turn
the alias off in Settings, Apps, Advanced app settings, App execution
aliases.

## The training data

The data of the training (datasets, runs, models) lives outside the
repository, in `F:\TRX_TRAIN` on this machine. No code names it
([ADR 0036](adr/0036-training-launched-from-trx.md)):

- The root holds the file `msfx-training.json`, which marks it; create it in
  a new root, with any content (a description of the folder).
- The launch configuration of `TRXApp` adds the root and the folder `python`
  to its class path, beside `java/res`. On another machine, change the root
  there. TRX runs the Python of `python/.venv`, so `uv sync` must have built
  it.
- The commands run by hand take the root: `uv run python -m
  msfx.forecast.train --root F:\TRX_TRAIN`. The tests of the real dataset
  need it too, with the equals sign, so that pytest does not take it as a
  folder of tests: `uv run pytest --root=F:\TRX_TRAIN`.
