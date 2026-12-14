package org.ost.auth.server.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.cimd.CimdClientIdUrl;
import org.ost.platform.auth.dto.SignInClientDto;
import org.ost.platform.core.AuthServerParameters;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;

/** Describes the client of a pending authorization from that authorization's own redirect address, never from the client's registered list when the request named one. */
@RequiredArgsConstructor
public class SignInClientService {

    private static final OAuth2TokenType CONSENT_STATE = new OAuth2TokenType(OAuth2ParameterNames.STATE);

    @NonNull private final RegisteredClientRepository clients;
    @NonNull private final OAuth2AuthorizationService authorizations;

    public Optional<SignInClientDto> describe(@NonNull String clientId, @NonNull String state, @NonNull String principalName) {
        return pendingAuthorization(state, principalName)
                .flatMap(authorization -> clientOf(authorization, clientId)
                        .flatMap(client -> redirectUriOf(authorization, client)
                                .flatMap(SignInClientService::targetOf)
                                .map(target -> new SignInClientDto(nameOf(client), target, idHostOf(client), uiLocalesOf(authorization)))));
    }

    private Optional<OAuth2Authorization> pendingAuthorization(String state, String principalName) {
        return Optional.ofNullable(authorizations.findByToken(state, CONSENT_STATE))
                .filter(authorization -> authorization.getPrincipalName().equals(principalName));
    }

    // Read by the stored id, never by the id from the address, so this page cannot make the server fetch anything.
    private Optional<RegisteredClient> clientOf(OAuth2Authorization authorization, String clientId) {
        return Optional.ofNullable(clients.findById(authorization.getRegisteredClientId()))
                .filter(client -> client.getClientId().equals(clientId));
    }

    /** The address the code will be sent to: the one the request named, else the client's only registered one. */
    private static Optional<String> redirectUriOf(OAuth2Authorization authorization, RegisteredClient client) {
        OAuth2AuthorizationRequest request = authorization.getAttribute(OAuth2AuthorizationRequest.class.getName());
        if (request == null) {
            return Optional.empty();
        }
        if (StringUtils.hasText(request.getRedirectUri())) {
            return Optional.of(request.getRedirectUri());
        }
        return client.getRedirectUris().size() == 1 ? client.getRedirectUris().stream().findFirst() : Optional.empty();
    }

    /** The host of a web address; for any other scheme only the scheme, because the host of an app address says nothing about who receives it. */
    private static Optional<String> targetOf(String redirectUri) {
        URI address = URI.create(redirectUri);
        String scheme = address.getScheme();
        if ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme)) {
            return Optional.ofNullable(address.getHost());
        }
        return Optional.ofNullable(scheme).map(name -> name + ":");
    }

    private static String uiLocalesOf(OAuth2Authorization authorization) {
        OAuth2AuthorizationRequest request = authorization.getAttribute(OAuth2AuthorizationRequest.class.getName());
        return Objects.toString(request.getAdditionalParameters().get(AuthServerParameters.UI_LOCALES), null);
    }

    private static String nameOf(RegisteredClient client) {
        return StringUtils.hasText(client.getClientName()) ? client.getClientName() : client.getClientId();
    }

    private static String idHostOf(RegisteredClient client) {
        return CimdClientIdUrl.looksLikeUrl(client.getClientId()) ? URI.create(client.getClientId()).getHost() : null;
    }
}
