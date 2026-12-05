package org.ost.marketplace.services.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests the login rate limit {@link AuthService} applies through {@link LoginAttemptLimiter} (5 attempts per 15 minutes, keyed on remote address and email); Caffeine time-based expiry is not exercised. */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String REMOTE_ADDR = "127.0.0.1";

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private SecurityContextRepository securityContextRepository;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(authenticationManager, securityContextRepository, request, response, new LoginAttemptLimiter());
        when(request.getRemoteAddr()).thenReturn(REMOTE_ADDR);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    // Stubs the password check to authenticate, with doReturn so the mock is not invoked while stubbing.
    private void stubSuccess() {
        Authentication authentication = mock(Authentication.class);
        doReturn(authentication).when(authenticationManager).authenticate(any());
    }

    private void stubBadCredentials() {
        doThrow(new BadCredentialsException("bad credentials")).when(authenticationManager).authenticate(any());
    }

    @Test
    void login_success_returnsTrue() {
        stubSuccess();
        assertThat(authService.login("user@example.com", "password")).isTrue();
    }

    @Test
    void login_badCredentials_returnsFalse() {
        stubBadCredentials();
        assertThat(authService.login("user@example.com", "wrong")).isFalse();
    }

    @Test
    void login_success_rotatesSessionId() {
        stubSuccess();
        authService.login("user@example.com", "password");
        verify(request).changeSessionId();
    }

    @Test
    void login_badCredentials_doesNotRotateSessionId() {
        stubBadCredentials();
        authService.login("user@example.com", "wrong");
        verify(request, never()).changeSessionId();
    }

    @Test
    void login_thresholdReached_throwsTooManyAttemptsException_beforeAttemptingAuthentication() {
        stubBadCredentials();
        String email = "user@example.com";

        for (int i = 0; i < 5; i++) {
            authService.login(email, "wrong");
        }

        assertThatThrownBy(() -> authService.login(email, "wrong"))
                .isInstanceOf(TooManyAttemptsException.class);
        verify(authenticationManager, times(5)).authenticate(any());
    }

    @Test
    void login_successAfterFailures_resetsAttempts() {
        String email = "user@example.com";

        stubBadCredentials();
        for (int i = 0; i < 4; i++) {
            authService.login(email, "wrong");
        }

        stubSuccess();
        assertThat(authService.login(email, "correct")).isTrue();

        // Without the reset, the earlier four failures would still count and the final call would throw.
        stubBadCredentials();
        for (int i = 0; i < 4; i++) {
            assertThat(authService.login(email, "wrong")).isFalse();
        }
        assertThat(authService.login(email, "wrong")).isFalse();
    }

    @Test
    void login_differentEmailsSameIp_trackedSeparately() {
        stubBadCredentials();
        String blockedEmail = "blocked@example.com";
        String otherEmail = "other@example.com";

        for (int i = 0; i < 5; i++) {
            authService.login(blockedEmail, "wrong");
        }
        assertThatThrownBy(() -> authService.login(blockedEmail, "wrong"))
                .isInstanceOf(TooManyAttemptsException.class);

        // Same IP, different email — must not be blocked by blockedEmail's attempts.
        assertThat(authService.login(otherEmail, "wrong")).isFalse();
    }

    @Test
    void login_sameEmailInAnotherLetterCaseOrWithSpaces_sharesTheFailureCounter() {
        stubBadCredentials();
        String[] spellings = {"user@example.com", "USER@example.com", " User@Example.com ", "user@example.com", "USER@EXAMPLE.COM"};
        for (String spelling : spellings) {
            authService.login(spelling, "wrong");
        }

        assertThatThrownBy(() -> authService.login("user@example.com", "wrong"))
                .isInstanceOf(TooManyAttemptsException.class);
    }
}
