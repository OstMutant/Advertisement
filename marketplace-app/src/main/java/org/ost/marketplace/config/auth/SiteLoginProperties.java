package org.ost.marketplace.config.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The marketplace.auth.* keys the application's sign-in adapters read; the application cannot import the starter's record, so it binds its own. */
@ConfigurationProperties(prefix = "marketplace.auth")
public record SiteLoginProperties(String issuer) {
}
