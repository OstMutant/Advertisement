package org.ost.counter.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.counter.repository.CounterRepository;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;

/** A {@link Counter} kept in {@code rate_limit_counter}, so every instance of the application counts in one place; its calls join the caller's transaction. */
@RequiredArgsConstructor
public class DatabaseCounter implements Counter {

    @NonNull private final CounterRepository repository;
    @NonNull private final CounterDefinition definition;

    @Override
    public int count(@NonNull String key) {
        return repository.count(definition.name(), KeyHash.of(key));
    }

    @Override
    public int increment(@NonNull String key) {
        return repository.increment(definition.name(), KeyHash.of(key), definition.window());
    }

    @Override
    public boolean tryIncrement(@NonNull String key, int maximum) {
        return repository.tryIncrement(definition.name(), KeyHash.of(key), definition.window(), maximum);
    }

    @Override
    public void clear(@NonNull String key) {
        repository.clear(definition.name(), KeyHash.of(key));
    }
}
