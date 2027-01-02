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
"""The costs of trading an instrument in a server, all of them estimates.

They come from the parameters of the server and instrument, in points, a point
being a pip in forex and one unit of the price in the rest. A multiplier
raises or lowers them together, to see how a rule or an agent stands it.

Author: Miquel Sas
"""

import math
from dataclasses import dataclass
from typing import Any

FIELDS = ("spread", "slippage", "swapLong", "swapShort", "commission")
"""The costs of a request, in points."""


@dataclass(frozen=True)
class Costs:
    """The costs of an instrument, as prices, already multiplied.

    Attributes:
        point: The price of a point.
        spread: Paid whole at the entry.
        slippage: Paid at the entry, at a close by whoever decides and at a stop
            loss, never at a stop profit.
        swap_long: Paid by a long for each night.
        swap_short: Paid by a short for each night.
        commission: Paid at every execution, the entry and any exit, apart from
            the price filled.
    """

    point: float
    spread: float
    slippage: float
    swap_long: float
    swap_short: float
    commission: float


def read(content: dict[str, Any], multiplier: float) -> Costs:
    """Reads the costs of a request.

    Args:
        content: The point, and the costs in points.
        multiplier: What the costs are multiplied by.

    Returns:
        The costs, as prices.

    Raises:
        ValueError: If the point is not positive, or a cost or the multiplier is
            negative: a swap is a charge or zero, never a payment.
    """
    point = float(content["point"])
    if not (point > 0 and math.isfinite(point)):
        raise ValueError(f"the point must be a positive price, not {point}")
    if not (multiplier >= 0 and math.isfinite(multiplier)):
        raise ValueError(f"the multiplier of the costs can not be {multiplier}")
    prices = []
    for field in FIELDS:
        points = float(content[field])
        if not (points >= 0 and math.isfinite(points)):
            raise ValueError(f"the cost {field} can not be {points}")
        price = points * point * multiplier
        prices.append(price)
    spread, slippage, swap_long, swap_short, commission = prices
    costs = Costs(point, spread, slippage, swap_long, swap_short, commission)
    return costs
