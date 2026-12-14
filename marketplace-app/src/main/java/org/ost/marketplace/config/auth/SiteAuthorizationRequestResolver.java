package org.ost.marketplace.config.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.ost.platform.core.AuthServerParameters;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;
import java.util.regex.Pattern;

/** Carries the page language to the sign-in server as ui_locales and keeps the validated local return path in the session, which the success handler then redirects to. */
public class SiteAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver, AuthenticationSuccessHandler {

    private static final String AUTHORIZATION_BASE_URI = "/oauth2/authorization";
    private static final String CONTINUE = "continue";
    private static final String TARGET_ATTRIBUTE = SiteAuthorizationRequestResolver.class.getName() + ".TARGET";
    private static final String HOME = "/";
    private static final int MAX_TARGET_LENGTH = 2000;
    private static final Pattern LANGUAGE_TAG = Pattern.compile("[A-Za-z0-9-]{1,35}");

    private final OAuth2AuthorizationRequestResolver delegate;

    public SiteAuthorizationRequestResolver(@NonNull ClientRegistrationRepository registrations) {
        this.delegate = new DefaultOAuth2AuthorizationRequestResolver(registrations, AUTHORIZATION_BASE_URI);
    }

    @Override
    public OAuth2AuthorizationRequest resolve(@NonNull HttpServletRequest request) {
        return customize(request, delegate.resolve(request));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(@NonNull HttpServletRequest request, String clientRegistrationId) {
        return customize(request, delegate.resolve(request, clientRegistrationId));
    }

    /** Redirects to the stored return path, or home when none is stored, and forgets the path. */
    @Override
    public void onAuthenticationSuccess(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                        @NonNull Authentication authentication) throws IOException {
        String target = HOME;
        var session = request.getSession(false);
        if (session != null) {
            Object stored = session.getAttribute(TARGET_ATTRIBUTE);
            session.removeAttribute(TARGET_ATTRIBUTE);
            if (stored instanceof String path) {
                target = path;
            }
        }
        response.sendRedirect(request.getContextPath() + target);
    }

    private OAuth2AuthorizationRequest customize(HttpServletRequest request, OAuth2AuthorizationRequest resolved) {
        if (resolved == null) {
            return null;
        }
        request.getSession().setAttribute(TARGET_ATTRIBUTE, localTarget(request.getParameter(CONTINUE)));
        String languageTag = request.getParameter(AuthServerParameters.UI_LOCALES);
        if (languageTag == null || !LANGUAGE_TAG.matcher(languageTag).matches()) {
            return resolved;
        }
        return OAuth2AuthorizationRequest.from(resolved)
                .additionalParameters(parameters -> parameters.put(AuthServerParameters.UI_LOCALES, languageTag))
                .build();
    }

    private static String localTarget(String candidate) {
        boolean local = candidate != null
                && candidate.length() <= MAX_TARGET_LENGTH
                && candidate.startsWith(HOME)
                && !candidate.startsWith("//")
                && candidate.indexOf('\\') < 0
                && candidate.chars().noneMatch(Character::isISOControl);
        return local ? candidate : HOME;
    }
}
