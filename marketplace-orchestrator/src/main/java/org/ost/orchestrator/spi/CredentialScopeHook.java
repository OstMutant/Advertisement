package org.ost.orchestrator.spi;

/** What the current credential may do: an adapter that authenticates a request by a delegated access pass grants it the authority named here. */
public interface CredentialScopeHook {
    String DELEGATED_PASS_AUTHORITY = "DELEGATED_PASS";
}
