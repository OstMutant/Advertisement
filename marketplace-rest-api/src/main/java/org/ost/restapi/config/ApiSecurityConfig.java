package org.ost.restapi.config;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ApiKeyManagementService;
import org.ost.orchestrator.services.LoginAttemptLimiter;
import org.ost.orchestrator.services.RateLimiterFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** Stateless security chains for the external REST API: HTTP Basic is accepted only on API-key issuance, every other {@code /api/**} endpoint takes a bearer API key or, when an issuer is configured, a signed pass; advertisement/provider-profile/taxon reads are public except history and contact views; a pass needs the own-content scope to write and never manages API keys; bearer writes are limited per account by {@link ApiWriteRateLimitFilter}. */
@Configuration
@RequiredArgsConstructor
public class ApiSecurityConfig {

    private final ApiKeyManagementService apiKeyManagementService;
    private final ActorIdentityService actorIdentityService;
    private final ApiWriteLimitProperties writeLimitProperties;
    private final RestApiAuthProperties authProperties;
    private final RateLimiterFactory rateLimiters;
    private final LoginAttemptLimiter loginAttemptLimiter;

    @Bean
    @Order(1)
    @SuppressWarnings({"java:S112", "java:S1130"})
    public SecurityFilterChain apiKeyIssuanceSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/api-keys"))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .addFilterBefore(new BasicLoginRateLimitFilter(loginAttemptLimiter), BasicAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }

    @Bean
    @Order(2)
    @SuppressWarnings({"java:S112", "java:S1130"})
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        AuthenticationManager bearerManager = bearerAuthenticationManager();
        BearerChallengeEntryPoint challenge = new BearerChallengeEntryPoint();
        AuthorizationManager<RequestAuthorizationContext> writes = new DelegatedWriteAuthorizationManager();
        http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/users").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/advertisements/*/contact/reveals", "/api/provider-profiles/*/contact/reveals").permitAll()
                        .requestMatchers("/api/api-keys", "/api/api-keys/**")
                                .access(DelegatedWriteAuthorizationManager.refusingDelegatedPasses())
                        .requestMatchers(HttpMethod.GET, "/api/provider-profiles/*/contact/views").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisements/*/history", "/api/advertisements/*/history/*",
                                "/api/provider-profiles/*/history", "/api/provider-profiles/*/history/*",
                                "/api/taxons/*/history", "/api/taxons/*/history/*").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisements", "/api/advertisements/**",
                                "/api/provider-profiles", "/api/provider-profiles/**",
                                "/api/taxons", "/api/taxons/**").permitAll()
                        .requestMatchers(HttpMethod.POST).access(writes)
                        .requestMatchers(HttpMethod.PUT).access(writes)
                        .requestMatchers(HttpMethod.PATCH).access(writes)
                        .requestMatchers(HttpMethod.DELETE).access(writes)
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(challenge)
                        .accessDeniedHandler(new InsufficientScopeAccessDeniedHandler()))
                .oauth2ResourceServer(server -> {
                    server.authenticationManagerResolver(request -> bearerManager).authenticationEntryPoint(challenge);
                    server.addObjectPostProcessor(failureHandling(new BearerAuthenticationFailureHandler(challenge)));
                })
                .addFilterAfter(new ApiWriteRateLimitFilter(writeLimitProperties, rateLimiters), BearerTokenAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }

    /** A bearer value with a dot is a signed pass when an issuer is configured; every other value is looked up as an API key. */
    private AuthenticationManager bearerAuthenticationManager() {
        AuthenticationManager keys = new ApiKeyAuthenticationProvider(apiKeyManagementService)::authenticate;
        if (!authProperties.acceptsPasses()) {
            return keys;
        }
        JwtAuthenticationProvider passes = new JwtAuthenticationProvider(PassDecoderFactory.create(authProperties));
        passes.setJwtAuthenticationConverter(new JwtActorAuthenticationConverter(actorIdentityService));
        return authentication -> String.valueOf(authentication.getCredentials()).contains(".")
                ? passes.authenticate(authentication)
                : keys.authenticate(authentication);
    }

    // Builds the post processor that sets the failure handler, as an anonymous class because it is matched to the filter by its generic type.
    private static ObjectPostProcessor<BearerTokenAuthenticationFilter> failureHandling(BearerAuthenticationFailureHandler handler) {
        return new ObjectPostProcessor<>() {
            @Override
            public <O extends BearerTokenAuthenticationFilter> O postProcess(@NonNull O filter) {
                filter.setAuthenticationFailureHandler(handler);
                return filter;
            }
        };
    }
}
