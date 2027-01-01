package org.ost.orchestrator.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;
import org.ost.platform.core.model.EntityRef;

import java.time.Duration;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Short-lived cache of public content that drops what a changed entity makes stale. */
public class PublicContentCache<K, V> {

    private final Cache<K, V> cache;
    private final BiConsumer<PublicContentCache<K, V>, EntityRef> onChange;

    public PublicContentCache(@NonNull Duration ttl, long maxSize, @NonNull BiConsumer<PublicContentCache<K, V>, EntityRef> onChange) {
        this.cache = Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maxSize).build();
        this.onChange = onChange;
    }

    public V find(@NonNull K key, @NonNull Function<K, V> loader) {
        return cache.get(key, loader);
    }

    public void changed(@NonNull EntityRef ref) {
        onChange.accept(this, ref);
    }

    public void invalidate(@NonNull K key) {
        cache.invalidate(key);
    }

    public void invalidateAll() {
        cache.invalidateAll();
    }
}
