package org.ost.marketplace.services.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ActorIdentityService;
import org.ost.orchestrator.services.LoginAttemptLimiter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.authentication.WebAuthenticationDetails;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests that a password check becomes a sign-in under the subject holding only the password factor, behind the shared failure limit. */
@ExtendWith(MockitoExtension.class)
class SubjectAuthenticationProviderTest {

    private static final String ISSUER = "https://id.example.com";
    private static final String EMAIL = "user@example.com";

    @Mock
    private AuthenticationManager passwordCheck;

    @Mock
    private ActorIdentityService identities;

    private SubjectAuthenticationProvider provider;
    private WebAuthenticationDetails details;

    @BeforeEach
    void createProvider() {
        provider = new SubjectAuthenticationProvider(passwordCheck, identities, new LoginAttemptLimiter(InMemoryRateLimiters.create()), ISSUER);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        details = new WebAuthenticationDetails(request);
    }

    private Authentication request(String name) {
        UsernamePasswordAuthenticationToken token = UsernamePasswordAuthenticationToken.unauthenticated(name, "secret");
        token.setDetails(details);
        return token;
    }

    private static Authentication passwordCheckedAs42() {
        return UsernamePasswordAuthenticationToken.authenticated("42", null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    @Test
    void successSignsThePersonInUnderTheSubjectWithOnlyThePasswordFactor() {
        when(passwordCheck.authenticate(any())).thenReturn(passwordCheckedAs42());
        when(identities.subjectFor(ISSUER, 42L)).thenReturn("subject-42");

        Authentication result = provider.authenticate(request(EMAIL));

        assertThat(result.isAuthenticated()).isTrue();
        assertThat(result.getName()).isEqualTo("subject-42");
        assertThat(result.getAuthorities()).singleElement()
                .isInstanceOf(FactorGrantedAuthority.class)
                .extracting(GrantedAuthority::getAuthority).isEqualTo(FactorGrantedAuthority.PASSWORD_AUTHORITY);
        assertThat(result.getDetails()).isEqualTo(details);
        ArgumentCaptor<Authentication> checked = ArgumentCaptor.forClass(Authentication.class);
        verify(passwordCheck).authenticate(checked.capture());
        assertThat(checked.getValue().getName()).isEqualTo(EMAIL);
        assertThat(checked.getValue().getCredentials()).isEqualTo("secret");
    }

    @Test
    void sixthAttemptAfterFiveFailuresIsLockedWithoutReachingThePasswordCheck() {
        when(passwordCheck.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(BadCredentialsException.class);
        }

        assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(LockedException.class);
        verify(passwordCheck, times(5)).authenticate(any());
    }

    @Test
    void successClearsTheFailureCount() {
        when(passwordCheck.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenReturn(passwordCheckedAs42())
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"))
                .thenThrow(new BadCredentialsException("bad"));
        when(identities.subjectFor(ISSUER, 42L)).thenReturn("subject-42");

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(BadCredentialsException.class);
        }
        provider.authenticate(request(EMAIL));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(BadCredentialsException.class);
        }

        assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(BadCredentialsException.class);
        verify(passwordCheck, times(10)).authenticate(any());
    }

    @Test
    void letterCaseAndSpacesOfTheEmailDoNotGiveANewFailureBudget() {
        when(passwordCheck.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        String[] spellings = {"User@Example.com", "  user@example.com ", "USER@EXAMPLE.COM", "user@example.com", "User@example.com"};

        for (String spelling : spellings) {
            assertThatThrownBy(() -> provider.authenticate(request(spelling))).isInstanceOf(BadCredentialsException.class);
        }

        assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(LockedException.class);
        verify(passwordCheck, times(5)).authenticate(any());
    }

    @Test
    void otherAuthenticationFailuresCountAsFailedAttemptsToo() {
        when(passwordCheck.authenticate(any())).thenThrow(new DisabledException("disabled"));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(DisabledException.class);
        }

        assertThatThrownBy(() -> provider.authenticate(request(EMAIL))).isInstanceOf(LockedException.class);
        verify(passwordCheck, times(5)).authenticate(any());
    }

    @Test
    void attemptsSentAtOnceReachThePasswordCheckNoMoreThanFiveTimes() throws InterruptedException {
        when(passwordCheck.authenticate(any())).thenThrow(new BadCredentialsException("bad"));
        CountDownLatch start = new CountDownLatch(1);

        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                threads.submit(() -> {
                    start.await();
                    return provider.authenticate(request(EMAIL));
                });
            }
            start.countDown();
        }

        verify(passwordCheck, times(5)).authenticate(any());
    }

    @Test
    void supportsOnlyUsernameAndPasswordTokens() {
        assertThat(provider.supports(UsernamePasswordAuthenticationToken.class)).isTrue();
        assertThat(provider.supports(String.class)).isFalse();
    }
}
