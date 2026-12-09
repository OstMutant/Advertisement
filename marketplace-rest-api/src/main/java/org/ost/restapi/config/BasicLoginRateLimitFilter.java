package org.ost.restapi.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.ost.orchestrator.services.RateLimiterFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

/** Blocks the key-issuance endpoint after {@value MAX_FAILURES} failed HTTP Basic logins within {@value WINDOW_MINUTES} minutes for the same client address and email. */
public class BasicLoginRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_FAILURES = 5;
    private static final int WINDOW_MINUTES = 15;
    private static final String BASIC_PREFIX = "Basic ";
    private static final String BLOCKED_MESSAGE = "Too many failed login attempts, try again later";

    private static final RateLimitDefinition FAILURES = new RateLimitDefinition("basic-failures", MAX_FAILURES, Duration.ofMinutes(WINDOW_MINUTES));

    private final RateLimiter limiter;

    public BasicLoginRateLimitFilter(@NonNull RateLimiterFactory rateLimiters) {
        this.limiter = rateLimiters.create(FAILURES);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        Optional<String> email = basicEmail(request);
        if (email.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }
        String key = request.getRemoteAddr() + "|" + email.get();
        try {
            limiter.checkAllowed(key, BLOCKED_MESSAGE);
        } catch (TooManyAttemptsException ex) {
            TooManyRequestsResponse.write(response, ex);
            return;
        }
        filterChain.doFilter(request, response);
        int status = response.getStatus();
        if (status == HttpServletResponse.SC_UNAUTHORIZED) {
            limiter.recordFailure(key);
        } else if (status < HttpServletResponse.SC_MULTIPLE_CHOICES) {
            limiter.clear(key);
        }
    }

    private static Optional<String> basicEmail(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BASIC_PREFIX, 0, BASIC_PREFIX.length())) {
            return Optional.empty();
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(header.substring(BASIC_PREFIX.length()).trim()), StandardCharsets.UTF_8);
            int colon = decoded.indexOf(':');
            if (colon <= 0) {
                return Optional.empty();
            }
            String email = new EmailAddress(decoded.substring(0, colon)).value();
            return Optional.of(email.length() > SignUpDto.EMAIL_MAX_LENGTH ? email.substring(0, SignUpDto.EMAIL_MAX_LENGTH) : email);
        } catch (IllegalArgumentException _) {
            return Optional.empty();
        }
    }
}
