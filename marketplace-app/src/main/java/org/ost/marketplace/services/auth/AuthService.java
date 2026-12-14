package org.ost.marketplace.services.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Ends the signed-in person's session: clears the security context and invalidates the HTTP session. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final HttpServletRequest request;

    public void logout() {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        log.info("Logout: user={}", current != null ? current.getName() : "unknown");
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
    }
}
