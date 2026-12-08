package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link ClientSettingsPolicy}: no Spring context, no database. */
class ClientSettingsPolicyTest {

    private final ClientSettingsPolicy policy = new ClientSettingsPolicy(AuthServerTestFixtures.properties());

    @Test
    void apply_restatesClientAsPublicPkceClient() {
        RegisteredClient client = clientBuilder().build();

        RegisteredClient restated = policy.apply(client);

        assertThat(restated.getClientAuthenticationMethods()).containsExactly(ClientAuthenticationMethod.NONE);
        assertThat(restated.getClientSecret()).isNull();
        assertThat(restated.getAuthorizationGrantTypes())
                .containsExactlyInAnyOrder(AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN);
        assertThat(restated.getScopes()).containsExactly("marketplace.own");
        assertThat(restated.getClientSettings().isRequireProofKey()).isTrue();
        assertThat(restated.getClientSettings().isRequireAuthorizationConsent()).isTrue();
        assertThat(restated.getTokenSettings().getAccessTokenTimeToLive()).isEqualTo(Duration.ofMinutes(15));
        assertThat(restated.getTokenSettings().getRefreshTokenTimeToLive()).isEqualTo(Duration.ofDays(30));
        assertThat(restated.getTokenSettings().isReuseRefreshTokens()).isFalse();
        assertThat(restated.getRedirectUris()).isEqualTo(client.getRedirectUris());
    }

    @Test
    void apply_clientWithoutScope_getsOwnScope() {
        RegisteredClient client = baseBuilder().build();

        assertThat(policy.apply(client).getScopes()).containsExactly("marketplace.own");
    }

    @Test
    void apply_foreignScope_throwsInvalidClientMetadata() {
        RegisteredClient client = baseBuilder().scope("other.scope").build();

        assertThatThrownBy(() -> policy.apply(client))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client_metadata"));
    }

    @Test
    void apply_clientCredentialsGrantAlongsideAuthorizationCode_throwsInvalidClientMetadata() {
        RegisteredClient client = clientBuilder()
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .build();

        assertThatThrownBy(() -> policy.apply(client))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client_metadata"));
    }

    @Test
    void apply_clientCredentialsOnlyWithoutRedirectUri_throwsInvalidClientMetadata() {
        RegisteredClient client = RegisteredClient.withId("c2").clientId("c2")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .build();

        assertThatThrownBy(() -> policy.apply(client))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client_metadata"));
    }

    @Test
    void apply_redirectUriWithComma_throwsInvalidClientMetadata() {
        RegisteredClient client = clientBuilder()
                .redirectUris(uris -> {
                    uris.clear();
                    uris.add("https://client.example.com/a,b");
                })
                .build();

        assertThatThrownBy(() -> policy.apply(client))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_client_metadata"));
    }

    @Test
    void apply_redirectUriWithEncodedComma_isKept() {
        RegisteredClient client = clientBuilder()
                .redirectUris(uris -> {
                    uris.clear();
                    uris.add("https://client.example.com/a%2Cb");
                })
                .build();

        assertThat(policy.apply(client).getRedirectUris()).containsExactly("https://client.example.com/a%2Cb");
    }

    private static RegisteredClient.Builder clientBuilder() {
        return baseBuilder().scope("marketplace.own");
    }

    private static RegisteredClient.Builder baseBuilder() {
        return RegisteredClient.withId("c1").clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback");
    }
}
