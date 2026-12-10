package org.ost.orchestrator.services;

import lombok.NonNull;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.stereotype.Service;

import java.time.Duration;

/** Limits sign-in attempts per client address and e-mail (5 per 15 minutes) for every entrance that checks a password: an attempt is counted before the check and a success forgets the count. */
@Service
public class LoginAttemptLimiter {

    private static final int MAX_ATTEMPTS = 5;
    private static final String BLOCKED_MESSAGE = "Too many failed login attempts, try again later";
    private static final RateLimitDefinition ATTEMPTS = new RateLimitDefinition("login-failures", MAX_ATTEMPTS, Duration.ofMinutes(15));

    private final RateLimiter limiter;

    public LoginAttemptLimiter(@NonNull RateLimiterFactory rateLimiters) {
        this.limiter = rateLimiters.create(ATTEMPTS);
    }

    /** The e-mail is normalised and cut to the longest one an account can have, so an overlong one cannot grow the key. */
    public String key(@NonNull String remoteAddress, @NonNull String email) {
        String normalised = new EmailAddress(email).value();
        return remoteAddress + "|" + normalised.substring(0, Math.min(normalised.length(), SignUpDto.EMAIL_MAX_LENGTH));
    }

    /** Counts one attempt in one atomic step and throws {@link TooManyAttemptsException} when the key has used up its attempts. */
    public void acquire(@NonNull String key) {
        limiter.acquire(key, BLOCKED_MESSAGE);
    }

    public void clear(@NonNull String key) {
        limiter.clear(key);
    }
}
