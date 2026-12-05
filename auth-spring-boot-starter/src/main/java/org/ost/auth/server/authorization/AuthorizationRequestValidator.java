package org.ost.auth.server.authorization;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.resource.InvalidResourceException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;

import java.util.function.Consumer;

/** Refuses an authorization request whose {@code resource} is not one this server issues passes for. */
@RequiredArgsConstructor
public class AuthorizationRequestValidator implements Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> {

    private static final String ERROR_URI = "https://datatracker.ietf.org/doc/html/rfc8707#section-2";

    private final AllowedResources resources;

    @Override
    public void accept(@NonNull OAuth2AuthorizationCodeRequestAuthenticationContext context) {
        OAuth2AuthorizationCodeRequestAuthenticationToken authentication = context.getAuthentication();
        try {
            resources.resolve(authentication.getAdditionalParameters().get(AllowedResources.RESOURCE_PARAMETER));
        } catch (InvalidResourceException e) {
            OAuth2Error error = new OAuth2Error(AllowedResources.INVALID_TARGET, e.getMessage(), ERROR_URI);
            throw new OAuth2AuthorizationCodeRequestAuthenticationException(error, e, authentication);
        }
    }
}
