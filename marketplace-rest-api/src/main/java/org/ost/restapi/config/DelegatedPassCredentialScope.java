package org.ost.restapi.config;

import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Reads the delegated-pass and API key markers from the current authentication; a thread with no authentication carries neither. */
@Component
public class DelegatedPassCredentialScope implements CredentialScopeHook {

    @Override
    public boolean isDelegatedPass() {
        return holds(DELEGATED_PASS_AUTHORITY);
    }

    @Override
    public boolean isApiRequest() {
        return holds(DELEGATED_PASS_AUTHORITY) || holds(API_KEY_AUTHORITY);
    }

    private boolean holds(String authority) {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .map(Authentication::getAuthorities)
                .map(authorities -> authorities.stream()
                        .anyMatch(granted -> authority.equals(granted.getAuthority())))
                .orElse(false);
    }
}
