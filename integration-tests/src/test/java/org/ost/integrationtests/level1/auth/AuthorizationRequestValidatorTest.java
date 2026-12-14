package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.authorization.AuthorizationRequestValidator;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link AuthorizationRequestValidator}: no Spring context, no database. */
class AuthorizationRequestValidatorTest {

    private static final String INVALID_TARGET = "invalid_target";

    private final AuthorizationRequestValidator validator =
            new AuthorizationRequestValidator(new AllowedResources(AuthServerTestFixtures.properties()));

    @Test
    void withoutResource_isAccepted() {
        OAuth2AuthorizationCodeRequestAuthenticationContext context = context(Map.of());

        assertThatCode(() -> validator.accept(context)).doesNotThrowAnyException();
    }

    @Test
    void allowedResource_isAccepted() {
        OAuth2AuthorizationCodeRequestAuthenticationContext context =
                context(Map.of(AllowedResources.RESOURCE_PARAMETER, "https://id.example.com/api"));

        assertThatCode(() -> validator.accept(context)).doesNotThrowAnyException();
    }

    @Test
    void foreignResource_isRejectedWithInvalidTarget() {
        OAuth2AuthorizationCodeRequestAuthenticationContext context =
                context(Map.of(AllowedResources.RESOURCE_PARAMETER, "https://evil.example.com/api"));

        assertThatThrownBy(() -> validator.accept(context))
                .isInstanceOfSatisfying(OAuth2AuthorizationCodeRequestAuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo(INVALID_TARGET));
    }

    @Test
    void multipleResources_areRejectedWithInvalidTarget() {
        OAuth2AuthorizationCodeRequestAuthenticationContext context = context(Map.of(
                AllowedResources.RESOURCE_PARAMETER,
                new String[]{"https://id.example.com/api", "https://id.example.com/mcp"}));

        assertThatThrownBy(() -> validator.accept(context))
                .isInstanceOfSatisfying(OAuth2AuthorizationCodeRequestAuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo(INVALID_TARGET));
    }

    private static OAuth2AuthorizationCodeRequestAuthenticationContext context(Map<String, Object> additionalParameters) {
        OAuth2AuthorizationCodeRequestAuthenticationToken token = new OAuth2AuthorizationCodeRequestAuthenticationToken(
                "https://id.example.com/oauth2/authorize", "c1", new TestingAuthenticationToken("user", "pw"),
                "https://client.example.com/callback", "s", Set.of("marketplace.own"), new HashMap<>(additionalParameters));
        return OAuth2AuthorizationCodeRequestAuthenticationContext.with(token).registeredClient(client()).build();
    }

    private static RegisteredClient client() {
        return RegisteredClient.withId("c1")
                .clientId("c1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .scope("marketplace.own")
                .build();
    }
}
