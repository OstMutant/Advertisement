package org.ost.integrationtests.level1.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.ost.auth.server.authorization.DefaultScopeAuthorizationRequestConverter;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.authentication.AuthenticationConverter;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Pure unit test for {@link DefaultScopeAuthorizationRequestConverter}: no Spring context, no database. */
class DefaultScopeAuthorizationRequestConverterTest {

    private static final String OWN_SCOPE = "marketplace.own";

    private final HttpServletRequest httpRequest = mock(HttpServletRequest.class);
    private final AuthenticationConverter codeRequests = mock(AuthenticationConverter.class);
    private final RegisteredClientRepository clients = mock(RegisteredClientRepository.class);
    private final DefaultScopeAuthorizationRequestConverter converter =
            new DefaultScopeAuthorizationRequestConverter(codeRequests, clients);

    @Test
    void requestWithoutAScope_ofAClientThatMayHaveIt_asksForTheOwnScope() {
        registerClientWithScope(OWN_SCOPE);
        OAuth2AuthorizationCodeRequestAuthenticationToken read = codeRequest(Set.of());
        when(codeRequests.convert(httpRequest)).thenReturn(read);

        assertThat(converter.convert(httpRequest))
                .isInstanceOfSatisfying(OAuth2AuthorizationCodeRequestAuthenticationToken.class, converted -> {
                    assertThat(converted.getScopes()).containsExactly(OWN_SCOPE);
                    assertThat(converted).usingRecursiveComparison().ignoringFields("scopes").isEqualTo(read);
                });
    }

    @Test
    void requestNamingAScope_isKeptAsRead() {
        registerClientWithScope(OWN_SCOPE);

        assertKeptAsRead(codeRequest(Set.of("openid")));
    }

    @Test
    void requestWithoutAScope_ofAClientThatMayNotHaveIt_isKeptAsRead() {
        registerClientWithScope("openid");

        assertKeptAsRead(codeRequest(Set.of()));
    }

    @Test
    void requestWithoutAScope_ofAnUnknownClient_isKeptAsRead() {
        assertKeptAsRead(codeRequest(Set.of()));
    }

    @Test
    void requestThatIsNoCodeRequest_isLeftToTheNextConverter() {
        assertThat(converter.convert(httpRequest)).isNull();
    }

    private void assertKeptAsRead(Authentication read) {
        when(codeRequests.convert(httpRequest)).thenReturn(read);

        assertThat(converter.convert(httpRequest)).isSameAs(read);
    }

    private void registerClientWithScope(String scope) {
        when(clients.findByClientId("c1")).thenReturn(RegisteredClient.withId("c1")
                .clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .scope(scope)
                .build());
    }

    private static OAuth2AuthorizationCodeRequestAuthenticationToken codeRequest(Set<String> scopes) {
        return new OAuth2AuthorizationCodeRequestAuthenticationToken(
                "https://id.example.com/oauth2/authorize", "c1", new TestingAuthenticationToken("user", "pw"),
                "https://client.example.com/callback", "s", scopes, Map.of("code_challenge", "abc"));
    }
}
