package org.ost.marketplace.ui.auth;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.ost.platform.core.model.SupportedLocales;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.savedrequest.DefaultSavedRequest;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the language order of the sign-in pages, the refused page included, and that other paths keep the plain Accept-Language behaviour. */
class AuthPageLocaleResolverTest {

    private final AuthPageLocaleResolver resolver = new AuthPageLocaleResolver();

    @Test
    void savedRequestUiLocalesWinOverEverything() {
        MockHttpServletRequest request = request("/login");
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest original = request("/oauth2/authorize");
        original.setParameter("ui_locales", "de uk");
        session.setAttribute("SPRING_SECURITY_SAVED_REQUEST", new DefaultSavedRequest(original, null));
        request.setSession(session);
        request.setParameter("lang", "en");
        request.addHeader("Accept-Language", "en");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("uk"));
    }

    @Test
    void langParameterComesBeforeAcceptLanguage() {
        MockHttpServletRequest request = request("/login");
        request.setParameter("lang", "uk");
        request.addHeader("Accept-Language", "en");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("uk"));
    }

    @Test
    void acceptLanguageComesBeforeEnglishDefault() {
        MockHttpServletRequest request = request("/oauth2/consent");
        request.addHeader("Accept-Language", "fr, uk;q=0.5");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("uk"));
    }

    @Test
    void englishWhenNothingSupportedIsAsked() {
        MockHttpServletRequest request = request("/login");
        request.setParameter("lang", "de");
        request.addHeader("Accept-Language", "fr");

        assertThat(resolver.resolveLocale(request)).isEqualTo(SupportedLocales.DEFAULT);
    }

    @Test
    void everyPlatformLanguageIsAcceptedAsLangParameter() {
        for (String tag : new String[] {SupportedLocales.ENGLISH_TAG, SupportedLocales.UKRAINIAN_TAG}) {
            MockHttpServletRequest request = request("/login");
            request.setParameter("lang", tag);

            assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of(tag));
        }
    }

    @Test
    void otherPathsIgnoreTheLangParameter() {
        MockHttpServletRequest request = request("/api/anything");
        request.setParameter("lang", "uk");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void languagesOfTheRequestBeingAnsweredWinOnTheConsentPage() {
        MockHttpServletRequest request = request("/oauth2/consent");
        request.setAttribute(AuthPageLocaleResolver.REQUESTED_LANGUAGES, "de uk");
        request.setParameter("lang", "en");
        request.addHeader("Accept-Language", "en");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("uk"));
    }

    @Test
    void refusedAuthorizeRequestKeepsItsOwnUiLocales() {
        MockHttpServletRequest request = request("/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/oauth2/authorize");
        request.setParameter("ui_locales", "uk");
        request.addHeader("Accept-Language", "en");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.of("uk"));
    }

    @Test
    void errorOfAnotherAddressIgnoresUiLocales() {
        MockHttpServletRequest request = request("/error");
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, "/api/anything");
        request.setParameter("ui_locales", "uk");

        assertThat(resolver.resolveLocale(request)).isEqualTo(Locale.ENGLISH);
    }

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        return request;
    }
}
