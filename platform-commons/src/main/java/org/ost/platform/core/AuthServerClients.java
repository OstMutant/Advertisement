package org.ost.platform.core;

import lombok.experimental.UtilityClass;

/** Ids of the clients the sign-in server registers itself and the application signs in with. */
@UtilityClass
public class AuthServerClients {

    /** Client id of the site, a confidential client registered by the sign-in server at start. */
    public static final String SITE_CLIENT_ID = "marketplace-site";
}
