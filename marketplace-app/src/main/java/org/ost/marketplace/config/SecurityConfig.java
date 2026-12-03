package org.ost.marketplace.config;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.services.auth.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/** Permits all URL requests except actuator endpoints, which need ADMIN unless a rule ahead of the catch-all makes them public; a session of an account that is no longer active is ended first. */
@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final SecurityContextRepository securityContextRepository;
    private final RequestMatcher vaadinInternalRequestMatcher;

    @Bean
    @SuppressWarnings({"java:S112", "java:S1130"})
    public SecurityFilterChain securityFilterChain(@NonNull HttpSecurity http,
                                                   @NonNull AuthContextService authContextService,
                                                   @NonNull AuthService authService,
                                                   @Value("${server.port:8080}") int serverPort,
                                                   @Value("${management.server.port:-1}") int managementPort) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(vaadinInternalRequestMatcher).permitAll()
                        .requestMatchers("/health").permitAll()
                        .requestMatchers("/sitemap.xml").permitAll()
                        .requestMatchers("/livez", "/readyz").permitAll()
                        .requestMatchers(EndpointRequest.to("health")).permitAll()
                        .requestMatchers(prometheusOnManagementPort(serverPort, managementPort)).permitAll()
                        .requestMatchers(EndpointRequest.toAnyEndpoint()).hasRole("ADMIN")
                        .anyRequest().permitAll()
                )
                .securityContext(ctx -> ctx.securityContextRepository(securityContextRepository))
                .addFilterBefore(new InactiveAccountSessionFilter(authContextService, authService), AnonymousAuthenticationFilter.class)
                .csrf(csrf -> csrf.ignoringRequestMatchers(vaadinInternalRequestMatcher))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }

    /** Matches the Prometheus endpoint only on a request that arrived on the separate management port. */
    private static RequestMatcher prometheusOnManagementPort(int serverPort, int managementPort) {
        RequestMatcher onManagementPort =
                request -> arrivedOnSeparateManagementPort(request.getLocalPort(), serverPort, managementPort);
        return new AndRequestMatcher(onManagementPort, EndpointRequest.to("prometheus"));
    }

    /** True only for the management port when it is set (above 0) and differs from the application port. */
    static boolean arrivedOnSeparateManagementPort(int localPort, int serverPort, int managementPort) {
        return managementPort > 0 && managementPort != serverPort && localPort == managementPort;
    }
}
