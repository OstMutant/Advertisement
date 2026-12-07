package org.ost.integrationtests.level3.auth;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.support.CimdStubServer;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.auth.spi.SignInClientPort;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Drives the sign-in server over real HTTP: metadata, registration, URL clients, the code flow with PKCE and consent, renewal, the refusals, and a pass accepted by the REST API. */
class AuthorizationServerScenarioTest extends AbstractAuthorizationServerTest {

    @Autowired private SignInClientPort signInClients;

    private CimdStubServer documents;

    @BeforeEach
    void startDocumentServerAndRegisterTheUser() throws Exception {
        TestDataCleaner.cleanAll(jdbcClient);
        documents = new CimdStubServer();
        registerTheUser();
    }

    @AfterEach
    void stopDocumentServer() {
        documents.close();
    }

    @Test
    void metadataShowsRegistrationUrlClientsAndPkce() throws Exception {
        JsonNode metadata = MAPPER.readTree(get(BASE + "/.well-known/oauth-authorization-server").body());

        assertThat(metadata.path("issuer").asString()).isEqualTo(BASE);
        assertThat(metadata.path("registration_endpoint").asString()).isEqualTo(BASE + "/oauth2/register");
        assertThat(metadata.path("client_id_metadata_document_supported").asBoolean()).isTrue();
        assertThat(metadata.path("code_challenge_methods_supported").valueStream().map(JsonNode::asString)).contains("S256");
        assertThat(metadata.path("token_endpoint_auth_methods_supported").valueStream().map(JsonNode::asString)).contains("none");
        assertThat(get(metadata.path("jwks_uri").asString()).statusCode()).isEqualTo(200);

        JsonNode openid = MAPPER.readTree(get(BASE + "/.well-known/openid-configuration").body());
        assertThat(openid.path("token_endpoint_auth_methods_supported").valueStream().map(JsonNode::asString)).contains("none");
    }

    @Test
    void registrationWithoutATokenCreatesAPublicClient() throws Exception {
        HttpResponse<String> created = postJson(BASE + "/oauth2/register", registrationBody(SCOPE));

        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode client = MAPPER.readTree(created.body());
        assertThat(client.path("client_id").asString()).isNotBlank();
        assertThat(client.has("client_secret")).isFalse();
    }

    @Test
    void registrationAskingForAForeignScopeIsRefused() throws Exception {
        HttpResponse<String> refused = postJson(BASE + "/oauth2/register", registrationBody("admin.everything"));

        assertThat(refused.statusCode()).isEqualTo(400);
        assertThat(refused.body()).contains("invalid_client_metadata");
    }

    @Test
    void anonymousAuthorizationRequestIsSentToTheLoginPage() throws Exception {
        String clientId = registerClient();

        HttpResponse<String> response = get(authorizeUrl(clientId, pkce().challenge(), API));

        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(URI.create(response.headers().firstValue("Location").orElseThrow()).getPath()).isEqualTo("/login");
    }

    @Test
    void codeFlowWithPkceAndConsentIssuesAPassForTheSubject() throws Exception {
        String clientId = registerClient();
        login();

        JsonNode tokens = authorizeAndExchange(clientId, API);

        JWTClaimsSet claims = SignedJWT.parse(tokens.path("access_token").asString()).getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo(BASE);
        assertThat(claims.getSubject()).isEqualTo(subject);
        assertThat(claims.getAudience()).containsExactly(API);
        assertThat(claims.getStringClaim("client_id")).isEqualTo(clientId);
        assertThat(claims.getStringListClaim("scope")).containsExactly(SCOPE);
        assertThat(tokens.path("refresh_token").asString()).isNotBlank();
    }

    @Test
    void consentDataNamesTheRedirectAddressThisRequestAskedFor() throws Exception {
        String second = "https://second.example.net/callback";
        String clientId = MAPPER.readTree(postJson(BASE + "/oauth2/register", registrationBody(SCOPE)
                .replace("\"" + REDIRECT_URI + "\"", "\"" + REDIRECT_URI + "\",\"" + second + "\"")).body())
                .path("client_id").asString();
        login();

        String consentLocation = get(authorizeUrl(clientId, pkce().challenge(), API).replace(encode(REDIRECT_URI), encode(second)))
                .headers().firstValue("Location").orElseThrow();
        String consentState = queryParameter(consentLocation, "state");

        assertThat(signInClients.describe(clientId, consentState, subject).orElseThrow().redirectTarget())
                .isEqualTo("second.example.net");
        HttpResponse<String> granted = postForm(BASE + "/oauth2/authorize",
                Map.of("client_id", clientId, "state", consentState, "scope", SCOPE));
        assertThat(granted.headers().firstValue("Location").orElseThrow()).startsWith(second);
    }

    @Test
    void passWithoutAResourceNamesTheMcpAddress() throws Exception {
        String clientId = registerClient();
        login();

        JsonNode tokens = authorizeAndExchange(clientId, null);

        assertThat(SignedJWT.parse(tokens.path("access_token").asString()).getJWTClaimsSet().getAudience())
                .containsExactly(BASE + "/mcp");
    }

    @Test
    void clientWhoseIdIsAnAddressIsReadFromItsDocument() throws Exception {
        String clientId = documents.url("/client.json");
        documents.serveJson("/client.json", urlClientDocument(clientId));
        login();

        JsonNode tokens = authorizeAndExchange(clientId, API);

        assertThat(SignedJWT.parse(tokens.path("access_token").asString()).getJWTClaimsSet().getStringClaim("client_id"))
                .isEqualTo(clientId);
        assertThat(documents.requestCount("/client.json")).isGreaterThanOrEqualTo(1);
    }

    @Test
    void nativeClientListingLocalhostWithNoPortSignsInOnTheLocalhostPortItOpened() throws Exception {
        String clientId = documents.url("/native.json");
        documents.serveJson("/native.json", urlClientDocument(clientId).replace(REDIRECT_URI, "http://localhost/callback"));
        String listening = "http://localhost:53999/callback";
        login();
        Pkce pkce = pkce();

        HttpResponse<String> asked = get(authorizeUrl(clientId, pkce.challenge(), API).replace(encode(REDIRECT_URI), encode(listening)));
        assertThat(asked.statusCode()).isEqualTo(302);
        String consent = asked.headers().firstValue("Location").orElseThrow();
        String granted = postForm(BASE + "/oauth2/authorize",
                Map.of("client_id", clientId, "state", queryParameter(consent, "state"), "scope", SCOPE))
                .headers().firstValue("Location").orElseThrow();
        assertThat(granted).startsWith(listening + "?");

        HttpResponse<String> token = postForm(BASE + "/oauth2/token", Map.of("grant_type", "authorization_code",
                "code", queryParameter(granted, "code"), "redirect_uri", listening,
                "client_id", clientId, "code_verifier", pkce.verifier()));
        assertThat(token.statusCode()).isEqualTo(200);
    }

    @Test
    void urlClientWhoseDocumentNamesAnotherIdIsRefused() throws Exception {
        String clientId = documents.url("/client.json");
        documents.serveJson("/client.json", urlClientDocument("https://other.example.com/client.json"));
        login();

        HttpResponse<String> response = get(authorizeUrl(clientId, pkce().challenge(), API));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Location")).isEmpty();
    }

    @Test
    void urlClientAtAPrivateAddressIsRefusedBeforeAnyConnection() throws Exception {
        login();
        long started = System.nanoTime();

        HttpResponse<String> response = get(authorizeUrl("http://10.0.0.1/client.json", pkce().challenge(), API));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void unlistedRedirectUriNeverGetsACode() throws Exception {
        String clientId = registerClient();
        login();

        HttpResponse<String> response = get(authorizeUrl(clientId, pkce().challenge(), API)
                .replace(encode(REDIRECT_URI), encode("https://evil.example.com/callback")));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.headers().firstValue("Location").orElse("")).doesNotContain("code=");
    }

    @Test
    void resourceOutsideTheAudiencesNeverGetsACode() throws Exception {
        String clientId = registerClient();
        login();

        HttpResponse<String> response = get(authorizeUrl(clientId, pkce().challenge(), "https://evil.example.com/api"));

        String location = response.headers().firstValue("Location").orElse("");
        assertThat(location).doesNotContain("code=");
        assertThat(response.statusCode() == 400 || location.contains("error=")).isTrue();
    }

    @Test
    void publicClientRenewsItsPassAndReuseOfAnOldTokenRevokesTheGrant() throws Exception {
        String clientId = registerClient();
        login();
        String firstRefresh = authorizeAndExchange(clientId, API).path("refresh_token").asString();

        HttpResponse<String> renewed = refresh(clientId, firstRefresh);
        assertThat(renewed.statusCode()).isEqualTo(200);
        String secondRefresh = MAPPER.readTree(renewed.body()).path("refresh_token").asString();
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);

        HttpResponse<String> reused = refresh(clientId, firstRefresh);
        assertThat(reused.statusCode()).isEqualTo(400);
        assertThat(reused.body()).contains("invalid_grant");
        assertThat(refresh(clientId, secondRefresh).statusCode()).isEqualTo(400);
    }

    @Test
    void refreshWithoutAClientIdIsRefused() throws Exception {
        String clientId = registerClient();
        login();
        String refreshToken = authorizeAndExchange(clientId, API).path("refresh_token").asString();

        HttpResponse<String> response = postForm(BASE + "/oauth2/token",
                Map.of("grant_type", "refresh_token", "refresh_token", refreshToken));

        assertThat(response.statusCode()).isIn(400, 401);
    }

    @Test
    void restAcceptsThePassAndRefusesAdminOperationsWithIt() throws Exception {
        String clientId = registerClient();
        login();
        String pass = authorizeAndExchange(clientId, API).path("access_token").asString();

        HttpResponse<String> me = get(API + "/users/me", "Authorization", "Bearer " + pass);
        assertThat(me.statusCode()).isEqualTo(200);
        assertThat(MAPPER.readTree(me.body()).path("id").asLong()).isEqualTo(userId);
        assertThat(get(API + "/api-keys", "Authorization", "Bearer " + pass).statusCode()).isEqualTo(403);
    }
}
