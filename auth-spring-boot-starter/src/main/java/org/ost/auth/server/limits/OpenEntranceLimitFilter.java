package org.ost.auth.server.limits;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.ost.auth.server.cimd.CimdClientIdUrl;
import org.ost.auth.server.config.AuthLimitProperties;
import org.ost.platform.core.FailureRateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/** Counts, per client address, the registrations and the authorize or token requests that name a URL client, and answers 429 once an address is over its limit. */
public class OpenEntranceLimitFilter extends OncePerRequestFilter {

    private static final String BODY = "{\"error\":\"rate_limited\",\"error_description\":\"Too many requests, try again later\"}";

    private final FailureRateLimiter registrations;
    private final FailureRateLimiter urlClientRequests;
    private final RequestMatcher registration;
    private final RequestMatcher authorization;
    private final RequestMatcher token;

    public OpenEntranceLimitFilter(@NonNull AuthLimitProperties limits, @NonNull AuthorizationServerSettings settings) {
        this.registrations = new FailureRateLimiter(limits.registrationsPerHour(), Duration.ofHours(1));
        this.urlClientRequests = new FailureRateLimiter(limits.urlClientRequestsPerMinute(), Duration.ofMinutes(1));
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        this.registration = paths.matcher(HttpMethod.POST, settings.getClientRegistrationEndpoint());
        this.authorization = paths.matcher(settings.getAuthorizationEndpoint());
        this.token = paths.matcher(HttpMethod.POST, settings.getTokenEndpoint());
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        try {
            if (registration.matches(request)) {
                charge(registrations, request);
            } else if (namesUrlClient(request)) {
                charge(urlClientRequests, request);
            }
        } catch (TooManyAttemptsException e) {
            e.retryAfter().ifPresent(wait -> response.setHeader("Retry-After", String.valueOf(wait.toSeconds())));
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(BODY);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean namesUrlClient(HttpServletRequest request) {
        String clientId = request.getParameter(OAuth2ParameterNames.CLIENT_ID);
        return clientId != null && CimdClientIdUrl.looksLikeUrl(clientId) && (authorization.matches(request) || token.matches(request));
    }

    private static void charge(FailureRateLimiter limiter, HttpServletRequest request) {
        limiter.checkAllowed(request.getRemoteAddr(), "Too many requests");
        limiter.recordAttempt(request.getRemoteAddr());
    }
}
