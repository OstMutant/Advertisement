package org.ost.counter.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.counter.repository.CounterRepository;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Hands out one database counter per limit name and refuses a second one, so two limits can never share a count by accident. */
@Service
@RequiredArgsConstructor
public class CounterService {

    private static final int MAX_NAME_LENGTH = 100;

    private final CounterRepository repository;
    private final Set<String> issuedNames = ConcurrentHashMap.newKeySet();

    public Counter counter(@NonNull CounterDefinition definition) {
        if (definition.name().length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("The limit name is longer than " + MAX_NAME_LENGTH + " characters: " + definition.name());
        }
        if (!issuedNames.add(definition.name())) {
            throw new IllegalStateException("The limit name is already in use: " + definition.name());
        }
        return new DatabaseCounter(repository, definition);
    }
}
