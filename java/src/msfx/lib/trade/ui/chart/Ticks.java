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
package msfx.lib.trade.ui.chart;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * The values of the labels of an axis: round values, multiples of a step of 1,
 * 2, 2.5 or 5 times a power of ten, chosen so that the labels are about a
 * given distance apart, and written with the decimals the step needs.
 *
 * @author Miquel Sas
 */
public class Ticks {
	private Ticks() { }

	/**
	 * Returns the round step that divides a range in about a number of parts.
	 *
	 * @param range The range, positive.
	 * @param parts The number of parts wanted, at least one.
	 * @return The step: 1, 2, 2.5 or 5 times a power of ten.
	 */
	public static double step(double range, int parts) {
		double raw = range / parts;
		double exponent = Math.floor(Math.log10(raw));
		double magnitude = Math.pow(10, exponent);
		double normalized = raw / magnitude;
		double nice;
		if (normalized <= 1) {
			nice = 1;
		} else if (normalized <= 2) {
			nice = 2;
		} else if (normalized <= 2.5) {
			nice = 2.5;
		} else if (normalized <= 5) {
			nice = 5;
		} else {
			nice = 10;
		}
		double step = nice * magnitude;
		return step;
	}

	/**
	 * Returns the number of decimals that the multiples of a step need.
	 *
	 * @param step The step.
	 * @return The decimals, zero or more.
	 */
	public static int decimals(double step) {
		BigDecimal decimal = BigDecimal.valueOf(step);
		BigDecimal stripped = decimal.stripTrailingZeros();
		int scale = stripped.scale();
		int decimals = Math.max(scale, 0);
		return decimals;
	}

	/**
	 * Returns the multiples of a step within a range, both ends included.
	 *
	 * @param minimum The lowest value of the range.
	 * @param maximum The highest value of the range.
	 * @param step    The step.
	 * @return The values, from the lowest.
	 */
	public static List<Double> values(double minimum, double maximum, double step) {
		List<Double> values = new ArrayList<>();
		long first = (long) Math.ceil(minimum / step);
		long last = (long) Math.floor(maximum / step);
		for (long k = first; k <= last; k++) {
			double value = k * step;
			values.add(value);
		}
		return values;
	}

	/**
	 * Writes a value with a number of decimals, rounded half up.
	 *
	 * @param value    The value.
	 * @param decimals The decimals.
	 * @return The text.
	 */
	public static String format(double value, int decimals) {
		BigDecimal decimal = BigDecimal.valueOf(value);
		BigDecimal rounded = decimal.setScale(decimals, RoundingMode.HALF_UP);
		String text = rounded.toPlainString();
		return text;
	}
}
