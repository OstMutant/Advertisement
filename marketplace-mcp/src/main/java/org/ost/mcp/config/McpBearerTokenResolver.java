package org.ost.mcp.config;

import jakarta.servlet.http.HttpServletRequest;
import lombok.NonNull;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/** Resolves a bearer value as a signed pass only when it contains a dot; an API key is base64url without one and reaches the REST API through the forwarded header unchecked here. */
public class McpBearerTokenResolver implements BearerTokenResolver {

    private final BearerTokenResolver delegate = new DefaultBearerTokenResolver();

    @Override
    public String resolve(@NonNull HttpServletRequest request) {
        String token = delegate.resolve(request);
        return token != null && token.indexOf('.') >= 0 ? token : null;
    }
}
