package org.ost.mcp.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;

/** The one place that answers 401 on {@code /mcp}: Spring's Bearer challenge naming the {@code resource_metadata} document, with the {@code scope} a client should ask the sign-in server for appended. */
public class McpChallengeEntryPoint implements AuthenticationEntryPoint {

    static final String OWN_SCOPE = "marketplace.own";

    private final BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();

    public McpChallengeEntryPoint(@NonNull String resourceMetadataUri) {
        bearer.setResourceMetadataParameterResolver(request -> resourceMetadataUri);
    }

    /** Writes the Bearer challenge for the given failure and appends the scope parameter to its header. */
    @Override
    public void commence(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                         @NonNull AuthenticationException failure) {
        bearer.commence(request, response, failure);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE,
                response.getHeader(HttpHeaders.WWW_AUTHENTICATE) + ", scope=\"" + OWN_SCOPE + "\"");
    }
}
