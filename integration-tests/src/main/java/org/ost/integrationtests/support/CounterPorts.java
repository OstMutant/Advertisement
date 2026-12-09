package org.ost.integrationtests.support;

import org.ost.platform.core.ComponentFactory;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/** Test helpers for the optional counter port. */
public final class CounterPorts {

    private CounterPorts() {
    }

    /** A factory with no counter port installed, so the limiters fall back to in-memory counters. */
    public static ComponentFactory<CounterPort> none() {
        return new ComponentFactory<>(new DefaultListableBeanFactory().getBeanProvider(CounterPort.class));
    }
}
