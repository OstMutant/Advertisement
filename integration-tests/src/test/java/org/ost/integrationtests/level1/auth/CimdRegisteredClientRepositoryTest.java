package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.auth.server.cimd.CimdAddressPolicy;
import org.ost.auth.server.cimd.CimdBusyException;
import org.ost.auth.server.cimd.CimdClientIdUrl;
import org.ost.auth.server.cimd.CimdClientResolver;
import org.ost.auth.server.cimd.CimdDocumentFetcher;
import org.ost.auth.server.cimd.CimdRegisteredClientRepository;
import org.ost.auth.server.client.ClientSettingsPolicy;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.ost.integrationtests.support.CimdStubServer;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.TooManyAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies the client lookup of URL client ids against real Postgres and a loopback document server: caching, storing, the stored fallback and refusal. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class CimdRegisteredClientRepositoryTest extends AbstractPostgresIntegrationTest {

    private static final String PATH = "/client.json";
    private static final int GENEROUS = 100;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcClient jdbcClient;

    private CimdStubServer server;
    private CimdDocumentFetcher fetcher;
    private CimdClientResolver resolver;
    private JdbcRegisteredClientRepository stored;
    private CimdRegisteredClientRepository repository;
    private String clientId;

    @BeforeEach
    void cleanDatabaseAndStartServer() {
        TestDataCleaner.cleanAll(jdbcClient);
        server = new CimdStubServer();
        fetcher = new CimdDocumentFetcher(new CimdAddressPolicy(true), Duration.ofMillis(500));
        resolver = new CimdClientResolver(fetcher, new ClientSettingsPolicy(AuthServerTestFixtures.properties()), true);
        stored = new JdbcRegisteredClientRepository(new JdbcTemplate(dataSource));
        repository = limitedRepository(resolver, GENEROUS);
        clientId = server.url(PATH);
        server.serveJson(PATH, document(clientId));
    }

    @AfterEach
    void stopServer() throws Exception {
        fetcher.close();
        server.close();
    }

    private CimdRegisteredClientRepository limitedRepository(CimdClientResolver documents, int fetchesPerMinute) {
        return new CimdRegisteredClientRepository(stored, documents,
                RateLimiter.inMemory(new RateLimitDefinition("test-fetches", fetchesPerMinute, Duration.ofMinutes(1))), () -> "203.0.113.7");
    }

    private static String document(String documentClientId) {
        return """
                {"client_id":"%s","client_name":"Test client","redirect_uris":["https://client.example.com/callback"],
                 "token_endpoint_auth_method":"none","grant_types":["authorization_code","refresh_token"],"scope":"marketplace.own"}
                """.formatted(documentClientId);
    }

    private CimdRegisteredClientRepository restartedRepository() {
        return limitedRepository(resolver, GENEROUS);
    }

    @Test
    void freshReadIsStoredAndLaterReadsComeFromTheCache() {
        RegisteredClient first = repository.findByClientId(clientId);
        repository.findByClientId(clientId);
        repository.findByClientId(clientId);

        assertThat(first).isNotNull();
        assertThat(first.getClientId()).isEqualTo(clientId);
        assertThat(stored.findById(clientId)).isNotNull();
        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void clientIdThatIsNotAnAddressIsServedFromTheStoredTable() {
        stored.save(RegisteredClient.withId("plain-1")
                .clientId("plain-1")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://client.example.com/callback")
                .build());

        assertThat(repository.findByClientId("plain-1")).isNotNull();
        assertThat(repository.findByClientId("unknown-1")).isNull();
        assertThat(server.requestCount(PATH)).isZero();
    }

    @Test
    void storedClientIsReadByIdAfterARestart() {
        repository.findByClientId(clientId);

        RegisteredClient found = restartedRepository().findById(clientId);

        assertThat(found).isNotNull();
        assertThat(found.getRedirectUris()).containsExactly("https://client.example.com/callback");
    }

    @Test
    void storedClientIsServedWhenTheDocumentCannotBeFetched() {
        repository.findByClientId(clientId);
        server.serveStatus(PATH, 503);

        RegisteredClient found = restartedRepository().findByClientId(clientId);

        assertThat(found).isNotNull();
        assertThat(found.getClientId()).isEqualTo(clientId);
    }

    @Test
    void refusedDocumentIsNotFetchedAgainWithinTheWindow() {
        server.serveJson(PATH, document("https://other.example.com/client.json"));

        assertThat(repository.findByClientId(clientId)).isNull();
        assertThat(repository.findByClientId(clientId)).isNull();

        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void clientIdOverTheLengthLimitIsRefusedWithoutAFetchOrAPermit() {
        CimdRegisteredClientRepository oneFetchOnly = limitedRepository(resolver, 1);
        String tooLong = "https://client.example.com/" + "x".repeat(CimdClientIdUrl.MAX_LENGTH);

        assertThat(oneFetchOnly.findByClientId(tooLong)).isNull();
        assertThat(oneFetchOnly.findByClientId(clientId)).isNotNull();
        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void unreachableDocumentIsNotFetchedAgainWithinTheWindow() {
        server.serveStatus(PATH, 503);

        assertThat(repository.findByClientId(clientId)).isNull();
        assertThat(repository.findByClientId(clientId)).isNull();

        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void storedClientKeepsBeingServedWhileItsUnreachableDocumentIsLeftAlone() {
        repository.findByClientId(clientId);
        server.serveStatus(PATH, 503);
        CimdRegisteredClientRepository restarted = restartedRepository();

        assertThat(restarted.findByClientId(clientId)).isNotNull();
        assertThat(restarted.findByClientId(clientId)).isNotNull();

        assertThat(server.requestCount(PATH)).isEqualTo(2);
    }

    @Test
    void documentNotAskedForBecauseEveryPermitWasTakenIsAskedForAgain() {
        CimdClientResolver busy = mock(CimdClientResolver.class);
        when(busy.resolve(clientId)).thenThrow(new CimdBusyException("busy"));
        CimdRegisteredClientRepository crowded = limitedRepository(busy, GENEROUS);

        assertThat(crowded.findByClientId(clientId)).isNull();
        assertThat(crowded.findByClientId(clientId)).isNull();

        verify(busy, times(2)).resolve(clientId);
    }

    @Test
    void overTheFetchLimitEvenAClientWithAStoredCopyIsRefused() {
        repository.findByClientId(clientId);
        CimdRegisteredClientRepository limited = limitedRepository(resolver, 1);
        server.serveJson("/third.json", document(server.url("/third.json")));
        limited.findByClientId(server.url("/third.json"));

        assertThatThrownBy(() -> limited.findByClientId(clientId))
                .isInstanceOf(TooManyAttemptsException.class);
        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void clientWhoseDocumentIsGoneStaysRefusedWhileItsAddressLaterFails() {
        repository.findByClientId(clientId);
        server.serveStatus(PATH, 404);
        assertThat(restartedRepository().findByClientId(clientId)).isNull();

        server.serveStatus(PATH, 503);

        assertThat(restartedRepository().findByClientId(clientId)).isNull();
        assertThat(stored.findById(clientId)).isNotNull();
    }

    @Test
    void clientWhoseDocumentBecameInvalidStaysRefusedWhileItsAddressLaterFails() {
        repository.findByClientId(clientId);
        server.serveJson(PATH, document("https://other.example.com/client.json"));
        assertThat(restartedRepository().findByClientId(clientId)).isNull();

        server.serveStatus(PATH, 503);

        assertThat(restartedRepository().findByClientId(clientId)).isNull();
        assertThat(stored.findById(clientId)).isNotNull();
    }

    @Test
    void clientWhoseDocumentIsBackServesAgainAndAlsoWhileItsAddressLaterFails() {
        repository.findByClientId(clientId);
        server.serveStatus(PATH, 404);
        assertThat(restartedRepository().findByClientId(clientId)).isNull();

        server.serveJson(PATH, document(clientId));
        assertThat(restartedRepository().findByClientId(clientId)).isNotNull();

        server.serveStatus(PATH, 503);
        assertThat(restartedRepository().findByClientId(clientId)).isNotNull();
    }

    @Test
    void goneDocumentIsNotFetchedAgainWithinTheWindow() {
        server.serveStatus(PATH, 404);

        assertThat(repository.findByClientId(clientId)).isNull();
        assertThat(repository.findByClientId(clientId)).isNull();

        assertThat(server.requestCount(PATH)).isEqualTo(1);
    }

    @Test
    void storedClientIsRefusedWhenItsDocumentIsGone() {
        repository.findByClientId(clientId);
        server.serveStatus(PATH, 404);

        assertThat(restartedRepository().findByClientId(clientId)).isNull();
        assertThat(stored.findById(clientId)).isNotNull();
    }

    @Test
    void unknownClientWhoseDocumentCannotBeFetchedIsRefused() {
        server.serveStatus(PATH, 404);

        assertThat(repository.findByClientId(clientId)).isNull();
        assertThat(stored.findById(clientId)).isNull();
    }

    @Test
    void invalidDocumentIsRefusedAndTheStoredClientIsLeftAlone() {
        repository.findByClientId(clientId);
        server.serveJson(PATH, document("https://other.example.com/client.json"));

        assertThat(restartedRepository().findByClientId(clientId)).isNull();
        assertThat(stored.findById(clientId)).isNotNull();
    }

    @Test
    void concurrentFirstReadsFetchAndStoreOnce() throws Exception {
        // The answer is held until every read is waiting for it, so a second fetch cannot be missed.
        server.serveSlowJson(PATH, Duration.ofSeconds(1), document(clientId));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(4);
        try (CimdDocumentFetcher patient = new CimdDocumentFetcher(new CimdAddressPolicy(true), Duration.ofSeconds(10))) {
            CimdRegisteredClientRepository waiting = limitedRepository(
                    new CimdClientResolver(patient, new ClientSettingsPolicy(AuthServerTestFixtures.properties()), true), GENEROUS);
            List<Future<RegisteredClient>> reads = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                reads.add(executor.submit(() -> {
                    start.await();
                    return waiting.findByClientId(clientId);
                }));
            }
            start.countDown();
            for (Future<RegisteredClient> read : reads) {
                assertThat(read.get()).isNotNull();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(server.requestCount(PATH)).isEqualTo(1);
        assertThat(stored.findById(clientId)).isNotNull();
    }
}
