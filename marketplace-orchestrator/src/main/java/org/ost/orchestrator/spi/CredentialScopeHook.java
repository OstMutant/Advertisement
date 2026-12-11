package org.ost.orchestrator.spi;

/**
 * Tells whether the current request is carried by a delegated access pass, which holds no role rights; the adapter that
 * authenticates such a request grants it the authority named here. Implemented by marketplace-rest-api's
 * DelegatedPassCredentialScope and called by AuthorizationService and AssistantWriteLimits.
 */
public interface CredentialScopeHook {
    String DELEGATED_PASS_AUTHORITY = "DELEGATED_PASS";

    boolean isDelegatedPass();
}
