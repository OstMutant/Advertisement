package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.ost.auth.server.authorization.LocalhostRedirectUriValidator;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link LocalhostRedirectUriValidator}: no Spring context, no database. */
class LocalhostRedirectUriValidatorTest {

    private final LocalhostRedirectUriValidator validator = new LocalhostRedirectUriValidator();

    @ParameterizedTest
    @CsvSource({
            "http://localhost/callback, http://localhost:53999/callback",
            "http://localhost/callback, http://localhost/callback",
            "http://localhost:8123/callback, http://localhost:53999/callback",
            "http://localhost/callback?app=a, http://localhost:53999/callback?app=a",
            "http://127.0.0.1/callback, http://127.0.0.1:53999/callback",
            "https://client.example.com/callback, https://client.example.com/callback"
    })
    void accepts(String registered, String requested) {
        assertThatCode(() -> validator.accept(context(registered, requested))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @CsvSource({
            "http://localhost/callback, http://localhost:53999/other",
            "http://localhost/callback, http://localhost:53999/callback/",
            "http://localhost/callback, http://localhost:53999/callback?next=x",
            "http://localhost/callback, https://localhost:53999/callback",
            "http://localhost/callback, http://localhost.evil.example:53999/callback",
            "http://localhost/callback, http://user@localhost:53999/callback",
            "http://localhost/callback, http://localhost:1@evil.example/callback",
            "http://localhost/callback, http://localhost:53999/callback#part",
            "http://localhost/callback, http://127.0.0.1:53999/callback",
            "https://localhost/callback, https://localhost:53999/callback",
            "https://client.example.com/callback, http://localhost:53999/callback",
            "https://client.example.com/callback, https://client.example.com:8443/callback"
    })
    void refuses(String registered, String requested) {
        assertThatThrownBy(() -> validator.accept(context(registered, requested)))
                .isInstanceOf(OAuth2AuthorizationCodeRequestAuthenticationException.class);
    }

    private static OAuth2AuthorizationCodeRequestAuthenticationContext context(String registered, String requested) {
        OAuth2AuthorizationCodeRequestAuthenticationToken token = new OAuth2AuthorizationCodeRequestAuthenticationToken(
                "https://id.example.com/oauth2/authorize", "c1", new TestingAuthenticationToken("user", "pw"),
                requested, "s", Set.of("marketplace.own"), Map.of());
        return OAuth2AuthorizationCodeRequestAuthenticationContext.with(token)
                .registeredClient(RegisteredClient.withId("c1")
                        .clientId("c1")
                        .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                        .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                        .redirectUri(registered)
                        .scope("marketplace.own")
                        .build())
                .build();
    }
}
