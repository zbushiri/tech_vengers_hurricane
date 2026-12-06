package location;

import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/** Reuses finished map lookups and shares requests that are already in progress. */
final class MapLookupCache<K, V> {
    private final Map<K, CompletableFuture<V>> pending = new HashMap<>();
    private final LinkedHashMap<K, Entry<V>> completed = new LinkedHashMap<>(16, 0.75f, true);
    private final int limit;
    private final long lifetime;

    MapLookupCache(int limit, Duration lifetime) {
        this.limit = limit;
        this.lifetime = lifetime.toNanos();
    }

    V lookup(K key, Lookup<V> loader) throws IOException, InterruptedException {
        CompletableFuture<V> result;
        synchronized (this) {
            Entry<V> previous = completed.get(key);
            if (previous != null && System.nanoTime() - previous.created() < lifetime) return previous.value();
            completed.remove(key);
            result = pending.computeIfAbsent(key, ignored -> start(key, loader));
        }

        try {
            return result.get();
        } catch (ExecutionException failure) {
            switch (failure.getCause()) {
                case IOException error -> throw error;
                case InterruptedException error -> throw error;
                case RuntimeException error -> throw error;
                case Error error -> throw error;
                default -> throw new IOException("Map lookup failed.", failure.getCause());
            }
        }
    }

    private CompletableFuture<V> start(K key, Lookup<V> loader) {
        var result = new CompletableFuture<V>();
        Thread.ofVirtual().start(() -> {
            try {
                V value = loader.load();
                synchronized (this) {
                    completed.put(key, new Entry<>(value, System.nanoTime()));
                    if (completed.size() > limit) completed.pollFirstEntry();
                    pending.remove(key);
                }
                result.complete(value);
            } catch (Throwable failure) {
                // Remove failed results so a later call can retry.
                synchronized (this) {
                    pending.remove(key, result);
                }
                result.completeExceptionally(failure);
            }
        });
        return result;
    }

    @FunctionalInterface
    interface Lookup<V> {
        V load() throws IOException, InterruptedException;
    }

    private record Entry<V>(V value, long created) { }
}
