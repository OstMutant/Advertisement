package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.stereotype.Service;

/** Hands out the limiters of the application, over the counter of the installed {@link CounterPort} or else the memory of the instance; the adapters get one here because they may not use a port. */
@Service
@RequiredArgsConstructor
public class RateLimiterFactory {

    private final ComponentFactory<CounterPort> counterPorts;

    public RateLimiter create(@NonNull RateLimitDefinition definition) {
        return RateLimiter.of(definition, counterPorts);
    }
}
