package org.ost.marketplace.services.auth;

import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.orchestrator.spi.CurrentUserHook;
import org.ost.platform.user.dto.UserDto;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Resolves the acting user from {@code SecurityContextHolder}, relying on one contract: on every authenticated request
 * of the Vaadin chain and of both REST chains (bearer and Basic), {@code Authentication.getName()} is the decimal
 * local actor id. The account and its saved language are read by that id, once per HTTP request.
 */
@Service
@RequiredArgsConstructor
public class AuthContextService implements CurrentUserHook {

    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    private final ActorLookupService actorLookupService;
    private final UserProfileService userProfileService;
    private final CurrentUserMemo    memo;

    /** Empty for a visitor and for a deleted account. */
    @Override
    public Optional<UserDto> getCurrentUser() {
        return getCurrentActorId().flatMap(actorId -> memo.user(actorId, actorLookupService::findActiveById));
    }

    @Override
    public Optional<String> getCurrentUserLocale() {
        return getCurrentActorId().flatMap(actorId -> memo.locale(actorId, userProfileService::findLocale));
    }

    /** The id the current authentication names, empty for a visitor. */
    public Optional<Long> getCurrentActorId() {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .filter(TRUST_RESOLVER::isAuthenticated)
                .map(authentication -> Long.valueOf(authentication.getName()));
    }
}
