package org.ost.orchestrator.spi;

/**
 * Tells whether the current request is carried by a delegated access pass, which holds no role rights; the adapter that
 * authenticates such a request grants it the authority named here. The adapter also grants an API key request the
 * API key authority named here. Implemented by marketplace-rest-api's DelegatedPassCredentialScope and called by
 * AuthorizationService, AssistantWriteLimits and CreationChannelService.
 */
public interface CredentialScopeHook {
    String DELEGATED_PASS_AUTHORITY = "DELEGATED_PASS";
    String API_KEY_AUTHORITY = "API_KEY";

    boolean isDelegatedPass();

    /** True when the current request came through the REST API with a delegated pass or an API key. */
    boolean isApiRequest();
}
