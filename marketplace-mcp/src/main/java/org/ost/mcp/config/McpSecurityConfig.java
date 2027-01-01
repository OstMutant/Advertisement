package org.ost.mcp.config;

import lombok.NonNull;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;

/** Stateless chain for {@code /mcp} and its protected-resource metadata document: no CSRF protection, as no request is authenticated by a cookie, and every request permitted (the REST API checks a forwarded API key), a browser {@code Origin} outside the configured list gets 403, and when an issuer is set a signed pass is validated here, a bad one gets 401, and an anonymous call of a tool that is not a public operation is asked to sign in. */
@Configuration
public class McpSecurityConfig {

    static final String METADATA_PATH = "/.well-known/oauth-protected-resource/mcp";
    private static final String HEADER_METHOD = "header";

    @Bean
    @Order(3)
    @SuppressWarnings({"java:S112", "java:S1130"})
    public SecurityFilterChain mcpSecurityFilterChain(@NonNull HttpSecurity http, @NonNull McpProperties properties,
                                                      @NonNull McpAuthProperties auth,
                                                      @NonNull McpPublicOperations publicOperations) throws Exception {
        http
                .securityMatcher("/mcp", METADATA_PATH)
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .addFilterBefore(new McpOriginFilter(properties.allowedOrigins()), CsrfFilter.class)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);
        if (auth.acceptsPasses()) {
            JwtDecoder decoder = McpPassDecoderFactory.create(auth);
            McpChallengeEntryPoint challenge = new McpChallengeEntryPoint(auth.resourceMetadataUri());
            http.oauth2ResourceServer(server -> server
                    .jwt(jwt -> jwt.decoder(decoder))
                    .bearerTokenResolver(new McpBearerTokenResolver())
                    .authenticationEntryPoint(challenge)
                    .protectedResourceMetadata(metadata -> metadata.protectedResourceMetadataCustomizer(builder -> builder
                            .resource(auth.resourceUri())
                            .authorizationServer(auth.issuer())
                            .scope(McpChallengeEntryPoint.OWN_SCOPE)
                            .tlsClientCertificateBoundAccessTokens(false)
                            .bearerMethods(methods -> {
                                methods.clear();
                                methods.add(HEADER_METHOD);
                            }))))
                    .addFilterAfter(new McpLazySignInFilter(publicOperations, challenge), BearerTokenAuthenticationFilter.class);
        }
        return http.build();
    }
}
