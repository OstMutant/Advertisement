package org.ost.platform.core;

import lombok.NonNull;
import org.ost.platform.counter.CounterDefinition;

import java.time.Duration;

/** A limit: at most {@code maxAttempts} counts per key within {@code window}; {@code name} identifies it wherever its counts are kept. */
public record RateLimitDefinition(@NonNull String name, int maxAttempts, @NonNull Duration window) {

    public CounterDefinition counterDefinition() {
        return new CounterDefinition(name, window);
    }
}
