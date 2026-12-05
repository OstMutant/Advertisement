package org.ost.integrationtests.level3.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the per-address limits on the entrances that need no sign-in: registration and requests naming a URL client. */
@TestPropertySource(properties = {
        "marketplace.auth.limits.registrations-per-hour=3",
        "marketplace.auth.limits.url-client-requests-per-minute=3"
})
class AuthorizationServerLimitsTest extends AbstractAuthorizationServerTest {

    @BeforeEach
    void cleanDatabaseAndOpenCookieJar() {
        TestDataCleaner.cleanAll(jdbcClient);
        openCookieJar();
    }

    @Test
    void registrationsOverTheLimitOfOneAddressAreRefusedWith429() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(postJson(BASE + "/oauth2/register", registrationBody(SCOPE)).statusCode()).isEqualTo(201);
        }

        HttpResponse<String> refused = postJson(BASE + "/oauth2/register", registrationBody(SCOPE));

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        assertThat(refused.body()).contains("rate_limited");
    }

    @Test
    void urlClientRequestsOverTheLimitOfOneAddressAreRefusedWith429() throws Exception {
        String unreachable = "http://127.0.0.1:1/client.json";
        for (int i = 0; i < 3; i++) {
            assertThat(get(authorizeUrl(unreachable, pkce().challenge(), API)).statusCode()).isNotEqualTo(429);
        }

        HttpResponse<String> refused = get(authorizeUrl(unreachable, pkce().challenge(), API));

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
    }
}
