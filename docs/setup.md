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

The data of the training (datasets, runs, models) lives outside the
repository, in `F:\TRX_TRAIN`.
