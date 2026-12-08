package org.ost.marketplace.ui.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.model.SupportedLocales;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** Picks the language of the login and consent pages (saved request's ui_locales, then lang, then Accept-Language, then the platform default) and leaves every other path to the plain Accept-Language resolution. */
public class AuthPageLocaleResolver implements LocaleResolver {

    private static final List<String> PAGES = List.of(AuthServerAddresses.LOGIN_PAGE, AuthServerAddresses.CONSENT_PAGE);
    private static final String UI_LOCALES = "ui_locales";
    private static final String LANG = "lang";

    private final HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
    private final AcceptHeaderLocaleResolver others = new AcceptHeaderLocaleResolver();

    public AuthPageLocaleResolver() {
        others.setDefaultLocale(SupportedLocales.DEFAULT);
    }

    @Override
    public @NonNull Locale resolveLocale(@NonNull HttpServletRequest request) {
        if (!isAuthPage(request)) {
            return others.resolveLocale(request);
        }
        return Stream.of(savedUiLocales(request), langParameter(request), acceptLanguage(request))
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(SupportedLocales.DEFAULT);
    }

    @Override
    public void setLocale(@NonNull HttpServletRequest request, HttpServletResponse response, Locale locale) {
        throw new UnsupportedOperationException("The language of the sign-in pages follows the request");
    }

    private static boolean isAuthPage(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return PAGES.contains(path);
    }

    private Optional<Locale> savedUiLocales(HttpServletRequest request) {
        return Optional.ofNullable(requestCache.getRequest(request, null))
                .map(saved -> saved.getParameterValues(UI_LOCALES))
                .flatMap(values -> Arrays.stream(values).flatMap(value -> Arrays.stream(value.split("\\s+"))).map(AuthPageLocaleResolver::supported)
                        .flatMap(Optional::stream).findFirst());
    }

    private static Optional<Locale> langParameter(HttpServletRequest request) {
        return Optional.ofNullable(request.getParameter(LANG)).flatMap(AuthPageLocaleResolver::supported);
    }

    private static Optional<Locale> acceptLanguage(HttpServletRequest request) {
        if (request.getHeader("Accept-Language") == null) {
            return Optional.empty();
        }
        return Collections.list(request.getLocales()).stream()
                .map(locale -> supported(locale.toLanguageTag()))
                .flatMap(Optional::stream)
                .findFirst();
    }

    private static Optional<Locale> supported(String languageTag) {
        Locale parsed = Locale.forLanguageTag(languageTag);
        return SupportedLocales.isSupported(parsed) ? Optional.of(Locale.of(parsed.getLanguage())) : Optional.empty();
    }
}
