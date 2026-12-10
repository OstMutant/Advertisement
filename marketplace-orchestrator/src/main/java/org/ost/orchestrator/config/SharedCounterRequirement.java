package org.ost.orchestrator.config;

import lombok.RequiredArgsConstructor;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.RateLimitSwitch;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.SmartInitializingSingleton;

/** Stops the start-up when the shared counters are switched on and no counter module provides the port, so nobody believes a limit is shared when it is not. */
@RequiredArgsConstructor
public class SharedCounterRequirement implements SmartInitializingSingleton {

    private final ComponentFactory<CounterPort> counterPorts;

    @Override
    public void afterSingletonsInstantiated() {
        if (counterPorts.findIfAvailable().isEmpty()) {
            throw new IllegalStateException(RateLimitSwitch.SHARED_PROPERTY + " is true, but no CounterPort is installed: add counter-spring-boot-starter");
        }
    }
}
