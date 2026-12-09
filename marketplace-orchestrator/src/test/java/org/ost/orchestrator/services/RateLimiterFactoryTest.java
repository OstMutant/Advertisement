package org.ost.orchestrator.services;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The factory limits in memory when no counter port is installed and over the port's counter when one is. */
class RateLimiterFactoryTest {

    @Test
    void create_withoutInstalledPort_limitsInMemory() {
        RateLimiterFactory factory = new RateLimiterFactory(
                new ComponentFactory<>(new DefaultListableBeanFactory().getBeanProvider(CounterPort.class)));
        RateLimiter limiter = factory.create(limit(1));

        limiter.recordFailure("k");

        assertThatThrownBy(() -> limiter.checkAllowed("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void create_withInstalledPort_usesItsCounterForTheDefinition() {
        Counter counter = mock(Counter.class);
        when(counter.count("k")).thenReturn(5);
        CounterPort port = mock(CounterPort.class);
        when(port.counter(any())).thenReturn(counter);
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("counterPort", port);
        RateLimiterFactory factory = new RateLimiterFactory(new ComponentFactory<>(beans.getBeanProvider(CounterPort.class)));
        RateLimiter limiter = factory.create(limit(5));

        assertThatThrownBy(() -> limiter.checkAllowed("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);
        verify(port).counter(new CounterDefinition("test", Duration.ofMinutes(1)));
    }

    private static RateLimitDefinition limit(int max) {
        return new RateLimitDefinition("test", max, Duration.ofMinutes(1));
    }
}
