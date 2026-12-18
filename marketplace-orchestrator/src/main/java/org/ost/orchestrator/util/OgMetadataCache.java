package org.ost.orchestrator.util;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Function;

/** Short-lived cache of the data behind the Open Graph tags of a deep link, keyed by entity id. */
public class OgMetadataCache<T> {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final long CACHE_MAX_SIZE = 500;

    private final Cache<Long, Optional<T>> cache = Caffeine.newBuilder()
            .expireAfterWrite(CACHE_TTL)
            .maximumSize(CACHE_MAX_SIZE)
            .build();

    public Optional<T> find(@NonNull Long id, @NonNull Function<Long, Optional<T>> loader) {
        return cache.get(id, loader);
    }

    public void invalidate(@NonNull Long id) {
        cache.invalidate(id);
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }
}
