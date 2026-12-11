package org.ost.orchestrator.services;

import lombok.NonNull;
import org.ost.orchestrator.config.AssistantLimitProperties;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.springframework.stereotype.Service;

import java.time.Duration;

/** The daily limits on advertisements created and deleted through a delegated pass, counted per account; any other caller counts nothing. */
@Service
public class AssistantWriteLimits {

    private static final Duration WINDOW = Duration.ofDays(1);

    private final CredentialScopeHook credentialScopeHook;
    private final RateLimiter creations;
    private final RateLimiter deletions;

    public AssistantWriteLimits(@NonNull CredentialScopeHook credentialScopeHook, @NonNull RateLimiterFactory rateLimiters,
            @NonNull AssistantLimitProperties properties) {
        this.credentialScopeHook = credentialScopeHook;
        this.creations = rateLimiters.create(new RateLimitDefinition("assistant-ad-creations", properties.createdPerDay(), WINDOW));
        this.deletions = rateLimiters.create(new RateLimitDefinition("assistant-ad-deletions", properties.deletedPerDay(), WINDOW));
    }

    /** Counts one created advertisement of a pass, throwing TooManyAttemptsException when the account has used up its day. */
    public void countCreation(@NonNull Long actorId) {
        count(creations, actorId, "An assistant may create no more advertisements for this account today, try again tomorrow");
    }

    /** Counts one deleted advertisement of a pass, throwing TooManyAttemptsException when the account has used up its day. */
    public void countDeletion(@NonNull Long actorId) {
        count(deletions, actorId, "An assistant may delete no more advertisements of this account today, try again tomorrow");
    }

    private void count(RateLimiter limiter, Long actorId, String message) {
        if (credentialScopeHook.isDelegatedPass()) {
            limiter.acquire(actorId.toString(), message);
        }
    }
}
