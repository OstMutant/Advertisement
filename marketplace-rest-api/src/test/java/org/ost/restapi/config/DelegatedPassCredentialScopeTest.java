package org.ost.restapi.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test for {@link DelegatedPassCredentialScope} against the thread's security context. */
class DelegatedPassCredentialScopeTest {

    private final DelegatedPassCredentialScope scope = new DelegatedPassCredentialScope();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noAuthentication_isNoDelegatedPass() {
        assertThat(scope.isDelegatedPass()).isFalse();
    }

    @Test
    void authenticationWithoutTheMarker_isNoDelegatedPass() {
        authenticateWith("SCOPE_marketplace.own");

        assertThat(scope.isDelegatedPass()).isFalse();
    }

    @Test
    void authenticationWithTheMarker_isADelegatedPass() {
        authenticateWith("SCOPE_marketplace.own", CredentialScopeHook.DELEGATED_PASS_AUTHORITY);

        assertThat(scope.isDelegatedPass()).isTrue();
    }

    @Test
    void authenticationWithTheApiKeyAuthority_isNoDelegatedPass() {
        authenticateWith(CredentialScopeHook.API_KEY_AUTHORITY);

        assertThat(scope.isDelegatedPass()).isFalse();
    }

    @Test
    void noAuthentication_isNoApiRequest() {
        assertThat(scope.isApiRequest()).isFalse();
    }

    @Test
    void authenticationWithOtherAuthorities_isNoApiRequest() {
        authenticateWith("ROLE_USER", "SCOPE_marketplace.own");

        assertThat(scope.isApiRequest()).isFalse();
    }

    @Test
    void delegatedPass_isAnApiRequest() {
        authenticateWith("SCOPE_marketplace.own", CredentialScopeHook.DELEGATED_PASS_AUTHORITY);

        assertThat(scope.isApiRequest()).isTrue();
    }

    @Test
    void apiKeyAuthority_isAnApiRequest() {
        authenticateWith(CredentialScopeHook.API_KEY_AUTHORITY);

        assertThat(scope.isApiRequest()).isTrue();
    }

    private static void authenticateWith(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("42", "credentials", authorities));
    }
}
