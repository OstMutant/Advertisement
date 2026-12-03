package org.ost.restapi.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.AuthenticationEntryPointFailureHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.io.IOException;

/** Sends a refused bearer value to the entry point; when the value could not be checked at all (the signing keys cannot be fetched) answers 503. */
@Slf4j
public class BearerAuthenticationFailureHandler implements AuthenticationFailureHandler {

    private static final String UNAVAILABLE_BODY = "{\"message\":\"Authentication is temporarily unavailable.\"}";

    private final AuthenticationFailureHandler refusal;

    public BearerAuthenticationFailureHandler(@NonNull AuthenticationEntryPoint entryPoint) {
        this.refusal = new AuthenticationEntryPointFailureHandler(entryPoint);
    }

    @Override
    public void onAuthenticationFailure(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                        @NonNull AuthenticationException exception) throws IOException, ServletException {
        try {
            // The library handler rethrows a service failure instead of calling the entry point.
            refusal.onAuthenticationFailure(request, response, exception);
        } catch (AuthenticationServiceException failure) {
            log.warn("A bearer value could not be checked: {}", failure.getMessage());
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(UNAVAILABLE_BODY);
        }
    }
}
