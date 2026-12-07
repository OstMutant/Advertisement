package org.ost.marketplace.ui.auth;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.ModelAndView;

import java.util.Map;
import java.util.Optional;

/** Answers a sign-in request the server cannot send back to its client with the refused-sign-in page instead of the generic error page. */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "marketplace.auth.server", name = "enabled", havingValue = "true")
public class RefusedSignInViewResolver implements ErrorViewResolver {

    private static final String VIEW = "auth/refused";
    private static final String AUTHORIZE_PATH = "/oauth2/authorize";

    @Override
    public ModelAndView resolveErrorView(@NonNull HttpServletRequest request, @NonNull HttpStatus status,
                                         @NonNull Map<String, Object> model) {
        if (status != HttpStatus.BAD_REQUEST) {
            return null;
        }
        return Optional.ofNullable((String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI))
                .filter(uri -> uri.endsWith(AUTHORIZE_PATH))
                .map(uri -> {
                    log.warn("Sign-in request refused: {} (client_id {})",
                            request.getAttribute(RequestDispatcher.ERROR_MESSAGE), request.getParameter("client_id"));
                    return new ModelAndView(VIEW, HttpStatus.BAD_REQUEST);
                })
                .orElse(null);
    }
}
