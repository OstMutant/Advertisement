package org.ost.restapi.config;

import lombok.NonNull;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.core.AuthServerScopes;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.function.Supplier;

/** Allows a write to an authenticated caller; a delegated pass also needs the own-content scope. */
public class DelegatedWriteAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private static final String OWN_CONTENT_AUTHORITY = "SCOPE_" + AuthServerScopes.OWN_CONTENT;
    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    /** A rule that allows any authenticated caller except one carried by a delegated pass. */
    public static AuthorizationManager<RequestAuthorizationContext> refusingDelegatedPasses() {
        return (authentication, context) -> {
            Authentication caller = authentication.get();
            return new AuthorizationDecision(TRUST_RESOLVER.isAuthenticated(caller)
                    && !holds(caller, CredentialScopeHook.DELEGATED_PASS_AUTHORITY));
        };
    }

    @Override
    public AuthorizationResult authorize(@NonNull Supplier<? extends Authentication> authentication,
                                         @NonNull RequestAuthorizationContext context) {
        Authentication caller = authentication.get();
        return new AuthorizationDecision(TRUST_RESOLVER.isAuthenticated(caller)
                && (!holds(caller, CredentialScopeHook.DELEGATED_PASS_AUTHORITY) || holds(caller, OWN_CONTENT_AUTHORITY)));
    }

    private static boolean holds(Authentication caller, String authority) {
        return caller.getAuthorities().stream().anyMatch(granted -> authority.equals(granted.getAuthority()));
    }
}
