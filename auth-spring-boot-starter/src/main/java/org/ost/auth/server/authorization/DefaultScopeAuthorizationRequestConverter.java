package org.ost.auth.server.authorization;

import jakarta.servlet.http.HttpServletRequest;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.authentication.AuthenticationConverter;

import java.util.Optional;
import java.util.Set;

/** Reads an authorization request and gives one that names no scope the own-content scope, when its client may have it: with no scope the consent page has nothing to allow and the sign-in ends refused. */
@RequiredArgsConstructor
public class DefaultScopeAuthorizationRequestConverter implements AuthenticationConverter {

    private final AuthenticationConverter codeRequests;
    private final RegisteredClientRepository registeredClients;

    @Override
    public Authentication convert(@NonNull HttpServletRequest request) {
        return Optional.ofNullable((OAuth2AuthorizationCodeRequestAuthenticationToken) codeRequests.convert(request))
                .map(codeRequest -> needsDefault(codeRequest) ? withOwnScope(codeRequest) : codeRequest)
                .orElse(null);
    }

    private boolean needsDefault(OAuth2AuthorizationCodeRequestAuthenticationToken codeRequest) {
        return codeRequest.getScopes().isEmpty()
                && Optional.ofNullable(registeredClients.findByClientId(codeRequest.getClientId()))
                .map(RegisteredClient::getScopes)
                .filter(scopes -> scopes.contains(ClientSettingsPolicy.OWN_SCOPE))
                .isPresent();
    }

    private OAuth2AuthorizationCodeRequestAuthenticationToken withOwnScope(OAuth2AuthorizationCodeRequestAuthenticationToken codeRequest) {
        return new OAuth2AuthorizationCodeRequestAuthenticationToken(
                codeRequest.getAuthorizationUri(), codeRequest.getClientId(), (Authentication) codeRequest.getPrincipal(),
                codeRequest.getRedirectUri(), codeRequest.getState(), Set.of(ClientSettingsPolicy.OWN_SCOPE),
                codeRequest.getAdditionalParameters());
    }
}
