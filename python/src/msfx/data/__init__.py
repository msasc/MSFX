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
"""The readers of the datasets exported by Java, one module per kind (ADR 0033).

A reader maps and checks a dataset, whatever the scheme that uses it: the
dataset of a curve (``curves``), later the chart images. The manifest of any
kind is read by ``manifests``, its ``kind`` naming the reader.

Author: Miquel Sas
"""
