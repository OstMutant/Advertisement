package org.ost.integrationtests.level1.core;

import org.junit.jupiter.api.Test;
import org.ost.platform.core.FailureRateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A check only reads the counter of a key: it never creates one, and it refuses a key that reached its limit through attempts. */
class FailureRateLimiterCheckTest {

    private static final int MAX_ATTEMPTS = 3;
    private static final String MESSAGE = "Too many attempts";

    private final FailureRateLimiter limiter = new FailureRateLimiter(MAX_ATTEMPTS, Duration.ofMinutes(15));

    @Test
    void checkAllowed_manyUnknownKeys_createsNoEntry() {
        for (int i = 0; i < 200; i++) {
            limiter.checkAllowed("unseen-" + i, MESSAGE);
        }

        Object cache = ReflectionTestUtils.getField(limiter, "attempts");
        assertThat(ReflectionTestUtils.<Long>invokeMethod(cache, "estimatedSize")).isZero();
    }

    @Test
    void checkAllowed_keyThatReachedItsLimitThroughAttempts_isRefused() {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            limiter.recordAttempt("client|7");
        }

        assertThatThrownBy(() -> limiter.checkAllowed("client|7", MESSAGE)).isInstanceOf(TooManyAttemptsException.class).hasMessage(MESSAGE);
    }
}
