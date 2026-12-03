package org.ost.restapi.config;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ApiKeyManagementService;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;

import java.util.List;

/** Resolves a bearer API key into a {@code Long} user-id principal; an unknown or revoked key fails the request. */
@RequiredArgsConstructor
public class ApiKeyAuthenticationProvider implements AuthenticationProvider {

    private final ApiKeyManagementService apiKeyManagementService;

    @Override
    public Authentication authenticate(@NonNull Authentication authentication) {
        return apiKeyManagementService.resolveActorId(String.valueOf(authentication.getCredentials()))
                .map(actorId -> new PreAuthenticatedAuthenticationToken(actorId, null, List.of()))
                .orElseThrow(() -> new InvalidBearerTokenException("Unknown API key"));
    }

    @Override
    public boolean supports(@NonNull Class<?> authentication) {
        return BearerTokenAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
