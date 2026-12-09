package org.ost.marketplace.config.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.platform.core.AuthServerSessionKeys;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/** Forgets the sign-in server's session of an account that is no longer active, so the next sign-in asks for the password; deliberately no bean, as it belongs to the server's own addresses only. */
@Slf4j
@RequiredArgsConstructor
class InactiveAccountServerSessionFilter extends OncePerRequestFilter {

    private final ActorIdentityService identities;
    private final ActorLookupService actors;
    private final String issuer;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        Optional.ofNullable(request.getSession(false)).ifPresent(this::forgetInactiveAccount);
        filterChain.doFilter(request, response);
    }

    private void forgetInactiveAccount(HttpSession session) {
        Optional.ofNullable((SecurityContext) session.getAttribute(AuthServerSessionKeys.CONTEXT_KEY))
                .map(SecurityContext::getAuthentication)
                .map(Authentication::getName)
                .filter(subject -> !isActive(subject))
                .ifPresent(subject -> {
                    log.info("Sign-in server session ended, account is not active: subject={}", subject);
                    session.removeAttribute(AuthServerSessionKeys.CONTEXT_KEY);
                });
    }

    private boolean isActive(String subject) {
        return identities.findActorId(issuer, subject).flatMap(actors::findActiveById).isPresent();
    }
}
