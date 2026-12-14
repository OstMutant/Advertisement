package org.ost.restapi.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ApiKeyManagementService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** {@link ApiKeyAuthenticationProvider} turns a known key into a {@code Long} principal and refuses any other. */
@ExtendWith(MockitoExtension.class)
class ApiKeyAuthenticationProviderTest {

    @Mock private ApiKeyManagementService apiKeyManagementService;
    @InjectMocks private ApiKeyAuthenticationProvider provider;

    @Test
    void knownKey_authenticatesTheActorWithTheApiKeyAuthority() {
        when(apiKeyManagementService.resolveActorId("raw-key")).thenReturn(Optional.of(42L));

        Authentication result = provider.authenticate(new BearerTokenAuthenticationToken("raw-key"));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getPrincipal()).isEqualTo(42L);
        assertThat(result.getName()).isEqualTo("42");
        assertThat(result.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly(CredentialScopeHook.API_KEY_AUTHORITY);
    }

    @Test
    void unknownKey_isAnInvalidBearerToken() {
        when(apiKeyManagementService.resolveActorId("bad-key")).thenReturn(Optional.empty());
        BearerTokenAuthenticationToken token = new BearerTokenAuthenticationToken("bad-key");

        assertThatThrownBy(() -> provider.authenticate(token)).isInstanceOf(InvalidBearerTokenException.class);
    }
}
