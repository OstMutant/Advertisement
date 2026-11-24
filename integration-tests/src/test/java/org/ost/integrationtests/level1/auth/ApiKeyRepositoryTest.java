package org.ost.integrationtests.level1.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.auth.apikey.entity.ApiKey;
import org.ost.auth.apikey.repository.ApiKeyRepository;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies ApiKeyRepository key lookup, ownership filtering, revocation, the once-a-minute last-used touch and bulk delete against real Postgres, with one seeded user per test. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        AuthAutoConfiguration.class,
        RepositoryTestSupport.class
})
class ApiKeyRepositoryTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

    private Long userId;

    @BeforeEach
    void cleanDatabaseAndCreateUser() {
        TestDataCleaner.cleanAll(jdbcClient);
        User user = UserTestFixtures.createTestUser(userRepository, "Api Key Test User", "apikey-" + UUID.randomUUID() + "@example.com");
        userId = user.getId();
    }

    private ApiKey saveKey(String keyHash) {
        return apiKeyRepository.save(ApiKey.builder()
                .actorId(userId)
                .keyHash(keyHash)
                .keyPrefix(keyHash.substring(0, 10))
                .label("test key")
                .build());
    }

    @Test
    void findActiveByKeyHash_activeKey_returnsIt() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());

        Optional<ApiKey> found = apiKeyRepository.findActiveByKeyHash(saved.getKeyHash());

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
    }

    @Test
    void findActiveByKeyHash_revokedKey_returnsEmpty() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        apiKeyRepository.revoke(userId, saved.getId());

        assertThat(apiKeyRepository.findActiveByKeyHash(saved.getKeyHash())).isEmpty();
    }

    @Test
    void findActiveByKeyHash_unknownHash_returnsEmpty() {
        assertThat(apiKeyRepository.findActiveByKeyHash("no-such-hash")).isEmpty();
    }

    @Test
    void findByIdAndActorId_ownedKey_returnsIt() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());

        Optional<ApiKey> found = apiKeyRepository.findByIdAndActorId(saved.getId(), userId);

        assertThat(found).isPresent();
        assertThat(found.get().getId()).isEqualTo(saved.getId());
    }

    @Test
    void findByIdAndActorId_wrongOwner_returnsEmpty() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Not The Owner", "notowner-" + UUID.randomUUID() + "@example.com");

        assertThat(apiKeyRepository.findByIdAndActorId(saved.getId(), otherUser.getId())).isEmpty();
    }

    @Test
    void findByActorId_returnsOnlyThatUsersKeys() {
        saveKey("hash-" + UUID.randomUUID());
        saveKey("hash-" + UUID.randomUUID());
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Other User", "other-" + UUID.randomUUID() + "@example.com");
        apiKeyRepository.save(ApiKey.builder()
                .actorId(otherUser.getId())
                .keyHash("hash-" + UUID.randomUUID())
                .keyPrefix("otherprefix")
                .build());

        List<ApiKey> keys = apiKeyRepository.findByActorId(userId);

        assertThat(keys).hasSize(2);
        assertThat(keys).allMatch(k -> k.getActorId().equals(userId));
    }

    @Test
    void revoke_ownedKey_setsRevokedAt() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());

        apiKeyRepository.revoke(userId, saved.getId());

        ApiKey reloaded = apiKeyRepository.findByActorId(userId).getFirst();
        assertThat(reloaded.getRevokedAt()).isNotNull();
    }

    @Test
    void revoke_calledTwice_isIdempotent() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());

        apiKeyRepository.revoke(userId, saved.getId());
        apiKeyRepository.revoke(userId, saved.getId());

        assertThat(apiKeyRepository.findByActorId(userId).getFirst().getRevokedAt()).isNotNull();
    }

    @Test
    void revoke_wrongOwner_doesNotRevoke() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Not The Owner", "notowner-" + UUID.randomUUID() + "@example.com");

        apiKeyRepository.revoke(otherUser.getId(), saved.getId());

        assertThat(apiKeyRepository.findActiveByKeyHash(saved.getKeyHash())).isPresent();
    }

    @Test
    void touchLastUsed_setsTimestamp() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        assertThat(saved.getLastUsedAt()).isNull();

        apiKeyRepository.touchLastUsed(saved.getId());

        assertThat(apiKeyRepository.findByActorId(userId).getFirst().getLastUsedAt()).isNotNull();
    }

    @Test
    void touchLastUsed_secondTouchWithinAMinute_keepsTheFirstTimestamp() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        apiKeyRepository.touchLastUsed(saved.getId());
        var first = apiKeyRepository.findByActorId(userId).getFirst().getLastUsedAt();

        apiKeyRepository.touchLastUsed(saved.getId());

        assertThat(apiKeyRepository.findByActorId(userId).getFirst().getLastUsedAt()).isEqualTo(first);
    }

    @Test
    void touchLastUsed_valueOlderThanAMinute_isUpdated() {
        ApiKey saved = saveKey("hash-" + UUID.randomUUID());
        jdbcClient.sql("UPDATE api_key SET last_used_at = NOW() - INTERVAL '2 minutes' WHERE id = :id")
                .param("id", saved.getId()).update();
        var stale = apiKeyRepository.findByActorId(userId).getFirst().getLastUsedAt();

        apiKeyRepository.touchLastUsed(saved.getId());

        assertThat(apiKeyRepository.findByActorId(userId).getFirst().getLastUsedAt()).isAfter(stale);
    }

    @Test
    void deleteAllForActor_removesOnlyThatActorsKeys() {
        saveKey("hash-" + UUID.randomUUID());
        saveKey("hash-" + UUID.randomUUID());
        User otherUser = UserTestFixtures.createTestUser(userRepository, "Other User", "other-" + UUID.randomUUID() + "@example.com");
        apiKeyRepository.save(ApiKey.builder()
                .actorId(otherUser.getId())
                .keyHash("hash-" + UUID.randomUUID())
                .keyPrefix("otherprefix")
                .build());

        apiKeyRepository.deleteAllForActor(userId);

        assertThat(apiKeyRepository.findByActorId(userId)).isEmpty();
        assertThat(apiKeyRepository.findByActorId(otherUser.getId())).hasSize(1);
    }
}
