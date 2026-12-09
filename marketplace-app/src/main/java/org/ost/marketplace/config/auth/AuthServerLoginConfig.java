package org.ost.marketplace.config.auth;

import lombok.NonNull;
import org.ost.marketplace.services.auth.LoginAttemptLimiter;
import org.ost.marketplace.services.auth.SubjectAuthenticationProvider;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.marketplace.ui.auth.AuthPageFailureHandler;
import org.ost.marketplace.ui.auth.AuthPageLocaleResolver;
import org.ost.marketplace.ui.auth.ConditionalOnSignInPages;
import org.ost.platform.core.AuthServerAddresses;
import org.ost.platform.core.AuthServerSessionKeys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.LocaleResolver;

/** The sign-in pages of the sign-in server (login, consent) and the chain that signs people in for it, under a security-context attribute of its own in the same session, so the site's own sign-in never touches it. */
@Configuration
@ConditionalOnSignInPages
@EnableConfigurationProperties(SiteLoginProperties.class)
public class AuthServerLoginConfig {

    private static final String ASSETS = "/auth-assets/**";

    @Bean
    @Order(4)
    public SecurityFilterChain authServerLoginSecurityFilterChain(@NonNull HttpSecurity http,
                                                                  @NonNull SiteLoginProperties properties,
                                                                  @NonNull AuthenticationManager passwordCheck,
                                                                  @NonNull ActorIdentityService identities,
                                                                  @NonNull LoginAttemptLimiter limiter) throws Exception {
        HttpSessionSecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();
        contextRepository.setSpringSecurityContextKey(AuthServerSessionKeys.CONTEXT_KEY);
        // No parent manager: a failed or throttled attempt must not fall through to the plain password check.
        AuthenticationManager signIn = new ProviderManager(
                new SubjectAuthenticationProvider(passwordCheck, identities, limiter, properties.issuer()));
        http.securityMatcher(AuthServerAddresses.LOGIN_PAGE, AuthServerAddresses.CONSENT_PAGE, ASSETS)
                .authenticationManager(signIn)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(AuthServerAddresses.LOGIN_PAGE, ASSETS).permitAll()
                        .anyRequest().authenticated())
                .securityContext(context -> context.securityContextRepository(contextRepository))
                .formLogin(form -> form.loginPage(AuthServerAddresses.LOGIN_PAGE).failureHandler(new AuthPageFailureHandler()))
                .logout(AbstractHttpConfigurer::disable);
        return http.build();
    }

    // Ahead of every security chain, because the authorization endpoint belongs to a chain of another module.
    @Bean
    FilterRegistrationBean<InactiveAccountServerSessionFilter> inactiveAccountServerSessionFilter(@NonNull ActorIdentityService identities,
                                                                                                  @NonNull ActorLookupService actors,
                                                                                                  @NonNull SiteLoginProperties properties) {
        FilterRegistrationBean<InactiveAccountServerSessionFilter> registration =
                new FilterRegistrationBean<>(new InactiveAccountServerSessionFilter(identities, actors, properties.issuer()));
        registration.addUrlPatterns(AuthServerAddresses.AUTHORIZE, AuthServerAddresses.CONSENT_PAGE);
        registration.setOrder(SecurityFilterProperties.DEFAULT_FILTER_ORDER - 1);
        return registration;
    }

    @Bean(DispatcherServlet.LOCALE_RESOLVER_BEAN_NAME)
    public LocaleResolver localeResolver() {
        return new AuthPageLocaleResolver();
    }
}
