package org.ost.platform.core;

import lombok.experimental.UtilityClass;

/** The paths of the sign-in server and of the protected resource that more than one module must agree on. */
@UtilityClass
public class AuthServerAddresses {

    /** Sign-in page the sign-in server shows to a person who is not signed in. */
    public static final String LOGIN_PAGE = "/login";

    /** Consent page the sign-in server shows before it gives a client access. */
    public static final String CONSENT_PAGE = "/oauth2/consent";

    /** Authorization endpoint of the sign-in server. */
    public static final String AUTHORIZE = "/oauth2/authorize";

    /** Endpoint of the sign-in server that publishes its signing keys. */
    public static final String JWKS = "/oauth2/jwks";

    /** Path the sign-in server sends the site back to after a sign-in. */
    public static final String SITE_LOGIN_CALLBACK = "/login/oauth2/code/site";

    /** Path of the MCP resource a pass may be issued for. */
    public static final String MCP_RESOURCE = "/mcp";
}
