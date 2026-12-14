package org.ost.integrationtests.level3.auth;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.ost.integrationtests.support.CimdStubServer;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.JsonNode;

import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies a restart (a second context on the same database and signing key) keeps clients, refresh tokens and passes working, also for a URL client whose document server is gone. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthorizationServerRestartTest extends AbstractAuthorizationServerTest {

    private static String registeredClientId;
    private static String registeredAccessToken;
    private static String registeredRefreshToken;
    private static String urlClientId;
    private static String urlRefreshToken;
    private static long signedInUserId;

    @Test
    @Order(1)
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void beforeTheRestart_bothKindsOfClientAreSignedInAndPassesIssued() throws Exception {
        TestDataCleaner.cleanAll(jdbcClient);
        registerTheUser();
        signedInUserId = userId;
        login();

        registeredClientId = registerClient();
        JsonNode registered = authorizeAndExchange(registeredClientId, API);
        registeredAccessToken = registered.path("access_token").asString();
        registeredRefreshToken = registered.path("refresh_token").asString();

        try (CimdStubServer documents = new CimdStubServer()) {
            urlClientId = documents.url("/client.json");
            documents.serveJson("/client.json", urlClientDocument(urlClientId));
            urlRefreshToken = authorizeAndExchange(urlClientId, API).path("refresh_token").asString();
        }
    }

    @Test
    @Order(2)
    void afterTheRestart_theOldPassStillWorksAndBothClientsRenew() throws Exception {
        openCookieJar();

        HttpResponse<String> oldPass = get(API + "/users/me", "Authorization", "Bearer " + registeredAccessToken);
        assertThat(oldPass.statusCode()).isEqualTo(200);
        assertThat(MAPPER.readTree(oldPass.body()).path("id").asLong()).isEqualTo(signedInUserId);

        HttpResponse<String> renewed = refresh(registeredClientId, registeredRefreshToken);
        assertThat(renewed.statusCode()).isEqualTo(200);
        String renewedPass = MAPPER.readTree(renewed.body()).path("access_token").asString();
        assertThat(get(API + "/users/me", "Authorization", "Bearer " + renewedPass).statusCode()).isEqualTo(200);

        HttpResponse<String> urlRenewed = refresh(urlClientId, urlRefreshToken);
        assertThat(urlRenewed.statusCode()).isEqualTo(200);
    }
}
