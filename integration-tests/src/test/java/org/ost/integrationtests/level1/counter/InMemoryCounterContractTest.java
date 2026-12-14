package org.ost.integrationtests.level1.counter;

import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;

/** The in-memory counter keeps the promises of {@link CounterContract}. */
class InMemoryCounterContractTest implements CounterContract {

    @Override
    public Counter newCounter(CounterDefinition definition) {
        return new InMemoryCounter(definition);
    }
}
