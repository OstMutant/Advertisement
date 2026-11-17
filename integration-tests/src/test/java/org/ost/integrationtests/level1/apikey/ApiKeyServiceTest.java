package org.ost.integrationtests.level1.apikey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.apikey.config.ApiKeyAutoConfiguration;
import org.ost.apikey.services.ApiKeyService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.apikey.dto.ApiKeySummaryDto;
import org.ost.platform.apikey.model.ApiKeyAlreadyRevokedException;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies ApiKeyService issue, resolve, list, revoke and delete behavior against real Postgres, with one seeded user per test. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        ApiKeyAutoConfiguration.class,
        RepositoryTestSupport.class
})
class ApiKeyServiceTest extends AbstractPostgresIntegrationTest {

    private static final int WAIT_SECONDS = 20;

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long userId;

    @BeforeEach
    void cleanDatabaseAndCreateUser() {
        TestDataCleaner.cleanAll(jdbcClient);
        User user = UserTestFixtures.createTestUser(userRepository, "Api Key Service Test User", "apikeysvc-" + UUID.randomUUID() + "@example.com");
        userId = user.getId();
    }

    @Test
    void create_thenResolveActorId_returnsTheSameUser() {
        String rawKey = apiKeyService.create(userId, "my key");

        Optional<Long> resolved = apiKeyService.resolveActorId(rawKey);

        assertThat(resolved).contains(userId);
    }

    @Test
    void resolveActorId_unknownKey_returnsEmpty() {
        assertThat(apiKeyService.resolveActorId("no-such-raw-key")).isEmpty();
    }

    @Test
    void resolveActorId_revokedKey_returnsEmpty() {
        String rawKey = apiKeyService.create(userId, "my key");
        Long keyId = apiKeyService.listForActor(userId, false).getFirst().id();

        apiKeyService.revoke(userId, keyId);

        assertThat(apiKeyService.resolveActorId(rawKey)).isEmpty();
    }

    @Test
    void listForActor_neverExposesHashOrRawKey() {
        apiKeyService.create(userId, "my key");

        List<ApiKeySummaryDto> keys = apiKeyService.listForActor(userId, false);

        assertThat(keys).hasSize(1);
        assertThat(keys.getFirst().keyPrefix()).hasSize(10);
        assertThat(keys.getFirst().label()).isEqualTo("my key");
    }

    @Test
    void listForActor_revokedKey_hiddenByDefault_shownWhenRequested() {
        apiKeyService.create(userId, "my key");
        Long keyId = apiKeyService.listForActor(userId, false).getFirst().id();
        apiKeyService.revoke(userId, keyId);

        assertThat(apiKeyService.listForActor(userId, false)).isEmpty();
        List<ApiKeySummaryDto> keys = apiKeyService.listForActor(userId, true);
        assertThat(keys).hasSize(1);
        assertThat(keys.getFirst().revokedAt()).isNotNull();
    }

    @Test
    void revoke_wrongOwner_leavesKeyActive() {
        String rawKey = apiKeyService.create(userId, "my key");
        Long keyId = apiKeyService.listForActor(userId, false).getFirst().id();
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Not The Owner", "svcnotowner-" + UUID.randomUUID() + "@example.com");

        assertThatThrownBy(() -> apiKeyService.revoke(otherUser.getId(), keyId)).isInstanceOf(NoSuchElementException.class);

        assertThat(apiKeyService.resolveActorId(rawKey)).contains(userId);
    }

    @Test
    void revoke_unknownKey_throwsNotFound() {
        assertThatThrownBy(() -> apiKeyService.revoke(userId, 999_999L)).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void revoke_alreadyRevoked_throwsAlreadyRevoked() {
        apiKeyService.create(userId, "my key");
        Long keyId = apiKeyService.listForActor(userId, false).getFirst().id();
        apiKeyService.revoke(userId, keyId);

        assertThatThrownBy(() -> apiKeyService.revoke(userId, keyId)).isInstanceOf(ApiKeyAlreadyRevokedException.class);
    }

    @Test
    void deleteAllForActor_removesOnlyThatActorsKeys() {
        apiKeyService.create(userId, "my key");
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Other User", "svcother-" + UUID.randomUUID() + "@example.com");
        apiKeyService.create(otherUser.getId(), "other key");

        apiKeyService.deleteAllForActor(userId);

        assertThat(apiKeyService.listForActor(userId, false)).isEmpty();
        assertThat(apiKeyService.listForActor(otherUser.getId(), false)).hasSize(1);
    }

    @Test
    void revoke_twoConcurrentCalls_exactlyOneRevokesAndTheOtherReportsAlreadyRevoked() throws Exception {
        apiKeyService.create(userId, "race key");
        Long keyId = apiKeyService.listForActor(userId, false).getFirst().id();
        CountDownLatch rowLocked = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            Future<?> holder = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                jdbcClient.sql("SELECT id FROM api_key WHERE id = :id FOR UPDATE").param("id", keyId).query(Long.class).single();
                rowLocked.countDown();
                awaitSessionsWaitingForALock(2);
            }));
            assertThat(rowLocked.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();

            Future<Optional<RuntimeException>> first = executor.submit(() -> outcomeOfRevoke(keyId));
            Future<Optional<RuntimeException>> second = executor.submit(() -> outcomeOfRevoke(keyId));
            holder.get(WAIT_SECONDS, TimeUnit.SECONDS);

            List<Optional<RuntimeException>> outcomes = List.of(first.get(WAIT_SECONDS, TimeUnit.SECONDS), second.get(WAIT_SECONDS, TimeUnit.SECONDS));
            assertThat(outcomes).filteredOn(Optional::isEmpty).hasSize(1);
            assertThat(outcomes).filteredOn(Optional::isPresent).singleElement()
                    .satisfies(failure -> assertThat(failure.orElseThrow()).isInstanceOf(ApiKeyAlreadyRevokedException.class));
        } finally {
            executor.shutdownNow();
        }
    }

    private Optional<RuntimeException> outcomeOfRevoke(Long keyId) {
        try {
            apiKeyService.revoke(userId, keyId);
            return Optional.empty();
        } catch (RuntimeException ex) {
            return Optional.of(ex);
        }
    }

    // Returns once the given number of sessions wait on a lock held by this one; fails when they never do.
    private void awaitSessionsWaitingForALock(int expected) {
        Instant deadline = Instant.now().plusSeconds(WAIT_SECONDS);
        while (jdbcClient.sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'")
                .query(Long.class).single() < expected) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("fewer than " + expected + " sessions are waiting for the row lock");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while waiting for the row lock", e);
            }
        }
    }
}
