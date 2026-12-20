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
"""The folders of the training data, outside the repository.

The datasets exported by Java are kept by kind, and the runs by training
scheme (ADR 0033).

Author: Miquel Sas
"""

from pathlib import Path

DATA_ROOT = Path("F:/TRX_TRAIN")
"""The root of the training data."""
DATASETS = DATA_ROOT / "datasets"
"""The folder of the datasets exported by Java, one folder per kind."""
CURVES = DATASETS / "curves"
"""The datasets of a curve, final and as known at each bar (ADR 0031)."""
RUNS = DATA_ROOT / "runs"
"""The folder of the training runs, one folder per scheme."""
