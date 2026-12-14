package org.ost.restapi.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.LoginAttemptLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.web.authentication.www.BasicAuthenticationConverter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/** Puts the shared sign-in limit in front of HTTP Basic on the key-issuance endpoint: a client address and email over it get 429 before the credentials are checked. */
@RequiredArgsConstructor
public class BasicLoginRateLimitFilter extends OncePerRequestFilter {

    @NonNull private final LoginAttemptLimiter limiter;
    private final BasicAuthenticationConverter basicHeader = new BasicAuthenticationConverter();

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        Optional<String> key = attemptKey(request);
        if (key.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            limiter.acquire(key.get());
        } catch (TooManyAttemptsException ex) {
            TooManyRequestsResponse.write(response, ex);
            return;
        }
        filterChain.doFilter(request, response);
        // Any answer below 500 other than 401 means the password was accepted.
        int status = response.getStatus();
        if (status != HttpServletResponse.SC_UNAUTHORIZED && status < HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
            limiter.clear(key.get());
        }
    }

    // Spring's own converter reads the header, so every form the password check accepts is counted.
    private Optional<String> attemptKey(HttpServletRequest request) {
        try {
            return Optional.ofNullable(basicHeader.convert(request))
                    .map(login -> limiter.key(request.getRemoteAddr(), login.getName()));
        } catch (BadCredentialsException | IllegalArgumentException _) {
            return Optional.empty();
        }
    }
}
