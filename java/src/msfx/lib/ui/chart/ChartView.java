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
package msfx.lib.ui.chart;

import msfx.lib.ui.Desktop;
import msfx.lib.ui.View;

/**
 * The view of a chart, placed in the docks. First stage, a skeleton: a single
 * pane with the bars of one series.
 *
 * @author Miquel Sas
 */
public class ChartView extends View {

	/**
	 * Creates the view of the bars of a series.
	 *
	 * @param desktop The desktop, to report the exceptions of the chart.
	 * @param title   The title.
	 * @param source  The source of the bars.
	 */
	public ChartView(Desktop desktop, String title, BarSource source) {
		super(title, new ChartPane(desktop, source));
	}
}
