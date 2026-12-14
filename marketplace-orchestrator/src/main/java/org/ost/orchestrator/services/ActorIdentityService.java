package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.user.spi.UserIdentityPort;
import org.springframework.stereotype.Service;

import java.util.Optional;

/** Resolves and records the external identities of local accounts for the sign-in adapters. */
@Service
@RequiredArgsConstructor
public class ActorIdentityService {

    private final UserIdentityPort identityPort;

    public Optional<Long> findActorId(@NonNull String issuer, @NonNull String subject) {
        return identityPort.findActorId(issuer, subject);
    }

    public String subjectFor(@NonNull String issuer, @NonNull Long actorId) {
        return identityPort.subjectFor(issuer, actorId);
    }

    public void link(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId) {
        identityPort.link(issuer, subject, actorId);
    }
}
