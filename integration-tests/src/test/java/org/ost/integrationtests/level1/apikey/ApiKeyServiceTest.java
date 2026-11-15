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

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies ApiKeyService issue, resolve, list, revoke and delete behavior against real Postgres, with one seeded user per test. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        ApiKeyAutoConfiguration.class,
        RepositoryTestSupport.class
})
class ApiKeyServiceTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private ApiKeyService apiKeyService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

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
}
