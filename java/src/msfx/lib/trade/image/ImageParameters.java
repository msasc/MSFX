/*
 * Copyright (c) 2026 Miquel Sas
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package msfx.lib.trade.image;

import java.math.BigDecimal;

import msfx.lib.trade.indicator.IndicatorKind;
import msfx.lib.trade.indicator.averages.TrainingAverage;
import msfx.lib.util.json.JSONArray;
import msfx.lib.util.json.JSONObject;

/**
 * How the images of the trading agent are, chosen when the player or a session
 * starts: the bars back, the interval of the grid and the two averages, always
 * weighted. The averages can come in any order; the slowest, that of the greatest
 * period plus smoothing, is always the last one drawn.
 *
 * @param bars     The bars back of an image, the last one included.
 * @param interval The interval between the lines of the grid, in percentage.
 * @param average1 An average.
 * @param average2 The other average.
 *
 * @author Miquel Sas
 */
public record ImageParameters(int bars, BigDecimal interval, TrainingAverage average1, TrainingAverage average2) {

	/**
	 * The parameters proposed.
	 */
	public static final ImageParameters PROPOSED = new ImageParameters(610, BigDecimal.ONE, createAverage(89, 55),
			createAverage(377, 1));

	/**
	 * @param period    The period.
	 * @param smoothing The smoothing, one for none.
	 * @return The weighted average.
	 */
	public static TrainingAverage createAverage(int period, int smoothing) {
		TrainingAverage average = new TrainingAverage(IndicatorKind.WMA, period, smoothing);
		return average;
	}

	/**
	 * @return The interval between the lines of the grid, as a fraction of the last
	 *         close: 0.01 is 1 %.
	 */
	public double getIntervalFraction() {
		double fraction = interval.doubleValue() / 100;
		return fraction;
	}

	/**
	 * @return The greatest of the periods and the smoothings, the least bars back.
	 */
	public int getLongest() {
		int longest1 = Math.max(average1.period(), average1.smoothing());
		int longest2 = Math.max(average2.period(), average2.smoothing());
		int longest = Math.max(longest1, longest2);
		return longest;
	}

	/**
	 * @return Whether the first average is the slowest. With the same sum they keep
	 *         their order.
	 */
	public boolean isFirstSlowest() {
		int sum1 = average1.period() + average1.smoothing();
		int sum2 = average2.period() + average2.smoothing();
		return sum1 > sum2;
	}

	/**
	 * @return The parameters, for the files of a session.
	 */
	public JSONObject toJSON() {
		JSONArray averages = new JSONArray();
		averages.add(toJSON(average1));
		averages.add(toJSON(average2));
		JSONObject images = new JSONObject();
		images.put("bars", bars);
		images.put("gridPercent", interval);
		images.put("averages", averages);
		return images;
	}

	/**
	 * @param average An average.
	 * @return Its kind, its period and its smoothing.
	 */
	private static JSONObject toJSON(TrainingAverage average) {
		JSONObject described = new JSONObject();
		described.put("kind", average.kind().name());
		described.put("period", average.period());
		described.put("smoothing", average.smoothing());
		return described;
	}
}
