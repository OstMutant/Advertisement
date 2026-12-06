package org.ost.auth.server.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/** Binds the marketplace.auth.site-client.* keys: the secret and the redirect address of the site's own confidential client. */
@ConfigurationProperties(prefix = "marketplace.auth.site-client")
public record SiteClientProperties(String secret, String redirectUri) {

    public SiteClientProperties {
        Assert.hasText(secret, "marketplace.auth.site-client.secret must be set");
        Assert.hasText(redirectUri, "marketplace.auth.site-client.redirect-uri must be set");
    }
}
