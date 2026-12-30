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
"""The search for the direction of the price (docs/direction-search.md).

Stage 1: whether the closes of the other currencies tell, better than chance,
where the price of a currency goes in the next 14 hourly bars.

- ``quotes``: the mid prices of the five currencies, from the files.
- ``samples``: what a model sees at a bar, what it forecasts, the periods.
- ``linear`` and ``network``: the two models.
- ``judge``: the gain of a forecast and the rules to accept a source.
- ``planted``: prices with nothing to find, or with a weak direction planted.
- ``stage``: a whole trial, both models with their controls.
- ``run``: the commands.

Author: Miquel Sas
"""
