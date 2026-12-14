package org.ost.auth.server.token;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.resource.InvalidResourceException;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationGrantAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

import java.util.Collections;
import java.util.Optional;

/** Makes the access pass name the requested resource as its audience and the calling client as {@code client_id}; carries no role and no e-mail. */
@RequiredArgsConstructor
public class ResourceAudienceTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private static final String CLIENT_ID_CLAIM = "client_id";

    private final AllowedResources resources;

    @Override
    public void customize(@NonNull JwtEncodingContext context) {
        if (!OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
            return;
        }
        context.getClaims()
                .audience(Collections.singletonList(audience(context)))
                .claim(CLIENT_ID_CLAIM, context.getRegisteredClient().getClientId());
    }

    private String audience(JwtEncodingContext context) {
        try {
            Optional<String> original = resources.resolve(storedResource(context).orElse(null));
            Optional<String> requested = resources.resolve(tokenRequestResource(context).orElse(null));
            boolean refresh = AuthorizationGrantType.REFRESH_TOKEN.equals(context.getAuthorizationGrantType());
            Optional<String> granted = original.or(() -> refresh ? Optional.of(resources.defaultAudience()) : Optional.empty());
            requested.filter(resource -> granted.isPresent() && !granted.get().equals(resource)).ifPresent(resource -> {
                throw new InvalidResourceException("A token request may not change the resource of the authorization");
            });
            return requested.or(() -> original).orElseGet(resources::defaultAudience);
        } catch (InvalidResourceException e) {
            throw new OAuth2AuthenticationException(new OAuth2Error(AllowedResources.INVALID_TARGET, e.getMessage(), null), e);
        }
    }

    private Optional<Object> tokenRequestResource(JwtEncodingContext context) {
        return Optional.ofNullable(context.<OAuth2AuthorizationGrantAuthenticationToken>getAuthorizationGrant())
                .map(grant -> grant.getAdditionalParameters().get(AllowedResources.RESOURCE_PARAMETER));
    }

    private Optional<Object> storedResource(JwtEncodingContext context) {
        return storedAuthorizationRequest(context)
                .map(request -> request.getAdditionalParameters().get(AllowedResources.RESOURCE_PARAMETER));
    }

    private Optional<OAuth2AuthorizationRequest> storedAuthorizationRequest(JwtEncodingContext context) {
        return Optional.ofNullable(context.getAuthorization())
                .map(OAuth2Authorization::getAttributes)
                .map(attributes -> (OAuth2AuthorizationRequest) attributes.get(OAuth2AuthorizationRequest.class.getName()));
    }
}
