package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.advertisement.entity.Advertisement;
import org.ost.advertisement.repository.AdvertisementRepository;
import org.ost.advertisement.services.AdvertisementService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.advertisement.dto.DeletedAdvertisementDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Two restores of one deleted advertisement that overlap in time: exactly one brings it back and the version rises once. */
@SpringBootTest(classes = {
        AdvertisementAutoConfiguration.class,
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AdvertisementRestoreRaceTest extends AbstractPostgresIntegrationTest {

    @Autowired private AdvertisementService advertisementService;
    @Autowired private AdvertisementRepository advertisementRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RepositoryTestSupport.MutableAuditorAware auditorAware;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    private Long actorId;

    @BeforeEach
    void cleanDatabaseAndCreateActor() {
        TestDataCleaner.cleanAll(jdbcClient);
        User actor = UserTestFixtures.createTestUser(userRepository, "Test Actor",
                "actor-" + UUID.randomUUID() + "@example.com");
        actorId = actor.getId();
        auditorAware.setCurrentUserId(actorId);
    }

    @Test
    void twoOverlappingRestores_exactlyOneReturnsTheOwnerAndTheVersionRisesOnce() {
        Advertisement saved = advertisementRepository.save(Advertisement.builder()
                .title("Race").description("d").adKind(AdKind.OFFER).build());
        advertisementRepository.softDelete(saved.getId(), actorId, saved.getVersion());
        long versionBefore = jdbcClient.sql("SELECT version FROM advertisement WHERE id = :id")
                .param("id", saved.getId()).query(Long.class).single();
        AtomicReference<Optional<DeletedAdvertisementDto>> firstResult = new AtomicReference<>();
        AtomicReference<Optional<DeletedAdvertisementDto>> secondResult = new AtomicReference<>();

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> firstResult.set(advertisementService.restore(saved.getId())),
                () -> secondResult.set(advertisementService.restore(saved.getId())));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(firstResult.get().isPresent() ^ secondResult.get().isPresent()).isTrue();
        assertThat(jdbcClient.sql("SELECT version FROM advertisement WHERE id = :id")
                .param("id", saved.getId()).query(Long.class).single()).isEqualTo(versionBefore + 1);
    }
}
