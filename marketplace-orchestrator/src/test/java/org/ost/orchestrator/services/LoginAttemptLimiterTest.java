package org.ost.orchestrator.services;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;
import org.ost.platform.counter.spi.CounterPort;
import org.ost.platform.user.dto.SignUpDto;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests the shared sign-in limit: five attempts per key, also when they arrive at once, clearing a key unlocks it, and the limit asks the installed port for its own name. */
class LoginAttemptLimiterTest {

    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
            new RateLimiterFactory(new ComponentFactory<>(new DefaultListableBeanFactory().getBeanProvider(CounterPort.class))));

    @Test
    void limit_asksTheInstalledPortForItsOwnName() {
        List<CounterDefinition> requested = new ArrayList<>();
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("counterPort", (CounterPort) definition -> {
            requested.add(definition);
            return new InMemoryCounter(definition);
        });

        new LoginAttemptLimiter(new RateLimiterFactory(new ComponentFactory<>(beans.getBeanProvider(CounterPort.class))));

        assertThat(requested).extracting(CounterDefinition::name).containsExactly("login-failures");
    }

    @Test
    void keyJoinsTheRemoteAddressAndTheNormalisedEmail() {
        String key = limiter.key("1.2.3.4", "  A@Example.com ");

        assertThat(key).isEqualTo(limiter.key("1.2.3.4", "a@example.com")).startsWith("1.2.3.4|");
        assertThat(key).isNotEqualTo(limiter.key("5.6.7.8", "a@example.com"));
    }

    @Test
    void keyCutsAnOverlongEmail() {
        String overlong = "a".repeat(SignUpDto.EMAIL_MAX_LENGTH + 50);

        assertThat(limiter.key("1.2.3.4", overlong)).hasSize("1.2.3.4|".length() + SignUpDto.EMAIL_MAX_LENGTH);
    }

    @Test
    void sixthAttemptIsRefused() {
        String key = limiter.key("1.2.3.4", "a@example.com");
        attempt(key, 5);

        assertThatThrownBy(() -> limiter.acquire(key)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void clearingTheKeyUnlocksIt() {
        String key = limiter.key("1.2.3.4", "a@example.com");
        attempt(key, 5);

        limiter.clear(key);

        assertThatCode(() -> limiter.acquire(key)).doesNotThrowAnyException();
    }

    @Test
    void attemptsOfOneKeyDoNotLockAnother() {
        attempt(limiter.key("1.2.3.4", "a@example.com"), 5);

        assertThatCode(() -> limiter.acquire(limiter.key("1.2.3.4", "b@example.com"))).doesNotThrowAnyException();
    }

    @Test
    void attemptsSentAtOnceGetNoMoreThanTheLimit() throws InterruptedException {
        String key = limiter.key("1.2.3.4", "a@example.com");
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger admitted = new AtomicInteger();

        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                threads.submit(() -> {
                    start.await();
                    limiter.acquire(key);
                    admitted.incrementAndGet();
                    return null;
                });
            }
            start.countDown();
        }

        assertThat(admitted).hasValue(5);
    }

    private void attempt(String key, int times) {
        for (int i = 0; i < times; i++) {
            limiter.acquire(key);
        }
    }
}
