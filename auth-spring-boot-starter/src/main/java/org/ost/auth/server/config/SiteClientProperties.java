package org.ost.auth.server.config;

import lombok.NonNull;
import org.ost.platform.core.AuthServerAddresses;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/** Binds the marketplace.auth.site-client.* keys: the secret and the redirect address of the site's own confidential client. */
@ConfigurationProperties(prefix = "marketplace.auth.site-client")
public record SiteClientProperties(String secret, String redirectUri) {

    public SiteClientProperties {
        Assert.hasText(secret, "marketplace.auth.site-client.secret must be set");
    }

    /** The configured redirect address, or the callback of {@code issuer} when none is set. */
    public String redirectUriFor(@NonNull String issuer) {
        return StringUtils.hasText(redirectUri) ? redirectUri : issuer + AuthServerAddresses.SITE_LOGIN_CALLBACK;
    }
}
