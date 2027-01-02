# Architecture decision records

One file per decision: context, decision, alternatives considered,
consequences. New decisions get the next number; a replaced decision keeps
its file with the status "Superseded by NNNN".

| ADR | Decision | Date |
|---|---|---|
| [0001](0001-java-and-python-modules.md) | A Java module and a Python module, data flowing from Java to Python | 2026-12-06 |
| [0002](0002-application-package-and-library-boundary.md) | The application in `msfx.app.trx`; the library never imports it | 2026-12-06 |
| [0003](0003-desktop-layout.md) | Desktop layout: a tree menu and views, no menu bar or toolbar | 2026-12-06 |
| [0004](0004-connection-file-in-class-path.md) | Connection file in JSON, files found in the class path | 2026-12-06 |
| [0005](0005-catalog-providers-and-system-tables.md) | Catalog providers per engine, and a library provider of system tables | 2026-12-06 |
| [0006](0006-docking.md) | Docking: views in docks of one frame, detached views as free windows | 2026-12-09 |
| [0007](0007-lazy-map.md) | LazyMap: a lazy cache with a lock per key | 2026-12-09 |
| [0008](0008-key-values-as-given.md) | `md.Key` keeps its values as given, without defensive copies | 2026-12-09 |
| [0009](0009-database-metadata-as-records.md) | Database metadata read as records with the standard JDBC columns | 2026-12-11 |
| [0010](0010-missing-tables-created-at-startup.md) | Missing tables created at startup, only on owned databases | 2026-12-11 |
| [0011](0011-localized-strings.md) | Localized strings in a system table, created from the code | 2026-12-11 |
| [0012](0012-sessions-self-contained.md) | Self-contained sessions, nothing shared, and a registry by identifier | 2026-12-12 |
| [0013](0013-reaching-the-session.md) | Reaching the session: current on the desktop, passed in when shared | 2026-12-12 |
| [0014](0014-users-identification-first.md) | Users: identification first, access control later | 2026-12-12 |
| [0015](0015-logging-to-a-system-table.md) | Logging to a system table, written in the background | 2026-12-12 |
| [0016](0016-localized-texts-as-large-strings.md) | Localized texts as large strings in every engine | 2026-12-12 |
| [0017](0017-keys-of-metadata-texts.md) | Keys of the metadata texts in STRINGS | 2026-12-12 |
| [0018](0018-catalog-resolves-metadata-texts.md) | The catalog resolves the metadata texts lazily, one table per read | 2026-12-12 |
| [0019](0019-desktop-actions-and-exception-reporting.md) | Desktop actions: an abstract `Action` that reports exceptions in one place | 2026-12-12 |
| [0020](0020-charting-data-tables.md) | Charting data tables: servers, instruments, time frames and quotes | 2026-12-12 |
| [0021](0021-chart-view-canvas-layers.md) | Chart view: canvas layers over a slot axis, bars read per redraw | 2026-12-12 |
| [0022](0022-icons-drawn-in-code.md) | Icons drawn in code with JavaFX shapes, as factories | 2026-12-13 |
| [0023](0023-chart-indicators.md) | Chart indicators: computation and layer, bars back in growing windows | 2026-12-13 |
| [0024](0024-trend-spine.md) | Trend spine: a centered Gaussian fit, provisional at the end | 2026-12-13 |
| [0025](0025-swing-spine.md) | Swing spine: a bilateral filter that keeps the swings (rejected) | 2026-12-13 |
| [0026](0026-texts-owned-by-the-code.md) | Texts as constants, English owned by the code, keys owner first | 2026-12-13 |
| [0027](0027-time-axis-without-empty-slots.md) | Time axis with or without the empty slots, chosen at opening | 2026-12-13 |
| [0028](0028-band-of-the-averages.md) | A band of deviations against the curve for every average | 2026-12-13 |
| [0029](0029-cache-of-bars-by-blocks.md) | A cache of the bars of a chart, by blocks read when needed | 2026-12-18 |
| [0030](0030-python-environment.md) | The Python module: uv, PyTorch for CUDA 13.2, its conventions | 2026-12-18 |
| [0031](0031-training-datasets.md) | Training datasets: whole series in NumPy files, cut by Python | 2026-12-20 |
| [0032](0032-forecast-of-a-curve-from-its-points.md) | The forecast of a curve from its own points (replaced by 0041) | 2026-12-20 |
| [0033](0033-organization-of-the-training-code.md) | Organization of the training code: schemes, runs, experiments | 2026-12-20 |
| [0034](0034-user-interface-packages-by-component.md) | User interface packages by component | 2026-12-22 |
| [0035](0035-execution-view-and-console.md) | A view per execution, with its console | 2026-12-22 |
| [0036](0036-training-launched-from-trx.md) | Training launched from TRX, Python as the engine | 2026-12-22 |
| [0037](0037-forecast-on-the-chart.md) | The forecast on the chart, models back from Python as ONNX | 2026-12-22 |
| [0038](0038-drawings-on-the-chart.md) | Drawings on the chart | 2026-12-23 |
| [0039](0039-forecast-of-an-average-from-the-closes.md) | The forecast of an average from the closes, a line and a range | 2026-12-24 |
| [0040](0040-one-dataset-of-prices.md) | One dataset of prices per series, the average given with the training | 2026-12-24 |
| [0041](0041-no-training-of-the-trend-spine.md) | The trend spine is not trained: one scheme, the averages | 2026-12-24 |
| [0042](0042-experiments-apart-from-the-schemes.md) | Experiments apart from the schemes, their rules fixed beforehand | 2026-12-24 |
| [0043](0043-models-on-any-series.md) | A model forecasts on the chart of any series, no shaded periods | 2026-12-24 |
| [0044](0044-trading-agent-and-its-simulator.md) | The trading agent on an image of the chart, and its simulator | 2026-12-31 |
| [0045](0045-rules-of-a-position-in-java-and-python.md) | The rules of a position, in Java and in Python, and the commission | 2027-01-01 |
| [0046](0046-a-person-trades-on-the-images.md) | A person trades on the images, in a view of its own | 2027-01-02 |
| [0047](0047-the-monkey-trader.md) | The monkey trader, in a view that shares its parent with that of a person | 2027-01-02 |
| [0048](0048-trading-in-the-library.md) | The trading functionality in the library, `lib.trade`; the applications only orchestrate it | 2027-01-02 |
