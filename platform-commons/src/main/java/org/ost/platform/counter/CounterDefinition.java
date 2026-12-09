package org.ost.platform.counter;

import lombok.NonNull;

import java.time.Duration;

/** Names one counter and says how long a count lives from its first increment. */
public record CounterDefinition(@NonNull String name, @NonNull Duration window) {
}
