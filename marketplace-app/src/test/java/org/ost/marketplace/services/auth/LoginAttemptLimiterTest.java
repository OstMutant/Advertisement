package org.ost.marketplace.services.auth;

import org.junit.jupiter.api.Test;
import org.ost.orchestrator.services.RateLimiterFactory;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.CounterDefinition;
import org.ost.platform.counter.InMemoryCounter;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Tests the shared failed-sign-in counter: five failures lock a key, clearing it unlocks it, the failures of another key do not lock it, and the limit asks the installed port for its own name. */
class LoginAttemptLimiterTest {

    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(InMemoryRateLimiters.create());

    @Test
    void limit_asksTheInstalledPortForItsOwnName() {
        List<CounterDefinition> requested = new ArrayList<>();
        DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
        beans.registerSingleton("counterPort", (CounterPort) definition -> {
            requested.add(definition);
            return new InMemoryCounter(definition);
        });

        LoginAttemptLimiter created = new LoginAttemptLimiter(new RateLimiterFactory(new ComponentFactory<>(beans.getBeanProvider(CounterPort.class))));
        created.checkAllowed(created.key("1.2.3.4", "a@example.com"));

        assertThat(requested).extracting(CounterDefinition::name).containsExactly("login-failures");
    }

    @Test
    void keyJoinsTheRemoteAddressAndTheEmail() {
        String key = limiter.key("1.2.3.4", "a@example.com");

        assertThat(key).startsWith("1.2.3.4|");
        assertThat(key).isNotEqualTo(limiter.key("5.6.7.8", "a@example.com"));
    }

    @Test
    void fiveFailuresLockTheKey() {
        String key = limiter.key("1.2.3.4", "a@example.com");
        failTimes(key, 5);

        assertThatThrownBy(() -> limiter.checkAllowed(key)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void fourFailuresDoNotLockTheKey() {
        String key = limiter.key("1.2.3.4", "a@example.com");
        failTimes(key, 4);

        assertThatCode(() -> limiter.checkAllowed(key)).doesNotThrowAnyException();
    }

    @Test
    void clearingTheKeyUnlocksIt() {
        String key = limiter.key("1.2.3.4", "a@example.com");
        failTimes(key, 5);

        limiter.clear(key);

        assertThatCode(() -> limiter.checkAllowed(key)).doesNotThrowAnyException();
    }

    @Test
    void failuresOfOneKeyDoNotLockAnother() {
        failTimes(limiter.key("1.2.3.4", "a@example.com"), 5);

        assertThatCode(() -> limiter.checkAllowed(limiter.key("1.2.3.4", "b@example.com"))).doesNotThrowAnyException();
    }

    private void failTimes(String key, int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(key);
        }
    }
}
