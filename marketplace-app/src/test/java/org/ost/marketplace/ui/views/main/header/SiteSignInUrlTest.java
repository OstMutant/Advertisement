package org.ost.marketplace.ui.views.main.header;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests that the sign-in entry address carries the language tag and the URL-encoded return path. */
class SiteSignInUrlTest {

    @Test
    void carriesTheLanguageTagAndTheEncodedPathWithItsQuery() {
        assertThat(SiteSignInUrl.of(Locale.forLanguageTag("uk"), "/ads/5?x=1&y=a b"))
                .isEqualTo("/oauth2/authorization/site?ui_locales=uk&continue=%2Fads%2F5%3Fx%3D1%26y%3Da+b");
    }

    @Test
    void usesTheFullLanguageTagOfTheLocale() {
        assertThat(SiteSignInUrl.of(Locale.forLanguageTag("en-GB"), "/"))
                .isEqualTo("/oauth2/authorization/site?ui_locales=en-GB&continue=%2F");
    }
}
