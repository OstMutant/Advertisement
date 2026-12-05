package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.ost.auth.server.client.PublicClientRefreshAuthenticationProvider;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Pure unit test for {@link PublicClientRefreshAuthenticationProvider}: no Spring context, no database. */
class PublicClientRefreshAuthenticationProviderTest {

    private final RegisteredClientRepository repository = Mockito.mock(RegisteredClientRepository.class);
    private final PublicClientRefreshAuthenticationProvider provider = new PublicClientRefreshAuthenticationProvider(repository);

    @Test
    void authenticate_validPublicRefreshRequest_returnsAuthenticatedClientToken() {
        when(repository.findByClientId("c1")).thenReturn(publicClient().build());

        var result = provider.authenticate(refreshRequest(ClientAuthenticationMethod.NONE));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result).isInstanceOfSatisfying(OAuth2ClientAuthenticationToken.class, token -> {
            assertThat(token.getRegisteredClient().getClientId()).isEqualTo("c1");
            assertThat(token.getClientAuthenticationMethod()).isEqualTo(ClientAuthenticationMethod.NONE);
        });
    }

    @Test
    void authenticate_unknownClientId_throwsInvalidClient() {
        when(repository.findByClientId("c1")).thenReturn(null);

        assertThatThrownBy(() -> provider.authenticate(refreshRequest(ClientAuthenticationMethod.NONE)))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client"));
    }

    @Test
    void authenticate_clientWithoutRefreshGrant_throwsInvalidClient() {
        RegisteredClient client = RegisteredClient.withId("c1").clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .build();
        when(repository.findByClientId("c1")).thenReturn(client);

        assertThatThrownBy(() -> provider.authenticate(refreshRequest(ClientAuthenticationMethod.NONE)))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client"));
    }

    @Test
    void authenticate_clientNotAllowingNoneMethod_throwsInvalidClient() {
        RegisteredClient client = RegisteredClient.withId("c1").clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientSecret("s")
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .build();
        when(repository.findByClientId("c1")).thenReturn(client);

        assertThatThrownBy(() -> provider.authenticate(refreshRequest(ClientAuthenticationMethod.NONE)))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client"));
    }

    @Test
    void authenticate_authorizationCodeGrant_returnsNull() {
        var request = new OAuth2ClientAuthenticationToken("c1", ClientAuthenticationMethod.NONE, null,
                Map.of("grant_type", "authorization_code"));

        assertThat(provider.authenticate(request)).isNull();
    }

    @Test
    void authenticate_basicAuthenticatedRefreshRequest_returnsNull() {
        assertThat(provider.authenticate(refreshRequest(ClientAuthenticationMethod.CLIENT_SECRET_BASIC))).isNull();
    }

    @Test
    void supports_clientAuthenticationToken_isTrueAndStringIsFalse() {
        assertThat(provider.supports(OAuth2ClientAuthenticationToken.class)).isTrue();
        assertThat(provider.supports(String.class)).isFalse();
    }

    private static OAuth2ClientAuthenticationToken refreshRequest(ClientAuthenticationMethod method) {
        return new OAuth2ClientAuthenticationToken("c1", method, null, Map.of("grant_type", "refresh_token"));
    }

    private static RegisteredClient.Builder publicClient() {
        return RegisteredClient.withId("c1").clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri("https://client.example.com/callback")
                .scope("marketplace.own")
                .tokenSettings(TokenSettings.builder().refreshTokenTimeToLive(Duration.ofDays(30)).build());
    }
}
