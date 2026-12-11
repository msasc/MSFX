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
package msfx.lib.util;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import msfx.lib.util.function.Function;

/**
 * A map whose values are loaded when first requested, and kept: a lookup
 * finds the value in the map or, if it is not there, the loader gives it and
 * it is kept. Nothing is loaded in advance.
 * <p>
 * It may be used concurrently. Each key has its own lock, held while its
 * value is loaded or updated, so the callers of a key wait for one load,
 * while the lookups of other keys go on; a value already kept is returned
 * without locking.
 * <p>
 * The loader may throw the checked exception of its context, like
 * SQLException when it reads a database, which the lookups throw as is. A
 * null loaded is not kept: the next lookup of the key loads again. The values
 * are returned as kept, so they should be immutable.
 *
 * @param <K> The type of the keys.
 * @param <V> The type of the values.
 * @param <E> The checked exception the loader and the updates may throw.
 * @author Miquel Sas
 */
public class LazyMap<K, V, E extends Exception> {

	/**
	 * The entry of a key: its lock and its value.
	 *
	 * @param <V> The type of the value.
	 */
	private static class Entry<V> {
		/**
		 * The lock held while the value is loaded or updated.
		 */
		private final ReentrantLock lock = new ReentrantLock();
		/**
		 * The value, or null while it is not loaded.
		 */
		private volatile V value;
	}

	/**
	 * The entries, by key.
	 */
	private final ConcurrentHashMap<K, Entry<V>> entries = new ConcurrentHashMap<>();
	/**
	 * The loader: gives the value of a key, or null if there is none for now.
	 */
	private final Function.P1<K, V, E> loader;

	/**
	 * @param loader The loader of the values: gives the value of a key, or null
	 *               if there is none for now.
	 * @throws NullPointerException If the loader is null.
	 */
	public LazyMap(Function.P1<K, V, E> loader) {
		this.loader = Objects.requireNonNull(loader, "Loader can not be null");
	}

	/**
	 * Returns the value of a key, loaded and kept if it was not.
	 *
	 * @param key The key.
	 * @return The value, or null if the loader gives none.
	 * @throws NullPointerException If the key is null.
	 * @throws E                    If the loader fails.
	 */
	public V get(K key) throws E {
		Entry<V> entry = getEntry(key);
		V value = entry.value;
		if (value != null) {
			return value;
		}
		entry.lock.lock();
		try {
			value = load(key, entry);
			return value;
		} finally {
			entry.lock.unlock();
		}
	}

	/**
	 * Updates the value of a key, under its lock: the updater receives the
	 * current value, loaded if it was not, and its result is kept.
	 *
	 * @param key     The key.
	 * @param updater The updater: gives the new value from the current one, or
	 *                null to keep the current one.
	 * @return The value kept, or null if there is none.
	 * @throws NullPointerException If the key or the updater is null.
	 * @throws E                    If the loader or the updater fails; the value
	 *                              is not changed.
	 */
	public V update(K key, Function.P1<V, V, E> updater) throws E {
		Objects.requireNonNull(updater, "Updater can not be null");
		Entry<V> entry = getEntry(key);
		entry.lock.lock();
		try {
			V current = load(key, entry);
			V updated = updater.call(current);
			if (updated != null) {
				entry.value = updated;
				return updated;
			}
			return current;
		} finally {
			entry.lock.unlock();
		}
	}

	/**
	 * Removes the value of a key, so the next lookup loads it again.
	 *
	 * @param key The key.
	 * @throws NullPointerException If the key is null.
	 */
	public void remove(K key) {
		Objects.requireNonNull(key, "Key can not be null");
		entries.remove(key);
	}

	/**
	 * Removes all the values, so the next lookups load them again.
	 */
	public void clear() {
		entries.clear();
	}

	/**
	 * @param key The key.
	 * @return The entry of the key, created if needed.
	 */
	private Entry<V> getEntry(K key) {
		Objects.requireNonNull(key, "Key can not be null");
		java.util.function.Function<K, Entry<V>> create = k -> new Entry<>();
		Entry<V> entry = entries.computeIfAbsent(key, create);
		return entry;
	}

	/**
	 * Loads the value of an entry if it is not loaded, under its lock.
	 *
	 * @param key   The key.
	 * @param entry The entry, locked.
	 * @return The value, or null if the loader gives none.
	 * @throws E If the loader fails.
	 */
	private V load(K key, Entry<V> entry) throws E {
		V value = entry.value;
		if (value == null) {
			value = loader.call(key);
			entry.value = value;
		}
		return value;
	}
}
