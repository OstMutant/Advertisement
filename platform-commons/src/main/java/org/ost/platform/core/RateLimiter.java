package org.ost.platform.core;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.InMemoryCounter;
import org.ost.platform.counter.spi.CounterPort;

/** Per-key limit over a {@link Counter}: a key at or over its maximum is refused until its window is over; the window is fixed from the key's first count, not sliding. */
@RequiredArgsConstructor
public class RateLimiter {

    @NonNull private final RateLimitDefinition definition;
    @NonNull private final Counter counter;

    /** The limiter over the counter of the installed {@link CounterPort}, or over an in-memory counter when none is installed. */
    public static RateLimiter of(@NonNull RateLimitDefinition definition, @NonNull ComponentFactory<CounterPort> counterPorts) {
        Counter counter = counterPorts.findIfAvailable()
                .map(port -> port.counter(definition.counterDefinition()))
                .orElseGet(() -> new InMemoryCounter(definition.counterDefinition()));
        return new RateLimiter(definition, counter);
    }

    public static RateLimiter inMemory(@NonNull RateLimitDefinition definition) {
        return new RateLimiter(definition, new InMemoryCounter(definition.counterDefinition()));
    }

    /** Throws {@link TooManyAttemptsException} with {@code message} if key is already at or over the threshold. */
    public void checkAllowed(@NonNull String key, @NonNull String message) {
        if (counter.count(key) >= definition.maxAttempts()) {
            throw new TooManyAttemptsException(message, definition.window());
        }
    }

    /** Counts one attempt and throws {@link TooManyAttemptsException} with {@code message} when the key already used up its attempts. */
    public void acquire(@NonNull String key, @NonNull String message) {
        if (!counter.tryIncrement(key, definition.maxAttempts())) {
            throw new TooManyAttemptsException(message, definition.window());
        }
    }

    public void recordFailure(@NonNull String key) {
        counter.increment(key);
    }

    /** Same counter as {@link #recordFailure}, under a name that fits a non-failure quota use (e.g. a daily submission cap). */
    public void recordAttempt(@NonNull String key) {
        recordFailure(key);
    }

    /** Forgets the key's count so the next attempt starts from zero. */
    public void clear(@NonNull String key) {
        counter.clear(key);
    }
}
