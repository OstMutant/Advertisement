package org.ost.platform.core;

import lombok.NonNull;
import org.ost.platform.counter.CounterDefinition;

import java.time.Duration;

/** A limit: at most {@code maxAttempts} counts per key within {@code window}; {@code name} identifies it wherever its counts are kept. */
public record RateLimitDefinition(@NonNull String name, int maxAttempts, @NonNull Duration window) {

    public RateLimitDefinition {
        if (maxAttempts <= 0 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Limit " + name + " needs a positive maximum and a positive window");
        }
    }

    public CounterDefinition counterDefinition() {
        return new CounterDefinition(name, window);
    }
}
