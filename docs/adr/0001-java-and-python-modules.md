# 0001. A Java module and a Python module, data flowing from Java to Python

- Date: 2026-12-06
- Status: Accepted (the Python module set up in
  [0030](0030-python-environment.md))

## Context

The project explores whether a trading system can be built only from the
price series of financial instruments. It needs data preparation, provider
connections (Interactive Brokers, Dukascopy), a desktop to analyze and show
results, chart rendering, and neural network training. `msfx.lib` already
exists in Java; the deep learning ecosystem lives in Python.

## Decision

Two modules:

- **Java** (`msfx.lib` and the applications on it): prepares the data,
  renders chart images, talks to the providers, analyzes and shows results.
- **Python with PyTorch**: trains the forecast models and the reinforcement
  learning agent.

Data flows from Java to Python. Preparing it is much more than reading a
database: besides the series, Java renders chart images for the training.

## Alternatives considered

- **Everything in Python**: would rewrite the existing library, the database
  layer and the desktop, and lose the Java charting planned for both the
  desktop and the training images.
- **Python reading the database directly**: the preparation (fragments,
  normalization, chart layers) would be duplicated or moved away from where
  the charts are drawn.

## Consequences

- The exchange format between the modules is still to choose.
- Deferred: how trained models come back (exported, for example to ONNX,
  and run in Java, or served by Python), and where training results are
  stored for Java to show. Live trading needs the models close to the
  orders, which weighs on that choice.
- The development machine is enough to start; a bigger one is possible if
  training shows the goal is within reach.
