package org.ost.platform.counter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/** A {@link Counter} in the memory of one application instance: a key's window is fixed from its first increment and at most 10 000 keys are kept. */
public class InMemoryCounter implements Counter {

    private static final int MAX_KEYS = 10_000;

    private final Cache<String, AtomicInteger> counts;

    public InMemoryCounter(@NonNull CounterDefinition definition) {
        this.counts = Caffeine.newBuilder()
                .expireAfterWrite(definition.window())
                .maximumSize(MAX_KEYS)
                .build();
    }

    @Override
    public int count(@NonNull String key) {
        return Optional.ofNullable(counts.getIfPresent(key)).map(AtomicInteger::get).orElse(0);
    }

    @Override
    public int increment(@NonNull String key) {
        return counts.get(key, _ -> new AtomicInteger(0)).incrementAndGet();
    }

    @Override
    public boolean tryIncrement(@NonNull String key, int maximum) {
        int before = counts.get(key, _ -> new AtomicInteger(0)).getAndUpdate(count -> count < maximum ? count + 1 : count);
        return before < maximum;
    }

    @Override
    public void clear(@NonNull String key) {
        counts.invalidate(key);
    }
}
