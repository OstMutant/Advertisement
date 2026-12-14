package org.ost.platform.core;

import lombok.experimental.UtilityClass;

/** Session attribute names shared by the sign-in server's own security chain and the login chain that signs people in for it. */
@UtilityClass
public class AuthServerSessionKeys {

    /** Session attribute holding the security context of a person signed in at the sign-in server. */
    public static final String CONTEXT_KEY = "SPRING_SECURITY_CONTEXT_AUTH_SERVER";
}
