package org.ost.marketplace.ui.auth;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.AuthServerAddresses;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Answers a sign-in request the server cannot send back to its client with the refused-sign-in page instead of the generic error page. */
@Slf4j
@Component
@ConditionalOnSignInPages
public class RefusedSignInViewResolver implements ErrorViewResolver {

    private static final String VIEW = "auth/refused";
    private static final int LOGGED_CLIENT_ID_LENGTH = 200;
    private static final Pattern UNPRINTABLE = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]");

    @Override
    public ModelAndView resolveErrorView(@NonNull HttpServletRequest request, @NonNull HttpStatus status,
                                         @NonNull Map<String, Object> model) {
        if (status != HttpStatus.BAD_REQUEST || !isOfAuthorizeRequest(request)) {
            return null;
        }
        log.warn("Sign-in request refused: {} (client_id {})",
                request.getAttribute(RequestDispatcher.ERROR_MESSAGE), forLog(request.getParameter("client_id")));
        return new ModelAndView(VIEW, HttpStatus.BAD_REQUEST);
    }

    // Whether the request is the error dispatch of the authorization endpoint.
    static boolean isOfAuthorizeRequest(@NonNull HttpServletRequest request) {
        return Optional.ofNullable((String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI))
                .filter(uri -> uri.endsWith(AuthServerAddresses.AUTHORIZE))
                .isPresent();
    }

    // Replaces unprintable characters with underscores and cuts the value to LOGGED_CLIENT_ID_LENGTH.
    private static String forLog(String clientId) {
        return Optional.ofNullable(clientId)
                .map(id -> UNPRINTABLE.matcher(id).replaceAll("_"))
                .map(id -> id.substring(0, Math.min(id.length(), LOGGED_CLIENT_ID_LENGTH)))
                .orElse(null);
    }
}
