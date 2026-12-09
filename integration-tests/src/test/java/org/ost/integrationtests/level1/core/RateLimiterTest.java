package org.ost.integrationtests.level1.core;

import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Covers the threshold, per-key isolation, the retry-after window, acquire and clear() of RateLimiter, and which counter it uses. */
class RateLimiterTest {

    @Test
    void checkAllowed_underThreshold_doesNotThrow() {
        RateLimiter limiter = RateLimiter.inMemory(limit(3));

        limiter.recordFailure("actor-1");
        limiter.recordFailure("actor-1");

        assertThatCode(() -> limiter.checkAllowed("actor-1", "too many attempts")).doesNotThrowAnyException();
    }

    @Test
    void checkAllowed_atThreshold_throwsTooManyAttemptsException() {
        RateLimiter limiter = RateLimiter.inMemory(limit(2));

        limiter.recordFailure("actor-2");
        limiter.recordFailure("actor-2");

        assertThatThrownBy(() -> limiter.checkAllowed("actor-2", "too many attempts"))
                .isInstanceOf(TooManyAttemptsException.class)
                .hasMessage("too many attempts");
    }

    @Test
    void checkAllowed_atThreshold_exceptionCarriesWindow() {
        RateLimiter limiter = RateLimiter.inMemory(new RateLimitDefinition("test", 1, Duration.ofMinutes(15)));
        limiter.recordFailure("actor-6");

        assertThatThrownBy(() -> limiter.checkAllowed("actor-6", "too many attempts"))
                .isInstanceOf(TooManyAttemptsException.class)
                .satisfies(ex -> assertThat(((TooManyAttemptsException) ex).retryAfter()).contains(Duration.ofMinutes(15)));
    }

    @Test
    void recordFailure_isTrackedPerKey_doesNotAffectOtherKeys() {
        RateLimiter limiter = RateLimiter.inMemory(limit(1));

        limiter.recordFailure("actor-3");

        assertThatThrownBy(() -> limiter.checkAllowed("actor-3", "blocked"))
                .isInstanceOf(TooManyAttemptsException.class);
        assertThatCode(() -> limiter.checkAllowed("actor-4", "blocked")).doesNotThrowAnyException();
    }

    @Test
    void clear_resetsKeyCounterBelowThreshold() {
        RateLimiter limiter = RateLimiter.inMemory(limit(1));
        limiter.recordFailure("actor-5");

        limiter.clear("actor-5");

        assertThatCode(() -> limiter.checkAllowed("actor-5", "blocked")).doesNotThrowAnyException();
    }

    @Test
    void recordAttempt_countsLikeRecordFailure() {
        RateLimiter limiter = RateLimiter.inMemory(limit(1));

        limiter.recordAttempt("k");

        assertThatThrownBy(() -> limiter.checkAllowed("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void acquire_countsUpToTheMaximumAndThenRefusesWithTheMessageAndWindow() {
        RateLimiter limiter = RateLimiter.inMemory(limit(2));

        limiter.acquire("k", "blocked");
        limiter.acquire("k", "blocked");

        assertThatThrownBy(() -> limiter.acquire("k", "blocked"))
                .isInstanceOf(TooManyAttemptsException.class)
                .hasMessage("blocked")
                .satisfies(ex -> assertThat(((TooManyAttemptsException) ex).retryAfter()).contains(Duration.ofMinutes(1)));
    }

    @Test
    void acquire_refused_addsNothingToTheCount() {
        Counter inner = new InMemoryCounter(new CounterDefinition("test", Duration.ofMinutes(1)));
        RateLimiter limiter = new RateLimiter(limit(1), inner);

        limiter.acquire("k", "blocked");
        assertThatThrownBy(() -> limiter.acquire("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);

        assertThat(inner.count("k")).isEqualTo(1);
    }

    @Test
    void acquire_counterThatFails_failsTheCall() {
        Counter failing = new Counter() {
            @Override
            public int count(@NonNull String key) {
                throw new IllegalStateException("store down");
            }

            @Override
            public int increment(@NonNull String key) {
                throw new IllegalStateException("store down");
            }

            @Override
            public boolean tryIncrement(@NonNull String key, int maximum) {
                throw new IllegalStateException("store down");
            }

            @Override
            public void clear(@NonNull String key) {
                throw new IllegalStateException("store down");
            }
        };
        RateLimiter limiter = new RateLimiter(limit(5), failing);

        assertThatThrownBy(() -> limiter.acquire("k", "blocked")).isInstanceOf(IllegalStateException.class).hasMessage("store down");
    }

    @Test
    void of_withInstalledPort_usesThePortsCounterForTheDefinition() {
        RecordingCounterPort port = new RecordingCounterPort();
        RateLimiter limiter = RateLimiter.of(limit(2), factoryWith(port));

        limiter.recordFailure("k");
        limiter.recordFailure("k");

        assertThat(port.requested).containsExactly(new CounterDefinition("test", Duration.ofMinutes(1)));
        assertThatThrownBy(() -> limiter.checkAllowed("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);
        assertThat(port.increments.get()).isEqualTo(2);
    }

    @Test
    void of_withoutPort_countsInMemory() {
        RateLimiter limiter = RateLimiter.of(limit(1), factoryWithout());

        limiter.recordFailure("k");

        assertThatThrownBy(() -> limiter.checkAllowed("k", "blocked")).isInstanceOf(TooManyAttemptsException.class);
    }

    private static RateLimitDefinition limit(int max) {
        return new RateLimitDefinition("test", max, Duration.ofMinutes(1));
    }

    private static ComponentFactory<CounterPort> factoryWith(CounterPort port) {
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("counterPort", port);
        return new ComponentFactory<>(beans.getBeanProvider(CounterPort.class));
    }

    private static ComponentFactory<CounterPort> factoryWithout() {
        return new ComponentFactory<>(new DefaultListableBeanFactory().getBeanProvider(CounterPort.class));
    }

    private static final class RecordingCounterPort implements CounterPort {

        private final List<CounterDefinition> requested = new ArrayList<>();
        private final AtomicInteger increments = new AtomicInteger();

        @Override
        public Counter counter(@NonNull CounterDefinition definition) {
            requested.add(definition);
            InMemoryCounter inner = new InMemoryCounter(definition);
            return new Counter() {
                @Override
                public int count(@NonNull String key) {
                    return inner.count(key);
                }

                @Override
                public int increment(@NonNull String key) {
                    increments.incrementAndGet();
                    return inner.increment(key);
                }

                @Override
                public boolean tryIncrement(@NonNull String key, int maximum) {
                    return inner.tryIncrement(key, maximum);
                }

                @Override
                public void clear(@NonNull String key) {
                    inner.clear(key);
                }
            };
        }
    }
}
