package org.ost.integrationtests.level3.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.ost.platform.core.AuthServerSessionKeys;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/** Signs a test person in for the sign-in server's own session, as the real login chain does, so a flow can run without the application's login page. */
@TestConfiguration
class TestLoginChain {

    @Bean
    @Order(4)
    SecurityFilterChain testLoginSecurityFilterChain(HttpSecurity http) throws Exception {
        HttpSessionSecurityContextRepository repository = new HttpSessionSecurityContextRepository();
        repository.setSpringSecurityContextKey(AuthServerSessionKeys.CONTEXT_KEY);
        http.securityMatcher("/test-login")
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .csrf(AbstractHttpConfigurer::disable)
                .addFilterBefore(new TestLoginFilter(repository), AnonymousAuthenticationFilter.class);
        return http.build();
    }

    /** Stores the person named by the {@code subject} parameter in the session of the sign-in server and answers 200. */
    private static final class TestLoginFilter extends OncePerRequestFilter {

        private final HttpSessionSecurityContextRepository repository;

        private TestLoginFilter(HttpSessionSecurityContextRepository repository) {
            this.repository = repository;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(request.getParameter("subject"), null, List.of()));
            repository.saveContext(context, request, response);
            response.setStatus(HttpServletResponse.SC_OK);
        }
    }
}
