package org.ost.marketplace.ui.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the failure handler sends a throttled attempt to {@code ?error=too_many} and every other failure to {@code ?error}. */
class AuthPageFailureHandlerTest {

    private final AuthPageFailureHandler handler = new AuthPageFailureHandler();

    @Test
    void lockedAccountGoesToTooMany() throws Exception {
        MockHttpServletResponse response = fail(new LockedException("locked"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error=too_many");
    }

    @Test
    void badCredentialsGoToPlainError() throws Exception {
        MockHttpServletResponse response = fail(new BadCredentialsException("bad"));

        assertThat(response.getRedirectedUrl()).isEqualTo("/login?error");
    }

    private MockHttpServletResponse fail(org.springframework.security.core.AuthenticationException exception) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.onAuthenticationFailure(new MockHttpServletRequest(), response, exception);
        return response;
    }
}
