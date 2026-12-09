package org.ost.auth.server.limits;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.ost.auth.server.config.AuthLimitProperties;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/** Counts the registrations per client address and answers 429 once an address is over this or any other limit met further down the chain. */
public class OpenEntranceLimitFilter extends OncePerRequestFilter {

    private static final String BODY = "{\"error\":\"rate_limited\",\"error_description\":\"Too many requests, try again later\"}";

    private final RateLimiter registrations;
    private final RequestMatcher registration;

    public OpenEntranceLimitFilter(@NonNull AuthLimitProperties limits, @NonNull AuthorizationServerSettings settings,
                                   @NonNull ComponentFactory<CounterPort> counterPorts) {
        this.registrations = RateLimiter.of(new RateLimitDefinition("client-registrations", limits.registrationsPerHour(), Duration.ofHours(1)), counterPorts);
        this.registration = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, settings.getClientRegistrationEndpoint());
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        try {
            if (registration.matches(request)) {
                registrations.checkAllowed(request.getRemoteAddr(), "Too many requests");
                registrations.recordAttempt(request.getRemoteAddr());
            }
            chain.doFilter(request, response);
        } catch (TooManyAttemptsException e) {
            e.retryAfter().ifPresent(wait -> response.setHeader("Retry-After", String.valueOf(wait.toSeconds())));
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(BODY);
        }
    }
}
