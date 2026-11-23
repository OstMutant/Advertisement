package org.ost.platform.core;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.NonNull;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/** In-memory failure counter per caller-supplied key; the window is fixed from a key's first failure, not sliding. */
public class FailureRateLimiter {

    private final Cache<String, AtomicInteger> attempts;
    private final int maxAttempts;
    private final Duration window;

    public FailureRateLimiter(int maxAttempts, @NonNull Duration window) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.attempts = Caffeine.newBuilder()
                .expireAfterWrite(window)
                .maximumSize(10_000)
                .build();
    }

    /** Throws {@link TooManyAttemptsException} with {@code message} if key is already at or over the threshold. */
    public void checkAllowed(@NonNull String key, @NonNull String message) {
        AtomicInteger counter = attempts.getIfPresent(key);
        if (counter != null && counter.get() >= maxAttempts) {
            throw new TooManyAttemptsException(message, window);
        }
    }

    public void recordFailure(@NonNull String key) {
        attempts.get(key, _ -> new AtomicInteger(0)).incrementAndGet();
    }

    /** Same counter as {@link #recordFailure}, under a name that fits a non-failure quota use (e.g. a daily submission cap). */
    public void recordAttempt(@NonNull String key) {
        recordFailure(key);
    }

    /** Invalidates key's counter entry so the next attempt starts from zero. */
    public void clear(@NonNull String key) {
        attempts.invalidate(key);
    }
}
