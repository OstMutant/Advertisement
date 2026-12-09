package org.ost.marketplace.services.auth;

import lombok.NonNull;
import org.ost.orchestrator.services.RateLimiterFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Counts failed sign-ins per client address and e-mail (5 per 15 minutes), shared by every entrance that checks a password so none gives a second budget. */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_LOGIN_ATTEMPTS = 5;
    private static final String BLOCKED_MESSAGE = "Too many failed login attempts, try again later";
    private static final RateLimitDefinition FAILURES = new RateLimitDefinition("login-failures", MAX_LOGIN_ATTEMPTS, Duration.ofMinutes(15));

    private final RateLimiter limiter;

    public LoginAttemptLimiter(@NonNull RateLimiterFactory rateLimiters) {
        this.limiter = rateLimiters.create(FAILURES);
    }

    public String key(@NonNull String remoteAddress, @NonNull String email) {
        return remoteAddress + "|" + new EmailAddress(email).value();
    }

    /** Throws {@link TooManyAttemptsException} when the key has used up its failed attempts. */
    public void checkAllowed(@NonNull String key) {
        limiter.checkAllowed(key, BLOCKED_MESSAGE);
    }

    public void recordFailure(@NonNull String key) {
        limiter.recordFailure(key);
    }

    public void clear(@NonNull String key) {
        limiter.clear(key);
    }
}
