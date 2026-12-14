package org.ost.marketplace.ui.auth;

import org.ost.platform.core.AuthServerAddresses;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.web.authentication.ExceptionMappingAuthenticationFailureHandler;

import java.util.Map;

/** Sends a failed sign-in back to the login page: a throttled attempt to {@code ?error=too_many}, any other failure to {@code ?error}. */
public class AuthPageFailureHandler extends ExceptionMappingAuthenticationFailureHandler {

    static final String FAILED_URL = AuthServerAddresses.LOGIN_PAGE + "?error";
    static final String TOO_MANY_URL = AuthServerAddresses.LOGIN_PAGE + "?error=too_many";

    public AuthPageFailureHandler() {
        super();
        setDefaultFailureUrl(FAILED_URL);
        setExceptionMappings(Map.of(LockedException.class.getName(), TOO_MANY_URL));
    }
}
