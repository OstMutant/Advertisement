package org.ost.orchestrator.spi;

/** Tells whether the current request is carried by a delegated access pass, which holds no role rights, and whether it came through the REST API with a pass or a key; the adapter that authenticates it grants the authorities named here. */
public interface CredentialScopeHook {
    String DELEGATED_PASS_AUTHORITY = "DELEGATED_PASS";
    String API_KEY_AUTHORITY = "API_KEY";

    boolean isDelegatedPass();

    /** True when the current request came through the REST API with a delegated pass or an API key. */
    boolean isApiRequest();
}
