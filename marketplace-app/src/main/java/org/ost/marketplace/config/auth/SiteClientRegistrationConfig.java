package org.ost.marketplace.config.auth;

import lombok.NonNull;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.AuthServerClients;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.oauth2.core.oidc.OidcScopes;

import java.util.Map;

/** The site's one client registration with the sign-in server, built by hand so the start needs no discovery call to the application itself. */
@Configuration
@EnableConfigurationProperties(SiteLoginProperties.class)
public class SiteClientRegistrationConfig {

    public static final String REGISTRATION_ID = "site";
    public static final String LOGIN_ENTRY = "/oauth2/authorization/" + REGISTRATION_ID;

    /** The browser goes to the public issuer, the server calls the internal address, and the ID token's iss is checked against the public issuer. */
    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(@NonNull SiteLoginProperties properties) {
        String issuer = properties.issuer();
        String internal = properties.internalBaseUrl();
        ClientRegistration site = ClientRegistration.withRegistrationId(REGISTRATION_ID)
                .clientId(AuthServerClients.SITE_CLIENT_ID)
                .clientSecret(properties.siteClient().secret())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri(properties.siteClient().redirectUri())
                .scope(OidcScopes.OPENID)
                .issuerUri(issuer)
                .authorizationUri(issuer + AuthServerAddresses.AUTHORIZE)
                .tokenUri(internal + "/oauth2/token")
                .jwkSetUri(internal + AuthServerAddresses.JWKS)
                .userNameAttributeName(IdTokenClaimNames.SUB)
                .providerConfigurationMetadata(Map.of("end_session_endpoint", issuer + "/connect/logout"))
                .build();
        return new InMemoryClientRegistrationRepository(site);
    }
}
