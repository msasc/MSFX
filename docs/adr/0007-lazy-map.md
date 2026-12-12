# 0007. LazyMap: a lazy cache with a lock per key

- Date: 2026-12-09 (agreed), 2026-12-11 (implemented)
- Status: Accepted

## Context

The localized strings, and later other information, must be cached as the
development grows. The author preferred a lazy cache, loading on demand,
over loading everything at startup, and pointed to an earlier `MapLazy` as a
reference.

## Decision

`msfx.lib.util.LazyMap<K, V, E extends Exception>`:

- The loader is fixed in the constructor, as a `Function.P1<K, V, E>` of
  `util.function`, so its checked exception (like `SQLException`) reaches the
  caller as is.
- `get(key)`: the value from the map, or loaded and kept; a null result is
  not kept, so the next lookup tries again.
- `update(key, function)`: atomic per key, to replace a value already kept.
- `remove(key)` and `clear()`.
- One small entry with its own lock per key: callers of one key wait for a
  single load, other keys go on, and a value already kept is read without
  locking.
- No size limit or eviction for now.

## Alternatives considered

- **Loading at startup**: rejected by the author in favour of lazy loading.
- **One lock for the whole map** (as in the reference): a slow load would
  block every lookup.
- **The loader inside `ConcurrentHashMap.computeIfAbsent`**: it can't throw
  checked exceptions, blocks keys that share a bucket, and fails if the
  loader touches the same map.

## Consequences

- Values should be immutable, since they are returned as kept.
- Eviction (least recently used, with `LinkedHashMap` in access order) will
  be added when the first large cache of records needs it.
