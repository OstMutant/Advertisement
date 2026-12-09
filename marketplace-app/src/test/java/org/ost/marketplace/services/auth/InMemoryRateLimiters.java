package org.ost.marketplace.services.auth;

import org.ost.orchestrator.services.RateLimiterFactory;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/** Builds the limiter factory of a unit test with no counter port installed, so the limiters count in memory. */
final class InMemoryRateLimiters {

    private InMemoryRateLimiters() {
    }

    static RateLimiterFactory create() {
        return new RateLimiterFactory(new ComponentFactory<>(new DefaultListableBeanFactory().getBeanProvider(CounterPort.class)));
    }
}
