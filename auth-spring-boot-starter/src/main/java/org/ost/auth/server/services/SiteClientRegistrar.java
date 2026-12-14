package org.ost.auth.server.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.auth.server.config.AuthServerProperties;
import org.ost.auth.server.config.SiteClientProperties;
import org.ost.platform.core.AuthServerClients;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

/** Stores the site's confidential client once every bean, the schema migration included, is ready: a new client is inserted, an existing one gets the configured secret and redirect. */
@Slf4j
@RequiredArgsConstructor
public class SiteClientRegistrar implements SmartInitializingSingleton {

    private static final String CLIENT_NAME = "Marketplace site";

    @NonNull private final RegisteredClientRepository clients;
    @NonNull private final PasswordEncoder passwordEncoder;
    @NonNull private final SiteClientProperties siteClient;
    @NonNull private final AuthServerProperties server;

    @Override
    public void afterSingletonsInstantiated() {
        clients.save(siteClient());
        log.info("Sign-in server client {} stored with redirect {}", AuthServerClients.SITE_CLIENT_ID, siteClient.redirectUriFor(server.issuer()));
    }

    /** The site's client: confidential with a hashed secret, authorization code only, scope openid, no consent and no PKCE. */
    public RegisteredClient siteClient() {
        return RegisteredClient.withId(AuthServerClients.SITE_CLIENT_ID)
                .clientId(AuthServerClients.SITE_CLIENT_ID)
                .clientName(CLIENT_NAME)
                .clientSecret(passwordEncoder.encode(siteClient.secret()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(siteClient.redirectUriFor(server.issuer()))
                .scope(OidcScopes.OPENID)
                .clientSettings(ClientSettings.builder().requireAuthorizationConsent(false).requireProofKey(false).build())
                .tokenSettings(TokenSettings.builder().accessTokenTimeToLive(server.accessTokenTtl()).build())
                .build();
    }
}
