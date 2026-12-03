package org.ost.restapi.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/** Answers a refusal of the bearer chain's own rules, which only a delegated pass can meet, with 403 and the {@code insufficient_scope} Bearer challenge (RFC 6750). */
public class InsufficientScopeAccessDeniedHandler implements AccessDeniedHandler {

    private static final String CHALLENGE = "Bearer realm=\"api\", error=\"insufficient_scope\"";
    private static final String BODY = "{\"message\":\"The access pass does not allow this request.\"}";

    @Override
    public void handle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull AccessDeniedException accessDeniedException)
            throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, CHALLENGE);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(BODY);
    }
}
