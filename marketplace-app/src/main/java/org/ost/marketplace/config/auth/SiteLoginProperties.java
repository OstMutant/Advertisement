package org.ost.marketplace.config.auth;

import org.ost.platform.core.AuthServerAddresses;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/** The marketplace.auth.* keys the application's sign-in adapters read; the application cannot import the starter's record, so it binds its own. */
@ConfigurationProperties(prefix = "marketplace.auth")
public record SiteLoginProperties(String issuer, String internalBaseUrl, SiteClient siteClient) {

    public SiteLoginProperties {
        Assert.hasText(issuer, "marketplace.auth.issuer must be set");
        Assert.notNull(siteClient, "marketplace.auth.site-client.* must be set");
        issuer = StringUtils.trimTrailingCharacter(issuer, '/');
        internalBaseUrl = StringUtils.hasText(internalBaseUrl)
                ? StringUtils.trimTrailingCharacter(internalBaseUrl, '/')
                : issuer;
        if (!StringUtils.hasText(siteClient.redirectUri())) {
            siteClient = new SiteClient(siteClient.secret(), issuer + AuthServerAddresses.SITE_LOGIN_CALLBACK);
        }
    }

    /** The secret and the redirect address the site signs in with as a client of the sign-in server; an unset address is the issuer's own callback. */
    public record SiteClient(String secret, String redirectUri) {

        public SiteClient {
            Assert.hasText(secret, "marketplace.auth.site-client.secret must be set");
        }
    }
}
