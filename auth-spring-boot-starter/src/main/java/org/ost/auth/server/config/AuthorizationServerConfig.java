package org.ost.auth.server.config;

import lombok.NonNull;
import org.ost.auth.apikey.security.ApiKeyHasher;
import org.ost.auth.server.authorization.AuthorizationRequestValidator;
import org.ost.auth.server.authorization.DefaultScopeAuthorizationRequestConverter;
import org.ost.auth.server.authorization.LocalhostRedirectUriValidator;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.auth.server.client.PublicClientRefreshAuthenticationConverter;
import org.ost.auth.server.client.PublicClientRefreshAuthenticationProvider;
import org.ost.auth.server.limits.OpenEntranceLimitFilter;
import org.ost.auth.server.repository.RefreshTokenUseRepository;
import org.ost.auth.server.resource.AllowedResources;
import org.ost.auth.server.token.RefreshTokenReuseGuard;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.AuthServerSessionKeys;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.counter.spi.CounterPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientRegistrationAuthenticationValidator;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.converter.OAuth2ClientRegistrationRegisteredClientConverter;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2AuthorizationCodeRequestAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Consumer;

/** The security chain of the sign-in server's protocol endpoints; it runs before every other chain and matches only those endpoints. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnAuthorizationServer
public class AuthorizationServerConfig {

    private static final String WELL_KNOWN = "/.well-known/**";

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain authorizationServerSecurityFilterChain(
            @NonNull HttpSecurity http,
            @NonNull RegisteredClientRepository registeredClients,
            @NonNull OAuth2AuthorizationService authorizations,
            @NonNull OAuth2AuthorizationConsentService consents,
            @NonNull AuthorizationServerSettings settings,
            @NonNull ClientSettingsPolicy clientPolicy,
            @NonNull AllowedResources resources,
            @NonNull OAuth2TokenGenerator<OAuth2Token> tokenGenerator,
            @NonNull RefreshTokenUseRepository refreshTokenUses,
            @NonNull ApiKeyHasher hasher,
            @NonNull PlatformTransactionManager transactionManager,
            @NonNull AuthLimitProperties limits,
            @NonNull ComponentFactory<CounterPort> counterPorts) throws Exception {
        RefreshTokenReuseGuard refreshGuard = new RefreshTokenReuseGuard(
                new OAuth2RefreshTokenAuthenticationProvider(authorizations, tokenGenerator),
                authorizations, refreshTokenUses, hasher, new TransactionTemplate(transactionManager));
        http.oauth2AuthorizationServer(server -> server
                .authorizationEndpoint(endpoint -> endpoint
                        .consentPage(AuthServerAddresses.CONSENT_PAGE)
                        .authorizationRequestConverter(new DefaultScopeAuthorizationRequestConverter(
                                new OAuth2AuthorizationCodeRequestAuthenticationConverter(), registeredClients))
                        .authenticationProviders(replacing(OAuth2AuthorizationCodeRequestAuthenticationToken.class,
                                authorizationCodeProvider(registeredClients, authorizations, consents, resources))))
                .clientRegistrationEndpoint(endpoint -> endpoint
                        .openRegistrationAllowed(true)
                        .authenticationProviders(replacing(OAuth2ClientRegistrationAuthenticationToken.class,
                                registrationProvider(registeredClients, authorizations, clientPolicy))))
                .clientAuthentication(authentication -> authentication
                        .authenticationConverter(new PublicClientRefreshAuthenticationConverter())
                        .authenticationProvider(new PublicClientRefreshAuthenticationProvider(registeredClients)))
                .tokenEndpoint(endpoint -> endpoint.authenticationProviders(
                        replacing(OAuth2RefreshTokenAuthenticationToken.class, refreshGuard)))
                .authorizationServerMetadataEndpoint(endpoint -> endpoint
                        .authorizationServerMetadataCustomizer(metadata -> metadata
                                .claim("client_id_metadata_document_supported", true)
                                .tokenEndpointAuthenticationMethod(ClientAuthenticationMethod.NONE.getValue())))
                .oidc(oidc -> oidc.providerConfigurationEndpoint(endpoint -> endpoint
                        .providerConfigurationCustomizer(configuration -> configuration
                                .tokenEndpointAuthenticationMethod(ClientAuthenticationMethod.NONE.getValue())))));

        RequestMatcher endpoints = http.getConfigurer(OAuth2AuthorizationServerConfigurer.class).getEndpointsMatcher();
        HttpSessionSecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();
        contextRepository.setSpringSecurityContextKey(AuthServerSessionKeys.CONTEXT_KEY);

        http.securityMatcher(endpoints)
                .addFilterBefore(new OpenEntranceLimitFilter(limits, settings, counterPorts), SecurityContextHolderFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, WELL_KNOWN, settings.getJwkSetEndpoint()).permitAll()
                        .requestMatchers(HttpMethod.POST, settings.getClientRegistrationEndpoint()).permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.ignoringRequestMatchers(endpoints))
                .exceptionHandling(exceptions -> exceptions.defaultAuthenticationEntryPointFor(
                        new LoginUrlAuthenticationEntryPoint(AuthServerAddresses.LOGIN_PAGE), new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
                .securityContext(context -> context.securityContextRepository(contextRepository));
        return http.build();
    }

    /** Puts the replacement in place of every stock provider of that request type: a provider that fails makes the manager try the next one, which must not be a stock one without our rules. */
    private static Consumer<List<AuthenticationProvider>> replacing(Class<? extends Authentication> requestType,
                                                                    AuthenticationProvider replacement) {
        return providers -> {
            providers.removeIf(provider -> provider.supports(requestType));
            providers.add(0, replacement);
        };
    }

    private static OAuth2AuthorizationCodeRequestAuthenticationProvider authorizationCodeProvider(
            RegisteredClientRepository registeredClients, OAuth2AuthorizationService authorizations,
            OAuth2AuthorizationConsentService consents, AllowedResources resources) {
        OAuth2AuthorizationCodeRequestAuthenticationProvider provider =
                new OAuth2AuthorizationCodeRequestAuthenticationProvider(registeredClients, authorizations, consents);
        provider.setAuthenticationValidator(new LocalhostRedirectUriValidator()
                .andThen(OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_SCOPE_VALIDATOR)
                .andThen(new AuthorizationRequestValidator(resources)));
        return provider;
    }

    private static OAuth2ClientRegistrationAuthenticationProvider registrationProvider(
            RegisteredClientRepository registeredClients, OAuth2AuthorizationService authorizations,
            ClientSettingsPolicy clientPolicy) {
        OAuth2ClientRegistrationAuthenticationProvider provider =
                new OAuth2ClientRegistrationAuthenticationProvider(registeredClients, authorizations);
        provider.setOpenRegistrationAllowed(true);
        provider.setAuthenticationValidator(OAuth2ClientRegistrationAuthenticationValidator.DEFAULT_REDIRECT_URI_VALIDATOR
                .andThen(OAuth2ClientRegistrationAuthenticationValidator.DEFAULT_JWK_SET_URI_VALIDATOR)
                .andThen(OAuth2ClientRegistrationAuthenticationValidator.SIMPLE_SCOPE_VALIDATOR));
        OAuth2ClientRegistrationRegisteredClientConverter defaultConverter = new OAuth2ClientRegistrationRegisteredClientConverter();
        provider.setRegisteredClientConverter(registration -> clientPolicy.apply(defaultConverter.convert(registration)));
        return provider;
    }
}
