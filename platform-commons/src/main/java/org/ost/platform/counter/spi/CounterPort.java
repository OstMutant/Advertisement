package org.ost.platform.counter.spi;

import lombok.NonNull;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;

/** Gives the counter of one named count; the implementation decides where the counts are kept. */
public interface CounterPort {

    Counter counter(@NonNull CounterDefinition definition);
}
