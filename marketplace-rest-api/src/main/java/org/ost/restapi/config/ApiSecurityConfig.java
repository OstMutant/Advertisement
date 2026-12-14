package org.ost.restapi.config;

import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.ApiKeyManagementService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/** Stateless security chains for the external REST API: HTTP Basic is accepted only on API-key issuance, every other {@code /api/**} endpoint takes a bearer key via {@link ApiKeyAuthenticationFilter}; advertisement/provider-profile/taxon reads are public except history and contact views; writes with a bearer key are limited per account by {@link ApiWriteRateLimitFilter}. */
@Configuration
@RequiredArgsConstructor
public class ApiSecurityConfig {

    private final ApiKeyManagementService apiKeyManagementService;
    private final ApiWriteLimitProperties writeLimitProperties;

    @Bean
    @Order(1)
    @SuppressWarnings({"java:S112", "java:S1130"})
    public SecurityFilterChain apiKeyIssuanceSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .securityMatcher(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/api-keys"))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .addFilterBefore(new BasicLoginRateLimitFilter(), BasicAuthenticationFilter.class)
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
        http
                .securityMatcher("/api/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/users").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/advertisements/*/contact/reveals", "/api/provider-profiles/*/contact/reveals").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/provider-profiles/*/contact/views").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisements/*/history", "/api/advertisements/*/history/*",
                                "/api/provider-profiles/*/history", "/api/provider-profiles/*/history/*",
                                "/api/taxons/*/history", "/api/taxons/*/history/*").authenticated()
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisements", "/api/advertisements/**",
                                "/api/provider-profiles", "/api/provider-profiles/**",
                                "/api/taxons", "/api/taxons/**").permitAll()
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling.authenticationEntryPoint(new BearerChallengeEntryPoint()))
                .addFilterAfter(new ApiKeyAuthenticationFilter(apiKeyManagementService), BasicAuthenticationFilter.class)
                .addFilterAfter(new ApiWriteRateLimitFilter(writeLimitProperties), ApiKeyAuthenticationFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }
}
