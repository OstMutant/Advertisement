package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.Test;
import org.ost.auth.server.client.PublicClientRefreshAuthenticationConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link PublicClientRefreshAuthenticationConverter}: no Spring context, no database. */
class PublicClientRefreshAuthenticationConverterTest {

    private final PublicClientRefreshAuthenticationConverter converter = new PublicClientRefreshAuthenticationConverter();

    @Test
    void convert_publicRefreshRequest_returnsNoneMethodTokenWithoutClientId() {
        MockHttpServletRequest request = refreshRequest();
        request.addParameter("client_id", "c1");

        assertThat(converter.convert(request)).isInstanceOfSatisfying(OAuth2ClientAuthenticationToken.class, token -> {
            assertThat(token.getPrincipal()).isEqualTo("c1");
            assertThat(token.getClientAuthenticationMethod()).isEqualTo(ClientAuthenticationMethod.NONE);
            assertThat(token.getAdditionalParameters())
                    .containsEntry("grant_type", "refresh_token")
                    .containsEntry("refresh_token", "abc")
                    .doesNotContainKey("client_id");
        });
    }

    @Test
    void convert_refreshRequestWithBasicAuthorizationHeader_returnsNull() {
        MockHttpServletRequest request = refreshRequest();
        request.addParameter("client_id", "c1");
        request.addHeader("Authorization", "Basic Yzpz");

        assertThat(converter.convert(request)).isNull();
    }

    @Test
    void convert_refreshRequestWithClientSecret_returnsNull() {
        MockHttpServletRequest request = refreshRequest();
        request.addParameter("client_id", "c1");
        request.addParameter("client_secret", "s");

        assertThat(converter.convert(request)).isNull();
    }

    @Test
    void convert_authorizationCodeGrant_returnsNull() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/oauth2/token");
        request.addParameter("grant_type", "authorization_code");
        request.addParameter("client_id", "c1");

        assertThat(converter.convert(request)).isNull();
    }

    @Test
    void convert_refreshRequestWithoutClientId_throwsInvalidRequest() {
        MockHttpServletRequest request = refreshRequest();

        assertThatThrownBy(() -> converter.convert(request))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_request"));
    }

    @Test
    void convert_refreshRequestWithBlankClientId_throwsInvalidRequest() {
        MockHttpServletRequest request = refreshRequest();
        request.addParameter("client_id", "  ");

        assertThatThrownBy(() -> converter.convert(request))
                .isInstanceOfSatisfying(OAuth2AuthenticationException.class,
                        e -> assertThat(e.getError().getErrorCode()).isEqualTo("invalid_request"));
    }

    private static MockHttpServletRequest refreshRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/oauth2/token");
        request.addParameter("grant_type", "refresh_token");
        request.addParameter("refresh_token", "abc");
        return request;
    }
}
