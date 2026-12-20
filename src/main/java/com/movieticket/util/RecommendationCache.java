package com.movieticket.util;

import java.sql.SQLException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.concurrent.*;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** An invalidation detaches even an in-flight load. No database work under the map lock. */
final class RecommendationCache<K,V> {
    interface Loader<T> { T load() throws SQLException; }
    private record Entry<T>(long started, FutureTask<T> task) {}
    private final LinkedHashMap<K,Entry<V>> entries = new LinkedHashMap<>(16,.75f,true);
    private final int capacity;
    private final LongSupplier nanos;
    RecommendationCache(int capacity, LongSupplier nanos) {
        this.capacity = capacity;
        this.nanos = nanos;
    }

    V get(K key, Duration ttl, Loader<V> loader) throws SQLException {
        Entry<V> e;
        synchronized (entries) {
            e = entries.get(key);
            long now = nanos.getAsLong();
            if (e == null || e.task.isDone() && now-e.started >= ttl.toNanos()) {
                e = new Entry<>(now,new FutureTask<>(loader::load));
                entries.put(key,e);
                if (entries.size()>capacity) entries.pollFirstEntry();
            }
        }
        e.task.run();
        try {
            return e.task.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        } catch (ExecutionException failure) {
            synchronized (entries) { entries.remove(key,e); }
            if (failure.getCause() instanceof SQLException sql) throw sql;
            if (failure.getCause() instanceof RuntimeException ex) throw ex;
            if (failure.getCause() instanceof Error error) throw error;
            throw new IllegalStateException(failure.getCause());
        }
    }

    void remove(Predicate<K> filter) {
        synchronized (entries) { entries.keySet().removeIf(filter); }
    }
}
