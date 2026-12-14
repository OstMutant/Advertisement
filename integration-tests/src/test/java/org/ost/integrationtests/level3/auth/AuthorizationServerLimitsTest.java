package org.ost.integrationtests.level3.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies the per-address limits on the entrances that need no sign-in: registration and the fetches of URL client documents. */
// The counters live in the context's memory, so each test needs its own context.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@TestPropertySource(properties = {
        "marketplace.auth.limits.registrations-per-hour=3",
        "marketplace.auth.limits.url-client-fetches-per-minute=3"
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
    void fetchesOverTheLimitOfOneAddressAreRefusedWith429() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(get(authorizeUrl(unreachable(i), pkce().challenge(), API)).statusCode()).isNotEqualTo(429);
        }

        HttpResponse<String> refused = get(authorizeUrl(unreachable(3), pkce().challenge(), API));

        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.headers().firstValue("Retry-After")).isPresent();
        assertThat(refused.body()).contains("rate_limited");
    }

    @Test
    void aFetchCausedByABasicHeaderOrByAnyClientEndpointCountsAgainstTheSameLimit() throws Exception {
        assertThat(postWithBasic(BASE + "/oauth2/revoke", unreachable(0)).statusCode()).isNotEqualTo(429);
        assertThat(postWithBasic(BASE + "/oauth2/introspect", unreachable(1)).statusCode()).isNotEqualTo(429);
        assertThat(postForm(BASE + "/oauth2/revoke", Map.of("token", "t", "client_id", unreachable(2), "client_secret", "s"))
                .statusCode()).isNotEqualTo(429);

        assertThat(postWithBasic(BASE + "/oauth2/token", unreachable(3)).statusCode()).isEqualTo(429);
    }

    @Test
    void requestsThatCauseNoFetchCostNothing() throws Exception {
        for (int i = 0; i < 6; i++) {
            assertThat(get(authorizeUrl(unreachable(0), pkce().challenge(), API)).statusCode()).isNotEqualTo(429);
        }
    }

    private static String unreachable(int number) {
        return "http://127.0.0.1:1/client-" + number + ".json";
    }

    private HttpResponse<String> postWithBasic(String url, String clientId) throws Exception {
        String credentials = Base64.getEncoder().encodeToString((encode(clientId) + ":secret").getBytes(StandardCharsets.UTF_8));
        return http.send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Authorization", "Basic " + credentials)
                .POST(HttpRequest.BodyPublishers.ofString("token=t&grant_type=client_credentials"))
                .build(), HttpResponse.BodyHandlers.ofString());
    }
}
