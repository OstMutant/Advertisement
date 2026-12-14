package org.ost.marketplace.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.config.auth.SiteAuthorizationRequestResolver;
import org.ost.marketplace.config.auth.SiteClientRegistrationConfig;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.services.auth.AuthService;
import org.ost.marketplace.services.auth.SiteOidcUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.io.IOException;

/** Permits all URL requests except actuator endpoints, which need ADMIN unless a rule ahead of the catch-all makes them public; a session of an account that is no longer active is ended first; people sign in through the sign-in server as its OIDC client. */
@Slf4j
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
                                                   @NonNull SiteOidcUserService siteOidcUserService,
                                                   @NonNull ClientRegistrationRepository clientRegistrations,
                                                   @Value("${server.port:8080}") int serverPort,
                                                   @Value("${management.server.port:-1}") int managementPort) throws Exception {
        SiteAuthorizationRequestResolver siteRequests = new SiteAuthorizationRequestResolver(clientRegistrations);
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
                .exceptionHandling(handling -> handling
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), EndpointRequest.toAnyEndpoint()))
                .oauth2Login(login -> login
                        .loginPage(SiteClientRegistrationConfig.LOGIN_ENTRY)
                        .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(siteRequests))
                        .successHandler(siteRequests)
                        .failureHandler(SecurityConfig::siteSignInFailed)
                        .authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
                        .userInfoEndpoint(userInfo -> userInfo.oidcUserService(siteOidcUserService)))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable);

        return http.build();
    }

    /** Logs why the site sign-in failed and goes home, never back to the entry, which would loop while the server session stays signed in. */
    private static void siteSignInFailed(HttpServletRequest request, HttpServletResponse response,
                                         AuthenticationException exception) throws IOException {
        log.warn("Site sign-in failed: {}", exception.getMessage(), exception);
        response.sendRedirect(request.getContextPath() + "/");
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
