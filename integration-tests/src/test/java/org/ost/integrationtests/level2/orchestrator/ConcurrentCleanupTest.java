package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.advertisement.services.AdvertisementService;
import org.ost.attachment.config.AttachmentAutoConfiguration;
import org.ost.attachment.services.AttachmentCleanupService;
import org.ost.attachment.services.StorageService;
import org.ost.audit.config.AuditAutoConfiguration;
import org.ost.audit.services.AuditCleanupService;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.auth.server.repository.AuthorizationServerCleanupRepository;
import org.ost.auth.server.services.AuthorizationServerCleanupService;
import org.ost.contact.config.ContactAutoConfiguration;
import org.ost.contact.services.ContactService;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.counter.services.CounterCleanupService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.AuthServerTestFixtures;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.RepositoryTestAutoConfig;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.orchestrator.config.OrchestratorAutoConfiguration;
import org.ost.orchestrator.services.UserCleanupService;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
import org.ost.orchestrator.spi.CurrentUserHook;
import org.ost.orchestrator.spi.SessionActorHook;
import org.ost.orchestrator.spi.SettingsChangeHook;
import org.ost.orchestrator.spi.UiLabelHook;
import org.ost.orchestrator.spi.UiLocaleHook;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.repository.UserPreferencesRepository;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import software.amazon.awssdk.services.s3.S3Client;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

/** Verifies that each scheduled cleanup is safe in two instances at once: the second run waits on the first, neither fails, expired rows are gone and recent ones stay. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        AdvertisementAutoConfiguration.class,
        AuditAutoConfiguration.class,
        AuthAutoConfiguration.class,
        AttachmentAutoConfiguration.class,
        ContactAutoConfiguration.class,
        CounterAutoConfiguration.class,
        OrchestratorAutoConfiguration.class,
        ConcurrentCleanupTest.TestConfig.class
})
@TestPropertySource(properties = {"app.public-base-url=http://localhost:8080", "marketplace.rate-limit.shared=true"})
class ConcurrentCleanupTest extends AbstractPostgresIntegrationTest {

    private static final int RETENTION_DAYS = 90;
    private static final String EXPIRED = "NOW() - INTERVAL '100 days'";
    private static final String RECENT = "NOW() - INTERVAL '1 day'";

    /** Own config because RepositoryTestSupport's empty port factories clash with the starters loaded here. */
    @TestConfiguration
    @RepositoryTestAutoConfig
    @EnableJdbcAuditing
    static class TestConfig {

        @Bean
        AuditorAware<Long> auditorAware() {
            return Optional::empty;
        }
    }

    @MockitoBean private S3Client s3Client;
    @MockitoBean private StorageService storageService;
    @MockitoBean private UiLabelHook uiLabelHook;
    @MockitoBean private UiLocaleHook uiLocaleHook;
    @MockitoBean private CredentialScopeHook credentialScopeHook;
    @MockitoBean private CurrentUserHook currentUserHook;
    @MockitoBean private CurrentUserChangeHook currentUserChangeHook;
    @MockitoBean private SessionActorHook sessionActorHook;
    @MockitoBean private SettingsChangeHook settingsChangeHook;

    @Autowired private AdvertisementService advertisementService;
    @Autowired private AttachmentCleanupService attachmentCleanupService;
    @Autowired private AuditCleanupService auditCleanupService;
    @Autowired private ContactService contactService;
    @Autowired private CounterCleanupService counterCleanupService;
    @Autowired private UserCleanupService userCleanupService;
    @Autowired private UserRepository userRepository;
    @Autowired private UserPreferencesRepository userPreferencesRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void advertisementCleanup_twoRunsAtOnce_removeOnlyExpiredRows() {
        Long ownerId = newUser();
        insertAdvertisement("expired", ownerId, EXPIRED);
        insertAdvertisement("recent", ownerId, RECENT);

        runTwiceAtOnce(() -> advertisementService.cleanup(RETENTION_DAYS));

        assertThat(strings("SELECT title FROM advertisement")).containsExactly("recent");
    }

    @Test
    void auditCleanup_twoRunsAtOnce_removeOnlyExpiredRows() {
        for (String createdAt : List.of(EXPIRED, RECENT)) {
            jdbcClient.sql("INSERT INTO audit_log (entity_type, entity_id, action_type, actor_id, created_at) "
                    + "VALUES ('ADVERTISEMENT', 1, 'CREATED', 1, " + createdAt + ")").update();
        }

        runTwiceAtOnce(auditCleanupService::cleanup);

        assertThat(count("audit_log")).isEqualTo(1);
    }

    @Test
    void contactCleanup_twoRunsAtOnce_removeOnlyExpiredRows() {
        for (String createdAt : List.of(EXPIRED, RECENT)) {
            jdbcClient.sql("INSERT INTO contact_view (entity_type, entity_id, channel, created_at) "
                    + "VALUES ('PROVIDER_PROFILE', 1, 'PHONE', " + createdAt + ")").update();
        }

        runTwiceAtOnce(() -> contactService.cleanup(RETENTION_DAYS));

        assertThat(count("contact_view")).isEqualTo(1);
    }

    @Test
    void counterCleanup_twoRunsAtOnce_removeOnlyExpiredRows() {
        insertCounter("expired", "NOW() - INTERVAL '1 hour'");
        insertCounter("live", "NOW() + INTERVAL '1 hour'");

        runTwiceAtOnce(counterCleanupService::cleanup);

        assertThat(count("rate_limit_counter")).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT expires_at > now() FROM rate_limit_counter").query(Boolean.class).single()).isTrue();
    }

    @Test
    void authorizationServerCleanup_twoRunsAtOnce_removeOnlyExpiredRows() {
        AuthorizationServerCleanupService service = new AuthorizationServerCleanupService(
                new AuthorizationServerCleanupRepository(jdbcClient), AuthServerTestFixtures.properties());
        insertAuthorization("expired", "NOW() - INTERVAL '1 day'");
        insertAuthorization("live", "NOW() + INTERVAL '1 day'");

        runTwiceAtOnce(() -> service.cleanup(RETENTION_DAYS));

        assertThat(strings("SELECT id FROM oauth2_authorization")).containsExactly("live");
    }

    @Test
    void attachmentCleanup_twoRunsAtOnce_deleteEachExpiredFileOnce() {
        insertAttachment("advertisement/expired.jpg", EXPIRED);
        insertAttachment("advertisement/recent.jpg", RECENT);
        for (String createdAt : List.of(EXPIRED, RECENT)) {
            jdbcClient.sql("INSERT INTO attachment_snapshot (entity_type, entity_id, created_at) "
                    + "VALUES ('ADVERTISEMENT', 1, " + createdAt + ")").update();
        }

        runTwiceAtOnce(attachmentCleanupService::cleanup);

        assertThat(strings("SELECT url FROM attachment")).containsExactly("advertisement/recent.jpg");
        assertThat(count("attachment_snapshot")).isEqualTo(1);
        verify(storageService).delete("advertisement/expired.jpg");
    }

    @Test
    void userCleanup_twoRunsAtOnce_purgeOnlyExpiredAccounts() {
        Long editorId = newUser();
        Long recentId = newUser();
        Long ownerId = newUser();
        insertAdvertisement("edited", ownerId, "NULL");
        jdbcClient.sql("UPDATE advertisement SET updated_by = :id").param("id", editorId).update();
        markUserDeleted(editorId, EXPIRED);
        markUserDeleted(recentId, RECENT);

        runTwiceAtOnce(() -> userCleanupService.cleanup(RETENTION_DAYS));

        assertThat(jdbcClient.sql("SELECT id FROM user_information").query(Long.class).list())
                .containsExactlyInAnyOrder(recentId, ownerId);
        assertThat(count("user_preferences")).isEqualTo(2);
    }

    // The second run starts while the first one's deletes are still uncommitted, as in two instances firing together.
    private void runTwiceAtOnce(Runnable cleanup) {
        OverlappingTransactions.Outcome outcome =
                OverlappingTransactions.run(transactionManager, jdbcClient, cleanup, cleanup);

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
    }

    private Long newUser() {
        String name = "Cleanup " + UUID.randomUUID();
        return UserTestFixtures.createTestUserWithPreferences(userRepository, userPreferencesRepository,
                name, UUID.randomUUID() + "@example.com").getId();
    }

    private void insertAuthorization(String id, String accessTokenExpiresAt) {
        jdbcClient.sql("INSERT INTO oauth2_authorization (id, registered_client_id, principal_name, authorization_grant_type, "
                + "access_token_expires_at, created_at) VALUES (:id, 'client-1', 'subject-1', 'authorization_code', "
                + accessTokenExpiresAt + ", NOW() - INTERVAL '2 days')").param("id", id).update();
    }

    private void insertCounter(String key, String endsAt) {
        jdbcClient.sql("INSERT INTO rate_limit_counter (limiter_name, key_hash, attempts, expires_at) "
                + "VALUES ('test-limit', md5('" + key + "'), 1, " + endsAt + ")").update();
    }

    private void markUserDeleted(Long id, String deletedAt) {
        jdbcClient.sql("UPDATE user_information SET deleted_at = " + deletedAt + " WHERE id = :id")
                .param("id", id).update();
    }

    private void insertAdvertisement(String title, Long ownerId, String deletedAt) {
        jdbcClient.sql("INSERT INTO advertisement (title, created_by, deleted_at) VALUES (:title, :owner, " + deletedAt + ")")
                .param("title", title).param("owner", ownerId).update();
    }

    private void insertAttachment(String url, String deletedAt) {
        jdbcClient.sql("INSERT INTO attachment (entity_type, entity_id, url, filename, content_type, size, deleted_at) "
                        + "VALUES ('ADVERTISEMENT', 1, :url, 'file.jpg', 'image/jpeg', 1, " + deletedAt + ")")
                .param("url", url).update();
    }

    private long count(String table) {
        return jdbcClient.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private List<String> strings(String sql) {
        return jdbcClient.sql(sql).query(String.class).list();
    }
}
