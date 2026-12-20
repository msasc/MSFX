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

package test.claude.training;

import msfx.app.trx.md.CatalogProviderTRX;
import msfx.app.trx.training.TaskExportTrainingData;
import msfx.lib.db.DBEngine;
import msfx.lib.db.adapters.DBEngineSQLServer;

/**
 * Runs the export of the training data without the desktop, as the menu of
 * TRX does, on the local msfx database: the task started by hand, its steps
 * printed. Manual, it writes the dataset folder, which must not exist.
 *
 * @author Miquel Sas
 */
public class RunExportTrainingData {

	/**
	 * Entry point.
	 *
	 * @param args Not used.
	 */
	public static void main(String[] args) {
		DBEngine db = new DBEngineSQLServer();
		db.connectTo("localhost:1433;databaseName=msfx", "sa", "SqlPassword2026!");
		db.addSchema(CatalogProviderTRX.SCHEMA_DAT);
		db.getCatalog().addProvider(new CatalogProviderTRX());
		TaskExportTrainingData export = new TaskExportTrainingData(db);
		export.run();
		Exception failure = export.getException();
		if (failure != null) {
			failure.printStackTrace();
		}
		StringBuilder msg = new StringBuilder();
		msg.append("Export ");
		msg.append(failure == null ? "succeeded" : "failed");
		System.out.println(msg);
		db.close();
	}
}
