package org.ost.integrationtests.level1.counter;

import org.junit.jupiter.api.Test;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** What every {@link Counter} promises, whether it counts in memory or in the database: the same calls give the same counts. */
interface CounterContract {

    Counter newCounter(CounterDefinition definition);

    private Counter counter() {
        return newCounter(new CounterDefinition("contract-" + UUID.randomUUID(), Duration.ofMinutes(15)));
    }

    @Test
    default void count_unknownKey_isZero() {
        assertThat(counter().count("unseen")).isZero();
    }

    @Test
    default void increment_countsAndReturnsTheNewCount() {
        Counter counter = counter();

        assertThat(counter.increment("a")).isEqualTo(1);
        assertThat(counter.increment("a")).isEqualTo(2);
        assertThat(counter.count("a")).isEqualTo(2);
    }

    @Test
    default void tryIncrement_addsUpToTheMaximumAndThenRefusesWithoutAdding() {
        Counter counter = counter();

        assertThat(counter.tryIncrement("a", 2)).isTrue();
        assertThat(counter.tryIncrement("a", 2)).isTrue();
        assertThat(counter.tryIncrement("a", 2)).isFalse();

        assertThat(counter.count("a")).isEqualTo(2);
    }

    @Test
    default void keys_areCountedIndependently() {
        Counter counter = counter();
        counter.tryIncrement("a", 1);

        assertThat(counter.tryIncrement("a", 1)).isFalse();
        assertThat(counter.tryIncrement("b", 1)).isTrue();
    }

    @Test
    default void clear_forgetsOnlyThatKey() {
        Counter counter = counter();
        counter.increment("a");
        counter.increment("b");

        counter.clear("a");

        assertThat(counter.count("a")).isZero();
        assertThat(counter.count("b")).isEqualTo(1);
    }
}
