package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.auth.server.cimd.CimdAddressPolicy;
import org.ost.auth.server.cimd.CimdClientResolver;
import org.ost.auth.server.cimd.CimdDocumentFetcher;
import org.ost.auth.server.cimd.CimdFetchException;
import org.ost.auth.server.cimd.InvalidCimdDocumentException;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.ost.integrationtests.support.CimdStubServer;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Pure unit test for {@link CimdClientResolver}: a loopback stub serves the metadata documents, no Spring context, no database. */
class CimdClientResolverTest {

    private static final String BASE_DOCUMENT = """
            {"client_id":"%s","client_name":"Test client","redirect_uris":["https://client.example.com/callback"],\
            "token_endpoint_auth_method":"none","grant_types":["authorization_code","refresh_token"],\
            "scope":"marketplace.own","unknown_field":"ignored"}""";

    private CimdStubServer server;
    private CimdDocumentFetcher fetcher;
    private CimdClientResolver resolver;
    private String clientId;

    @BeforeEach
    void setUp() {
        server = new CimdStubServer();
        fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), Duration.ofMillis(500));
        resolver = new CimdClientResolver(fetcher, new ClientSettingsPolicy(AuthServerTestFixtures.properties()), true);
        clientId = server.url("/client.json");
    }

    @AfterEach
    void tearDown() throws Exception {
        fetcher.close();
        server.close();
    }

    @Test
    void resolve_validDocument_becomesPublicPkceClient() {
        server.serveJson("/client.json", BASE_DOCUMENT.formatted(clientId));

        RegisteredClient client = resolver.resolve(clientId);

        assertThat(client.getId()).isEqualTo(clientId);
        assertThat(client.getClientId()).isEqualTo(clientId);
        assertThat(client.getClientName()).isEqualTo("Test client");
        assertThat(client.getRedirectUris()).containsExactly("https://client.example.com/callback");
        assertThat(client.getClientAuthenticationMethods()).containsExactly(ClientAuthenticationMethod.NONE);
        assertThat(client.getAuthorizationGrantTypes())
                .containsExactlyInAnyOrder(AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN);
        assertThat(client.getScopes()).containsExactly("marketplace.own");
        assertThat(client.getClientSettings().isRequireProofKey()).isTrue();
    }

    @Test
    void resolve_documentWithOnlyClientIdAndRedirectUris_usesDefaults() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["https://client.example.com/callback"]}""".formatted(clientId));

        RegisteredClient client = resolver.resolve(clientId);

        assertThat(client.getClientName()).isEqualTo(clientId);
        assertThat(client.getAuthorizationGrantTypes())
                .containsExactlyInAnyOrder(AuthorizationGrantType.AUTHORIZATION_CODE, AuthorizationGrantType.REFRESH_TOKEN);
        assertThat(client.getScopes()).containsExactly("marketplace.own");
    }

    @Test
    void resolve_clientIdDifferentFromAddress_throwsInvalidDocument() {
        server.serveJson("/client.json", BASE_DOCUMENT.formatted("https://other.example.com/client.json"));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_missingRedirectUris_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","client_name":"Test client"}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_emptyRedirectUris_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":[]}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_confidentialAuthMethod_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["https://client.example.com/callback"],\
                "token_endpoint_auth_method":"client_secret_basic"}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_nullRedirectUri_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":[null]}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_javascriptRedirectUri_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["javascript:alert(1)"]}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_redirectUriWithFragment_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["https://client.example.com/cb#frag"]}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_bodyNotJson_throwsInvalidDocument() {
        server.serveJson("/client.json", "not json at all");

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_documentThatIsNull_throwsInvalidDocument() {
        server.serveJson("/client.json", "null");

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_foreignScope_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["https://client.example.com/callback"],"scope":"other.scope"}"""
                .formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_clientCredentialsGrant_throwsInvalidDocument() {
        server.serveJson("/client.json", """
                {"client_id":"%s","redirect_uris":["https://client.example.com/callback"],\
                "grant_types":["client_credentials"]}""".formatted(clientId));

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_status404_throwsFetchException() {
        server.serveStatus("/client.json", 404);

        assertThatThrownBy(() -> resolver.resolve(clientId))
                .isInstanceOf(CimdFetchException.class);
    }

    @Test
    void resolve_clientIdWithoutPath_throwsInvalidDocument() {
        assertThatThrownBy(() -> resolver.resolve("https://client.example.com"))
                .isInstanceOf(InvalidCimdDocumentException.class);
    }

    @Test
    void resolve_httpClientIdWhenHttpNotAllowed_throwsBeforeFetching() {
        CimdClientResolver httpsOnlyResolver = new CimdClientResolver(
                fetcher, new ClientSettingsPolicy(AuthServerTestFixtures.properties()), false);
        server.serveJson("/client.json", BASE_DOCUMENT.formatted(clientId));

        assertThatThrownBy(() -> httpsOnlyResolver.resolve(clientId))
                .isInstanceOf(InvalidCimdDocumentException.class);
        assertThat(server.requestCount("/client.json")).isZero();
    }
}
