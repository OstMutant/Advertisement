package org.ost.platform.core;

import lombok.experimental.UtilityClass;

/** The scopes the sign-in server grants that other modules decide by. */
@UtilityClass
public class AuthServerScopes {

    /** Scope of a client allowed to read and write the marketplace content on the person's behalf. */
    public static final String OWN_CONTENT = "marketplace.own";
}
