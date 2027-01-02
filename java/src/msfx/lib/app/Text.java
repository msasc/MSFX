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
package msfx.lib.app;

import java.util.Objects;

/**
 * A localized text: its key in the system table of strings and its English
 * text, which the code owns. Texts are constants, one per key, in a class of
 * their owner: {@link LibTexts} for the library, one for each of its root
 * packages that has its own, like that of the trading, and one for each
 * application, so each English text is written once;
 * {@link Session#getString(Text)} returns it in the working language.
 * <p>
 * The key starts with its owner, lib for the library or the prefix of the
 * application, like trx, then the area and the name: lib.execution.start.
 *
 * @param key     The key.
 * @param english The English text.
 * @author Miquel Sas
 */
public record Text(String key, String english) {

	/**
	 * @param key     The key.
	 * @param english The English text.
	 * @throws NullPointerException If the key or the English text is null.
	 */
	public Text {
		Objects.requireNonNull(key, "Key can not be null");
		Objects.requireNonNull(english, "English text can not be null");
	}
}
