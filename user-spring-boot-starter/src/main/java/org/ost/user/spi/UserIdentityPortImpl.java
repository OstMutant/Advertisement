package org.ost.user.spi;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.user.spi.UserIdentityPort;
import org.ost.user.services.UserIdentityService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Delegates every {@link UserIdentityPort} method to {@code UserIdentityService}. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserIdentityPortImpl implements UserIdentityPort {

    private final UserIdentityService identityService;

    @Override
    public Optional<Long> findActorId(@NonNull String issuer, @NonNull String subject) {
        return identityService.findActorId(issuer, subject);
    }

    @Override
    @Transactional
    public String subjectFor(@NonNull String issuer, @NonNull Long actorId) {
        return identityService.subjectFor(issuer, actorId);
    }

    @Override
    @Transactional
    public void link(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId) {
        identityService.link(issuer, subject, actorId);
    }
}
