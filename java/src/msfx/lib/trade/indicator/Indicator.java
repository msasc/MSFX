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
package msfx.lib.trade.indicator;

import msfx.lib.app.Text;
import msfx.lib.trade.market.BarSequence;

/**
 * The root of the indicators on the series of bars: the computation, without
 * JavaFX, of one or more lines from a sequence of bars, drawn by a layer of the
 * chart.
 * <p>
 * An indicator works on bars, not on slots: an average of 30 bars averages the
 * last 30 bars, however many empty slots lie between them. To give a value at
 * the first visible bar it needs some bars before it, its bars back; the layer
 * reads them before the visible part, and the bars without enough history get
 * no value, or a value with the bars there are. A centered indicator also needs
 * bars after a bar, its bars ahead, read after the visible part; at the end of
 * the series the values of its last bars ahead are provisional, they change as
 * new bars come.
 *
 * @author Miquel Sas
 */
public abstract class Indicator {

	/**
	 * Creates the indicator.
	 */
	protected Indicator() {
	}

	/**
	 * @return The number of bars before a bar that its value needs.
	 */
	public abstract int getBarsBack();

	/**
	 * @return The number of bars after a bar that its value needs, zero if the
	 *         indicator looks only back.
	 */
	public abstract int getBarsAhead();

	/**
	 * @return The number of lines of the indicator.
	 */
	public abstract int getLineCount();

	/**
	 * @param line The line.
	 * @return The name of the line, short, shown with its values by the ruler.
	 */
	public abstract Text getLineName(int line);

	/**
	 * @param line The line.
	 * @return Whether the line is a band around the main line, drawn fainter.
	 */
	public abstract boolean isBand(int line);

	/**
	 * @param line The line.
	 * @return The number of last bars of the series whose values of the line are
	 *         provisional, they change as new bars come; zero if the line looks
	 *         only back.
	 */
	public abstract int getProvisionalBars(int line);

	/**
	 * Computes the values of the lines over a sequence of bars, leaving NaN the
	 * bars without enough history, or computing them with the bars there are.
	 *
	 * @param bars The sequence of bars.
	 * @param data The data to fill, all NaN, with the lines of the indicator and
	 *             one value per bar.
	 */
	public abstract void compute(BarSequence bars, IndicatorData data);
}
