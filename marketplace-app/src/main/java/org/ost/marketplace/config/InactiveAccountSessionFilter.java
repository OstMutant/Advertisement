package org.ost.marketplace.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.services.auth.AuthContextService;
import org.ost.marketplace.services.auth.AuthService;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Ends a signed-in session whose actor id no longer resolves to an active account, so the request goes on as a visitor's; deliberately no bean, as it belongs to the site's security chain only. */
@Slf4j
@RequiredArgsConstructor
class InactiveAccountSessionFilter extends OncePerRequestFilter {

    private final AuthContextService authContextService;
    private final AuthService        authService;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        authContextService.getCurrentActorId()
                .filter(_ -> authContextService.getCurrentUser().isEmpty())
                .ifPresent(actorId -> {
                    log.info("Session ended, account is not active: user={}", actorId);
                    // The sign-out reads the context holder strategy when called; Vaadin installs its own after this filter is built.
                    authService.logout();
                });
        filterChain.doFilter(request, response);
    }
}
