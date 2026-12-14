package org.ost.marketplace.config.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests that the language tag reaches the sign-in server only when well formed and that only a local path survives as the return target. */
class SiteAuthorizationRequestResolverTest {

    private SiteAuthorizationRequestResolver resolver;

    @BeforeEach
    void createResolver() {
        ClientRegistration site = ClientRegistration.withRegistrationId("site")
                .clientId("marketplace-site")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://shop.example.com/login/oauth2/code/site")
                .scope("openid")
                .authorizationUri("https://shop.example.com/oauth2/authorize")
                .tokenUri("http://localhost:8080/oauth2/token")
                .build();
        resolver = new SiteAuthorizationRequestResolver(new InMemoryClientRegistrationRepository(site));
    }

    private static MockHttpServletRequest entry() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/oauth2/authorization/site");
        request.setServletPath("/oauth2/authorization/site");
        return request;
    }

    private String targetAfter(String continueValue) throws IOException {
        MockHttpServletRequest request = entry();
        if (continueValue != null) {
            request.setParameter("continue", continueValue);
        }
        assertThat(resolver.resolve(request)).isNotNull();
        return redirectTarget(request);
    }

    private String redirectTarget(MockHttpServletRequest request) throws IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        resolver.onAuthenticationSuccess(request, response, new TestingAuthenticationToken("1", "n"));
        return response.getRedirectedUrl();
    }

    @Test
    void wellFormedLanguageTagIsCopiedIntoTheAuthorizationRequest() {
        MockHttpServletRequest request = entry();
        request.setParameter("ui_locales", "uk");

        OAuth2AuthorizationRequest resolved = resolver.resolve(request);

        assertThat(resolved.getAdditionalParameters()).containsEntry("ui_locales", "uk");
        assertThat(resolved.getAuthorizationRequestUri()).contains("ui_locales=uk");
    }

    @ParameterizedTest
    @ValueSource(strings = {"uk en", "uk;evil", "<script>", "", "abcdefghijklmnopqrstuvwxyz0123456789abcd"})
    void malformedLanguageTagIsDropped(String tag) {
        MockHttpServletRequest request = entry();
        request.setParameter("ui_locales", tag);

        OAuth2AuthorizationRequest resolved = resolver.resolve(request);

        assertThat(resolved.getAdditionalParameters()).doesNotContainKey("ui_locales");
    }

    @Test
    void requestOutsideTheEntryResolvesToNothingAndStoresNoTarget() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/providers");
        request.setServletPath("/providers");
        request.setParameter("continue", "/ads/5");

        assertThat(resolver.resolve(request)).isNull();
        assertThat(redirectTarget(request)).isEqualTo("/");
    }

    @Test
    void localPathWithQueryIsKeptAndTheSuccessHandlerRedirectsToItOnce() throws IOException {
        MockHttpServletRequest request = entry();
        request.setParameter("continue", "/ads/5?x=1");
        resolver.resolve(request);

        assertThat(redirectTarget(request)).isEqualTo("/ads/5?x=1");
        assertThat(redirectTarget(request)).isEqualTo("/");
    }

    @Test
    void successWithoutAStoredTargetGoesHome() throws IOException {
        assertThat(redirectTarget(entry())).isEqualTo("/");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example/", "//evil.example", "/\\evil", "/ok\r\nSet-Cookie: x=1", "/ok\nx", "", "ads/5", "javascript:alert(1)"})
    void anythingButALocalPathBecomesHome(String candidate) throws IOException {
        assertThat(targetAfter(candidate)).isEqualTo("/");
    }

    @Test
    void overlongTargetBecomesHome() throws IOException {
        assertThat(targetAfter("/" + "a".repeat(2000))).isEqualTo("/");
    }

    @Test
    void missingTargetBecomesHome() throws IOException {
        assertThat(targetAfter(null)).isEqualTo("/");
    }
}
