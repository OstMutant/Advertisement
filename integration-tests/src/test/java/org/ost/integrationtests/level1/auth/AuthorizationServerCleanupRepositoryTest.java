package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.auth.server.repository.AuthorizationServerCleanupRepository;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies each cleanup delete of the sign-in server tables removes exactly the stale rows and reports their count. */
@SpringBootTest(classes = {
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AuthorizationServerCleanupRepositoryTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private JdbcClient jdbcClient;

    private AuthorizationServerCleanupRepository repository;

    @BeforeEach
    void cleanDatabaseAndCreateRepository() {
        TestDataCleaner.cleanAll(jdbcClient);
        repository = new AuthorizationServerCleanupRepository(jdbcClient);
    }

    @Test
    void expiredAuthorizationsAreRemoved() {
        insertClient("c1", 1);
        insertAuthorization("expired", "c1", "NOW() - INTERVAL '1 hour'", "NULL", 0);
        insertAuthorization("refreshStillValid", "c1", "NOW() - INTERVAL '1 hour'", "NOW() + INTERVAL '1 day'", 0);
        insertAuthorization("abandonedOld", "c1", "NULL", "NULL", 2);
        insertAuthorization("abandonedNew", "c1", "NULL", "NULL", 0);
        insertAuthorization("live", "c1", "NOW() + INTERVAL '1 hour'", "NULL", 0);

        int removed = repository.deleteExpiredAuthorizations();

        assertThat(removed).isEqualTo(2);
        assertThat(ids("oauth2_authorization")).containsExactlyInAnyOrder("refreshStillValid", "abandonedNew", "live");
    }

    @Test
    void idleClientsAreRemovedOnlyWhenOldAndUnusedAndNotKept() {
        insertClient("dcr-idle", 100);
        insertClient("dcr-used", 100);
        insertAuthorization("a1", "dcr-used", "NOW() + INTERVAL '1 hour'", "NULL", 0);
        insertClient("dcr-recent", 10);
        insertClient("https://client.example.com/doc.json", 100);
        insertClient("site-client", 100);

        int removed = repository.deleteIdleClients(90, "site-client");

        assertThat(removed).isEqualTo(2);
        assertThat(ids("oauth2_registered_client")).containsExactlyInAnyOrder("dcr-used", "dcr-recent", "site-client");
    }

    @Test
    void consentsOfMissingClientsAreRemoved() {
        insertClient("c1", 1);
        insertConsent("c1");
        insertConsent("ghost");

        int removed = repository.deleteOrphanConsents();

        assertThat(removed).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT registered_client_id FROM oauth2_authorization_consent")
                .query(String.class).list()).containsExactly("c1");
    }

    @Test
    void usedRefreshTokensOlderThanTheTokenLifetimeAreRemoved() {
        insertUsedToken("a".repeat(64), 40);
        insertUsedToken("b".repeat(64), 0);

        int removed = repository.deleteUsedRefreshTokens(Duration.ofDays(30).toSeconds());

        assertThat(removed).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT token_hash FROM oauth2_refresh_token_use")
                .query(String.class).list()).containsExactly("b".repeat(64));
    }

    private void insertClient(String id, int ageDays) {
        jdbcClient.sql("""
                INSERT INTO oauth2_registered_client(id, client_id, client_id_issued_at, client_name, client_authentication_methods, authorization_grant_types, scopes, client_settings, token_settings)
                VALUES (:id, :id, NOW() - make_interval(days => :ageDays), 'name', 'none', 'authorization_code', 'marketplace.own', '{}', '{}')
                """)
                .param("id", id)
                .param("ageDays", ageDays)
                .update();
    }

    private void insertAuthorization(String id, String clientId, String accessExpiry, String refreshExpiry, int createdDaysAgo) {
        jdbcClient.sql("""
                INSERT INTO oauth2_authorization(id, registered_client_id, principal_name, authorization_grant_type, access_token_expires_at, refresh_token_expires_at, created_at)
                VALUES (:id, :clientId, 'subject-1', 'authorization_code', """ + accessExpiry + ", " + refreshExpiry + """
                , NOW() - make_interval(days => :createdDaysAgo))
                """)
                .param("id", id)
                .param("clientId", clientId)
                .param("createdDaysAgo", createdDaysAgo)
                .update();
    }

    private void insertConsent(String clientId) {
        jdbcClient.sql("""
                INSERT INTO oauth2_authorization_consent(registered_client_id, principal_name, authorities)
                VALUES (:clientId, 'subject-1', 'marketplace.own')
                """)
                .param("clientId", clientId)
                .update();
    }

    private void insertUsedToken(String hash, int usedDaysAgo) {
        jdbcClient.sql("""
                INSERT INTO oauth2_refresh_token_use(token_hash, authorization_id, used_at)
                VALUES (:hash, 'authorization-1', NOW() - make_interval(days => :usedDaysAgo))
                """)
                .param("hash", hash)
                .param("usedDaysAgo", usedDaysAgo)
                .update();
    }

    private List<String> ids(String table) {
        return jdbcClient.sql("SELECT id FROM " + table).query(String.class).list();
    }
}
