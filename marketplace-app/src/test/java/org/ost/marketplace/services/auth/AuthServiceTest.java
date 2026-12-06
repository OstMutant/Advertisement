package org.ost.marketplace.services.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests that {@link AuthService#logout()} clears the security context and invalidates the session when there is one. */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpSession session;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(request);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void logout_clearsSecurityContextAndInvalidatesSession() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("user", "password"));
        when(request.getSession(false)).thenReturn(session);

        authService.logout();

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        verify(session).invalidate();
    }

    @Test
    void logout_withoutSession_doesNotFail() {
        when(request.getSession(false)).thenReturn(null);

        assertThatCode(() -> authService.logout()).doesNotThrowAnyException();
    }
}
