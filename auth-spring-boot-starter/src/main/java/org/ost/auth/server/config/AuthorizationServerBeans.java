package org.ost.auth.server.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.auth.server.repository.RefreshTokenUseRepository;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.services.SiteClientRegistrar;
import org.ost.auth.server.token.PublicClientRefreshTokenGenerator;
import org.ost.auth.server.token.ResourceAudienceTokenCustomizer;
import org.ost.platform.core.AuthServerAddresses;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.JwtGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2AccessTokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;

/** The stores, the signing key, the settings and the policies the sign-in server's protocol chain is built from. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnAuthorizationServer
@EnableConfigurationProperties({AuthServerProperties.class, AuthLimitProperties.class, SiteClientProperties.class})
public class AuthorizationServerBeans {

    @Bean("oauth2AuthorizationService")
    public OAuth2AuthorizationService authorizationService(JdbcOperations jdbcOperations,
                                                           RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationService(jdbcOperations, registeredClientRepository);
    }

    @Bean("oauth2AuthorizationConsentService")
    public OAuth2AuthorizationConsentService authorizationConsentService(JdbcOperations jdbcOperations,
                                                                         RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcOperations, registeredClientRepository);
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource(AuthServerProperties properties) {
        RSAKey key = new RSAKey.Builder(properties.publicKey())
                .privateKey(properties.privateKey())
                .keyID(properties.signingKeyId())
                .build();
        return new ImmutableJWKSet<>(new JWKSet(key));
    }

    @Bean("authorizationServerJwtDecoder")
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(AuthServerProperties properties) {
        return AuthorizationServerSettings.builder()
                .issuer(properties.issuer())
                .authorizationEndpoint(AuthServerAddresses.AUTHORIZE)
                .jwkSetEndpoint(AuthServerAddresses.JWKS)
                .build();
    }

    @Bean
    public ClientSettingsPolicy clientSettingsPolicy(AuthServerProperties properties) {
        return new ClientSettingsPolicy(properties);
    }

    @Bean
    public AllowedResources allowedResources(AuthServerProperties properties) {
        return new AllowedResources(properties);
    }

    @Bean
    public OAuth2TokenCustomizer<JwtEncodingContext> resourceAudienceTokenCustomizer(AllowedResources resources) {
        return new ResourceAudienceTokenCustomizer(resources);
    }

    @Bean
    public OAuth2TokenGenerator<OAuth2Token> tokenGenerator(JWKSource<SecurityContext> jwkSource,
                                                            OAuth2TokenCustomizer<JwtEncodingContext> customizer) {
        JwtGenerator jwtGenerator = new JwtGenerator(new NimbusJwtEncoder(jwkSource));
        jwtGenerator.setJwtCustomizer(customizer);
        return new DelegatingOAuth2TokenGenerator(jwtGenerator, new OAuth2AccessTokenGenerator(), new PublicClientRefreshTokenGenerator());
    }

    @Bean
    public RefreshTokenUseRepository refreshTokenUseRepository(JdbcClient jdbcClient) {
        return new RefreshTokenUseRepository(jdbcClient);
    }

    /** The application's password encoder hashes the site secret; a delegating one stands in when the application has none. */
    @Bean
    public SiteClientRegistrar siteClientRegistrar(RegisteredClientRepository registeredClientRepository,
                                                   ObjectProvider<PasswordEncoder> passwordEncoder,
                                                   SiteClientProperties siteClient,
                                                   AuthServerProperties properties) {
        return new SiteClientRegistrar(registeredClientRepository,
                passwordEncoder.getIfAvailable(PasswordEncoderFactories::createDelegatingPasswordEncoder), siteClient, properties);
    }
}
