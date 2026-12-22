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
"""Scheme 1: the forecast of a curve from its own points (ADR 0032, 0033).

A supervised training: the curve of a context as known at a bar t in, the
final curve of its provisional bars and of a horizon out. ``config`` holds
the settings, ``sets`` cuts the sets from a dataset of a curve,
``baselines`` forecasts without learning, ``model`` is the network,
``schedule`` counts the batches and the latest end of a training, ``train``
runs a training, and ``scheme`` gives the scheme to TRX: its settings
proposed, their validation and the run.

Author: Miquel Sas
"""
