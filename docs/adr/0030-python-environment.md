# 0030. The Python module: uv, PyTorch for CUDA 13.2, its conventions

- Date: 2026-12-18
- Status: Accepted

## Context

The first step toward training a forecast on the trend spine is the Python
module of [0001](0001-java-and-python-modules.md), which was not set up:
there was no Python on the machine. The GPU is an NVIDIA RTX PRO 5000
Blackwell (24 GB, compute capability 12.0), which needs a PyTorch built for
CUDA 12.8 or later; its driver (596.98) supports CUDA 13.2. The current
PyTorch is 2.16, with CUDA 13.2 as its default build. The environment must be
rebuilt the same on another machine, and the code conventions of the project
were written for Java.

## Decision

- **uv** manages the module: it installs Python, builds the environment in
  `python/.venv` (not in Git) and keeps the exact versions of every package
  in `python/uv.lock`, in Git. `uv sync` rebuilds the environment on any
  machine; uv itself is installed with `winget install astral-sh.uv`.
- **Python 3.13**, pinned in `python/.python-version` and `requires-python`.
- **PyTorch built for CUDA 13.2** (`cu132`), taken from the PyTorch index,
  declared explicit in `pyproject.toml` so only `torch` comes from it; the
  CUDA runtime comes with the wheels, no CUDA toolkit is installed. Native
  Windows, not WSL2: the models are small and the data fits in memory, so the
  limits of Windows (`torch.compile`, worker processes) don't matter.
- **The project** in `python/`: `pyproject.toml` (NumPy and PyTorch; pytest
  and ruff to develop), the package `msfx` in `src/msfx`, the tests in
  `tests`. It holds only what is built; the first module is `msfx.check`,
  which prints the versions and the GPU and times training steps of a small
  model on the GPU and on the CPU.
- **Conventions**, those of the project where they fit Python:
  - four spaces, the standard of the language (the author prefers tabs, and
    keeps them in Java): the code of the documentation and of the libraries
    can be pasted as it is, and Python refuses blocks mixing tabs and spaces;
  - f-strings to compose text, the idiom of the language, instead of the
    `StringBuilder` rule;
  - Google-style docstrings (`Args:`, `Returns:`) on every module, class and
    function, type hints on every signature, the Apache header and
    `Author: Miquel Sas` in the docstring of the module;
  - ruff lints and formats, code up to 120 columns; locals before use, for
    step-by-step debugging, as in Java.
- **VS Code**: the Python, Pylance, debugger and ruff extensions recommended
  by the workspace; four spaces for Python, tabs for Java; the interpreter of
  `python/.venv`, pytest on `python/tests`, and a launch configuration of
  `msfx.check`.
- **The data of the training** (datasets, runs, models) will live outside
  the repository, in `F:\TRX_TRAIN`, a disk nearly empty; the database stays
  on `E:`. Created when step 2 needs it.

## Alternatives considered

- **The python.org installer with pip and venv**: nothing pins the versions
  of the packages, and each machine is set up by hand.
- **Conda or Miniforge**: the usual way to get CUDA in the past, no longer
  needed since the PyTorch wheels carry the CUDA runtime; heavy.
- **WSL2**: the main platform of PyTorch, but another system to maintain and
  slow access to the Windows disks, for no gain at this size.
- **Tabs in Python**: one rule for the whole project, but against the code of
  the whole ecosystem.

## Consequences

- On the development machine the GPU trains the check model about 18 times
  faster than the CPU (0.32 s against 5.79 s for 200 steps).
- Updating a package is an edit of `pyproject.toml` and `uv lock`; the lock
  file goes to Git with it.
- The exchange of data with Java, the reading of datasets and the models come
  in the next steps, with their own decisions.
