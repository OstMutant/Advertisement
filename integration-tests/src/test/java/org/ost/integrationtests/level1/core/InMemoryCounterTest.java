package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The in-memory counter reads without creating entries, counts per key, adds one only below a maximum and forgets one key on clear. */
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
    void tryIncrement_addsUpToTheMaximumAndThenRefusesWithoutAdding() {
        assertThat(counter.tryIncrement("a", 2)).isTrue();
        assertThat(counter.tryIncrement("a", 2)).isTrue();
        assertThat(counter.tryIncrement("a", 2)).isFalse();
        assertThat(counter.tryIncrement("a", 2)).isFalse();

        assertThat(counter.count("a")).isEqualTo(2);
    }

    @Test
    void tryIncrement_countsPerKey() {
        counter.tryIncrement("a", 1);

        assertThat(counter.tryIncrement("a", 1)).isFalse();
        assertThat(counter.tryIncrement("b", 1)).isTrue();
    }

    @Test
    void tryIncrement_manyThreadsAtOnce_exactlyTheMaximumSucceed() throws Exception {
        int threads = 32;
        int maximum = 10;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return counter.tryIncrement("shared", maximum);
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    succeeded++;
                }
            }

            assertThat(succeeded).isEqualTo(maximum);
            assertThat(counter.count("shared")).isEqualTo(maximum);
        } finally {
            pool.shutdownNow();
        }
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
