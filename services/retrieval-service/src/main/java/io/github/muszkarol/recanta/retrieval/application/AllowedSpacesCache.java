package io.github.muszkarol.recanta.retrieval.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Short-lived cache of OpenFGA results; every pod clears it when a grant changes. */
public class AllowedSpacesCache {

    private record Entry(Set<String> spaces, Instant expiresAt) {}

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final Duration ttl;
    private final Clock clock;

    public AllowedSpacesCache(Duration ttl, Clock clock) {
        this.ttl = ttl;
        this.clock = clock;
    }

    public Set<String> get(String key, Supplier<Set<String>> loader) {
        Instant now = clock.instant();
        Entry entry = entries.get(key);
        if (entry == null || !now.isBefore(entry.expiresAt())) {
            entry = new Entry(Set.copyOf(loader.get()), now.plus(ttl));
            entries.put(key, entry);
        }
        return entry.spaces();
    }

    public void invalidateAll() {
        entries.clear();
    }
}
