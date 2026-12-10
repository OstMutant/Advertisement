package org.ost.counter.spi;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.counter.services.CounterService;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.stereotype.Service;

/** Pure delegation to {@link CounterService} -- no business logic of its own, per this project's {@code *PortImpl} convention; not transactional, as the counters it hands out run in the caller's transaction. */
@Service
@RequiredArgsConstructor
public class CounterPortImpl implements CounterPort {

    private final CounterService service;

    @Override
    public Counter counter(@NonNull CounterDefinition definition) {
        return service.counter(definition);
    }
}
