package org.ost.auth.server.client;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.platform.core.AuthServerScopes;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

import java.util.Set;

/** Turns every self-registered client into a public client with PKCE, consent, the one marketplace scope and the configured token lifetimes. */
@RequiredArgsConstructor
public class ClientSettingsPolicy {

    public static final String INVALID_CLIENT_METADATA = "invalid_client_metadata";

    private static final Set<AuthorizationGrantType> GRANT_TYPES =
            Set.of(AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN);

    private final AuthServerProperties properties;

    /** Returns the client restated under the policy, or fails with {@code invalid_client_metadata} when it has no redirect URIs or one holding a comma, or asks for more grant types or scopes than the policy grants. */
    public RegisteredClient apply(@NonNull RegisteredClient client) {
        if (client.getRedirectUris().isEmpty()) {
            throw invalid("redirect_uris must not be empty");
        }
        // The client store joins the addresses with commas, so one holding a comma would be read back as two.
        if (client.getRedirectUris().stream().anyMatch(uri -> uri.contains(","))) {
            throw invalid("redirect_uris must not contain a comma");
        }
        requireWithin(client.getAuthorizationGrantTypes(), GRANT_TYPES, "grant_types");
        requireWithin(client.getScopes(), Set.of(AuthServerScopes.OWN_CONTENT), "scope");
        return RegisteredClient.from(client)
                .clientSecret(null)
                .clientAuthenticationMethods(methods -> {
                    methods.clear();
                    methods.add(ClientAuthenticationMethod.NONE);
                })
                .authorizationGrantTypes(types -> {
                    types.clear();
                    types.addAll(GRANT_TYPES);
                })
                .scopes(scopes -> {
                    scopes.clear();
                    scopes.add(AuthServerScopes.OWN_CONTENT);
                })
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(properties.accessTokenTtl())
                        .refreshTokenTimeToLive(properties.refreshTokenTtl())
                        .reuseRefreshTokens(false)
                        .build())
                .build();
    }

    private static <T> void requireWithin(Set<T> requested, Set<T> allowed, String field) {
        if (!allowed.containsAll(requested)) {
            throw invalid(field + " asks for more than this server grants");
        }
    }

    private static OAuth2AuthenticationException invalid(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error(INVALID_CLIENT_METADATA, description, null));
    }
}
