# Copyright (c) 2026 Miquel Sas
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
"""The first training scenario, fixed in constants (plan 4.4).

The only place to change it on the Python side, as the constants of the
export task are on the Java side (``TaskExportTrainingData``): EURUSD H01
of the test server, a trend spine of 377 bars, a context of twice the width
and a horizon of a quarter of it. The rules to vary the scenario come once
the whole chain works.

Author: Miquel Sas
"""

from pathlib import Path

DATA_ROOT = Path("F:/TRX_TRAIN")
"""The root of the training data, outside the repository."""
DATASETS = DATA_ROOT / "datasets"
"""The folder of the datasets exported by Java (ADR 0031)."""
RUNS = DATA_ROOT / "runs"
"""The folder of the training runs, one folder each."""
DATASET = "EURUSD-H01-W377"
"""The dataset of the scenario."""
CONTEXT = 754
"""The bars the model sees, up to the bar t included: twice the width."""
HORIZON = 94
"""The bars after t that the model forecasts: a quarter of the width."""
