package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.token.PublicClientRefreshTokenGenerator;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.DefaultOAuth2TokenContext;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Pure unit test for {@link PublicClientRefreshTokenGenerator}: no Spring context, no database. */
class PublicClientRefreshTokenGeneratorTest {

    private final PublicClientRefreshTokenGenerator generator = new PublicClientRefreshTokenGenerator();

    @Test
    void generate_refreshTokenForClientWithRefreshGrant_expiresAfterConfiguredLifetime() {
        RegisteredClient client = publicClient().build();

        OAuth2RefreshToken token = generator.generate(refreshContext(client).build());

        assertThat(token).isNotNull();
        assertThat(Duration.between(token.getIssuedAt(), token.getExpiresAt())).isEqualTo(Duration.ofDays(30));
        assertThat(token.getTokenValue()).hasSizeGreaterThanOrEqualTo(100);
    }

    @Test
    void generate_refreshTokenForAuthorizationCodeGrant_isIssued() {
        RegisteredClient client = publicClient().build();
        OAuth2AuthorizationCodeAuthenticationToken codeGrant = new OAuth2AuthorizationCodeAuthenticationToken(
                "code",
                new OAuth2ClientAuthenticationToken(client, ClientAuthenticationMethod.NONE, null),
                "https://client.example.com/callback",
                Map.of());
        DefaultOAuth2TokenContext context = refreshContext(client)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrant(codeGrant)
                .build();

        assertThat(generator.generate(context)).isNotNull();
    }

    @Test
    void generate_clientWithoutRefreshGrant_returnsNull() {
        RegisteredClient client = RegisteredClient.withId("c1").clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .scope("marketplace.own")
                .build();

        assertThat(generator.generate(refreshContext(client).build())).isNull();
    }

    @Test
    void generate_accessTokenType_returnsNull() {
        RegisteredClient client = publicClient().build();
        DefaultOAuth2TokenContext context = DefaultOAuth2TokenContext.builder()
                .registeredClient(client)
                .tokenType(OAuth2TokenType.ACCESS_TOKEN)
                .build();

        assertThat(generator.generate(context)).isNull();
    }

    @Test
    void generate_calledTwice_issuesDifferentTokens() {
        RegisteredClient client = publicClient().build();

        String first = generator.generate(refreshContext(client).build()).getTokenValue();
        String second = generator.generate(refreshContext(client).build()).getTokenValue();

        assertThat(first).isNotEqualTo(second);
    }

    private static DefaultOAuth2TokenContext.Builder refreshContext(RegisteredClient client) {
        return DefaultOAuth2TokenContext.builder()
                .registeredClient(client)
                .tokenType(OAuth2TokenType.REFRESH_TOKEN);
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
