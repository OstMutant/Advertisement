package org.ost.restapi.config;

import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Reads the delegated-pass marker from the current authentication; a thread with no authentication carries no pass. */
@Component
public class DelegatedPassCredentialScope implements CredentialScopeHook {

    @Override
    public boolean isDelegatedPass() {
        return Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                .map(Authentication::getAuthorities)
                .map(authorities -> authorities.stream()
                        .anyMatch(granted -> DELEGATED_PASS_AUTHORITY.equals(granted.getAuthority())))
                .orElse(false);
    }
}
