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
package msfx.lib.ui.chart.indicators;

import java.util.Arrays;

/**
 * The values of an indicator over a sequence of bars: one array per line of the
 * indicator (one for an average, three for a channel), one value per bar of
 * the sequence, NaN where the indicator has no value, as at the first bars
 * without enough history. Created empty, all NaN, and filled by the
 * indicator.
 *
 * @author Miquel Sas
 */
public class IndicatorData {

	/**
	 * The values, by line and by bar.
	 */
	private final double[][] values;

	/**
	 * Creates the data, all NaN.
	 *
	 * @param lines The number of lines.
	 * @param size  The number of bars of the sequence.
	 */
	public IndicatorData(int lines, int size) {
		values = new double[lines][size];
		for (double[] line : values) {
			Arrays.fill(line, Double.NaN);
		}
	}

	/**
	 * @return The number of lines.
	 */
	public int getLineCount() {
		return values.length;
	}

	/**
	 * @return The number of bars.
	 */
	public int size() {
		int size = values.length == 0 ? 0 : values[0].length;
		return size;
	}

	/**
	 * @param line  The line.
	 * @param index The index of the bar.
	 * @return The value, NaN if there is none.
	 */
	public double get(int line, int index) {
		return values[line][index];
	}

	/**
	 * @param line  The line.
	 * @param index The index of the bar.
	 * @param value The value.
	 */
	public void set(int line, int index, double value) {
		values[line][index] = value;
	}
}
