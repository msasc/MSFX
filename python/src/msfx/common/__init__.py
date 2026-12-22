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
"""What every training scheme uses, nothing specific to one (ADR 0033).

The folders of the training data under the root given, the folder of a run
and its report, the export of a model to ONNX with its check against ONNX
Runtime, the progress of a run told to TRX and its stop, and what a scheme
gives to be launched from TRX.

Author: Miquel Sas
"""
