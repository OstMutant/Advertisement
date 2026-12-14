package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.token.ResourceAudienceTokenCustomizer;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link ResourceAudienceTokenCustomizer}: no Spring context, no database. */
class ResourceAudienceTokenCustomizerTest {

    private static final String API = "https://id.example.com/api";
    private static final String MCP = "https://id.example.com/mcp";
    private static final String EVIL = "https://evil.example.com/api";

    private final ResourceAudienceTokenCustomizer customizer =
            new ResourceAudienceTokenCustomizer(new AllowedResources(AuthServerTestFixtures.properties()));

    @Test
    void noAuthorizationAndNoGrant_audiencesDefaultToMcp() {
        JwtEncodingContext context = accessTokenContext(null, null);

        customizer.customize(context);

        Object clientId = claims(context).getClaim("client_id");
        assertThat(claims(context).getAudience()).containsExactly(MCP);
        assertThat(clientId).isEqualTo("c1");
    }

    @Test
    void storedAuthorizationRequestResource_setsAudience() {
        OAuth2Authorization authorization = authorization(Map.of(AllowedResources.RESOURCE_PARAMETER, API));
        JwtEncodingContext context = accessTokenContext(authorization, null);

        customizer.customize(context);

        assertThat(claims(context).getAudience()).containsExactly(API);
    }

    @Test
    void tokenRequestResource_equalToTheAuthorizedOne_isAccepted() {
        OAuth2Authorization authorization = authorization(Map.of(AllowedResources.RESOURCE_PARAMETER, API));
        OAuth2AuthorizationCodeAuthenticationToken grant = grant(Map.of(AllowedResources.RESOURCE_PARAMETER, API));
        JwtEncodingContext context = accessTokenContext(authorization, grant);

        customizer.customize(context);

        assertThat(claims(context).getAudience()).containsExactly(API);
    }

    @Test
    void tokenRequestResource_differentFromTheAuthorizedOne_isRejectedWithInvalidTarget() {
        OAuth2Authorization authorization = authorization(Map.of(AllowedResources.RESOURCE_PARAMETER, API));
        OAuth2AuthorizationCodeAuthenticationToken grant = grant(Map.of(AllowedResources.RESOURCE_PARAMETER, MCP));
        JwtEncodingContext context = accessTokenContext(authorization, grant);

        assertThatThrownBy(() -> customizer.customize(context))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_target"));
    }

    @Test
    void tokenRequestResource_withNoResourceAtAuthorization_setsAudience() {
        OAuth2AuthorizationCodeAuthenticationToken grant = grant(Map.of(AllowedResources.RESOURCE_PARAMETER, API));
        JwtEncodingContext context = accessTokenContext(null, grant);

        customizer.customize(context);

        assertThat(claims(context).getAudience()).containsExactly(API);
    }

    @Test
    void foreignStoredResource_isRejectedWithInvalidTarget() {
        OAuth2Authorization authorization = authorization(Map.of(AllowedResources.RESOURCE_PARAMETER, EVIL));
        JwtEncodingContext context = accessTokenContext(authorization, null);

        assertThatThrownBy(() -> customizer.customize(context))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_target"));
    }

    @Test
    void nonAccessTokenType_addsNoAudienceOrClientId() {
        JwtEncodingContext context = JwtEncodingContext.with(
                        JwsHeader.with(SignatureAlgorithm.RS256), JwtClaimsSet.builder().claim("sub", "subject-1"))
                .registeredClient(client())
                .tokenType(new OAuth2TokenType("id_token"))
                .build();

        customizer.customize(context);

        Object clientId = claims(context).getClaim("client_id");
        assertThat(claims(context).getAudience()).isNull();
        assertThat(clientId).isNull();
    }

    private static JwtEncodingContext accessTokenContext(OAuth2Authorization authorization,
                                                         OAuth2AuthorizationCodeAuthenticationToken grant) {
        JwtEncodingContext.Builder builder = JwtEncodingContext.with(
                        JwsHeader.with(SignatureAlgorithm.RS256), JwtClaimsSet.builder().claim("sub", "subject-1"))
                .registeredClient(client())
                .tokenType(OAuth2TokenType.ACCESS_TOKEN);
        if (authorization != null) {
            builder.authorization(authorization);
        }
        if (grant != null) {
            builder.authorizationGrant(grant);
        }
        return builder.build();
    }

    private static JwtClaimsSet claims(JwtEncodingContext context) {
        return context.getClaims().build();
    }

    private static OAuth2Authorization authorization(Map<String, Object> additionalParameters) {
        OAuth2AuthorizationRequest request = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://id.example.com/oauth2/authorize")
                .clientId("c1")
                .redirectUri("https://client.example.com/callback")
                .additionalParameters(additionalParameters)
                .build();
        return OAuth2Authorization.withRegisteredClient(client())
                .principalName("subject-1")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .attribute(OAuth2AuthorizationRequest.class.getName(), request)
                .build();
    }

    private static OAuth2AuthorizationCodeAuthenticationToken grant(Map<String, Object> additionalParameters) {
        OAuth2ClientAuthenticationToken clientPrincipal =
                new OAuth2ClientAuthenticationToken(client(), ClientAuthenticationMethod.NONE, null);
        return new OAuth2AuthorizationCodeAuthenticationToken(
                "code", clientPrincipal, "https://client.example.com/callback", additionalParameters);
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
