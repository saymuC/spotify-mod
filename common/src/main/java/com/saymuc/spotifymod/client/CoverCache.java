package com.saymuc.spotifymod.client;

import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Render-thread-owned, bounded LRU with a separate retryable negative cache. */
final class CoverCache<K, V> {
    private final int capacity;
    private final long retryNanos;
    private final LongSupplier clock;
    private final Consumer<V> release;
    private final LinkedHashMap<K, V> values = new LinkedHashMap<>(16, .75f, true);
    private final LinkedHashMap<K, Long> failures = new LinkedHashMap<>();

    CoverCache(int capacity, long retryNanos, LongSupplier clock, Consumer<V> release) {
        if (capacity <= 0 || retryNanos <= 0) throw new IllegalArgumentException();
        this.capacity = capacity;
        this.retryNanos = retryNanos;
        this.clock = Objects.requireNonNull(clock);
        this.release = Objects.requireNonNull(release);
    }

    boolean has(K key) {
        if (values.containsKey(key)) return true;
        Long failedAt = failures.get(key);
        if (failedAt == null) return false;
        if (clock.getAsLong() - failedAt < retryNanos) return true;
        failures.remove(key);
        return false;
    }

    V get(K key) { return values.get(key); }

    void put(K key, V value) {
        Objects.requireNonNull(value);
        failures.remove(key);
        V previous = values.put(key, value);
        if (previous != null && !previous.equals(value)) release.accept(previous);
        if (values.size() > capacity) release.accept(values.pollFirstEntry().getValue());
    }

    void failed(K key) {
        if (values.containsKey(key)) return;
        failures.remove(key);
        failures.put(key, clock.getAsLong());
        if (failures.size() > capacity) failures.pollFirstEntry();
    }

    void clear() {
        while (!values.isEmpty()) release.accept(values.pollFirstEntry().getValue());
        failures.clear();
    }
}
