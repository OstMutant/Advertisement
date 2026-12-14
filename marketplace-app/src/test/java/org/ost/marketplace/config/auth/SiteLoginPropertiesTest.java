package org.ost.marketplace.config.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** An unset redirect address of the site client is the issuer's own callback, with one slash even when the issuer ends with one. */
class SiteLoginPropertiesTest {

    @Test
    void unsetRedirectAddress_isBuiltFromTheTrimmedIssuer() {
        SiteLoginProperties properties = new SiteLoginProperties("https://shop.example.com/", null, new SiteLoginProperties.SiteClient("secret", null));

        assertThat(properties.siteClient().redirectUri()).isEqualTo("https://shop.example.com/login/oauth2/code/site");
    }

    @Test
    void configuredRedirectAddress_isKept() {
        SiteLoginProperties properties = new SiteLoginProperties("https://shop.example.com", null,
                new SiteLoginProperties.SiteClient("secret", "https://other.example.com/callback"));

        assertThat(properties.siteClient().redirectUri()).isEqualTo("https://other.example.com/callback");
    }
}
