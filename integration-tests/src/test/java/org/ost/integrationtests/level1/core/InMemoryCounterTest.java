package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** The in-memory counter reads without creating entries, counts per key and forgets one key on clear. */
class InMemoryCounterTest {

    private final InMemoryCounter counter = new InMemoryCounter(new CounterDefinition("test", Duration.ofMinutes(15)));

    @Test
    void count_manyUnknownKeys_isZeroAndCreatesNoEntry() {
        for (int i = 0; i < 200; i++) {
            assertThat(counter.count("unseen-" + i)).isZero();
        }

        Object cache = ReflectionTestUtils.getField(counter, "counts");
        assertThat(ReflectionTestUtils.<Long>invokeMethod(cache, "estimatedSize")).isZero();
    }

    @Test
    void increment_countsPerKey() {
        assertThat(counter.increment("a")).isEqualTo(1);
        assertThat(counter.increment("a")).isEqualTo(2);
        assertThat(counter.increment("b")).isEqualTo(1);
        assertThat(counter.count("a")).isEqualTo(2);
    }

    @Test
    void clear_forgetsOnlyThatKey() {
        counter.increment("a");
        counter.increment("b");

        counter.clear("a");

        assertThat(counter.count("a")).isZero();
        assertThat(counter.count("b")).isEqualTo(1);
    }
}
