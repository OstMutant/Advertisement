package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.Test;
import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.platform.advertisement.dto.AdvertisementFilterDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The advertisement starter starts, creates its own schema and answers every read of its port without the user starter or its table. */
@SpringBootTest(classes = {
        AdvertisementAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AdvertisementStarterIndependenceTest extends AbstractPostgresIntegrationTest {

    private static final long UNKNOWN_ID = 999_999L;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private AdvertisementPort advertisementPort;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void contextStartsAndTheAdvertisementTableExistsWithoutTheUserStarter() {
        assertThat(jdbcClient.sql("SELECT to_regclass('advertisement') IS NOT NULL").query(Boolean.class).single()).isTrue();
    }

    @Test
    void theAdvertisementTableHasNoForeignKey() {
        assertThat(jdbcClient.sql("SELECT count(*) FROM pg_constraint WHERE contype = 'f' AND conrelid = to_regclass('advertisement')")
                .query(Long.class).single()).isZero();
    }

    @Test
    void everyReadAnswersWithoutTheUserTable() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            // Hidden until the rollback, so a statement that names the table fails.
            jdbcClient.sql("ALTER TABLE IF EXISTS user_information RENAME TO user_information_hidden").update();
            Instant now = Instant.now();
            AdvertisementFilterDto filter = AdvertisementFilterDto.builder()
                    .title("a").createdAtStart(now).createdAtEnd(now).updatedAtStart(now).updatedAtEnd(now)
                    .adKinds(Set.of(AdKind.OFFER)).build();
            Set<Long> unknown = Set.of(UNKNOWN_ID);

            assertThat(advertisementPort.getFiltered(filter, 0, 20, Sort.by("id", "title", "description", "createdAt", "updatedAt"))).isEmpty();
            assertThat(advertisementPort.count(filter)).isZero();
            assertThat(advertisementPort.findById(UNKNOWN_ID)).isEmpty();
            assertThat(advertisementPort.findExistingIds(unknown)).isEmpty();
            assertThat(advertisementPort.findByCreator(UNKNOWN_ID)).isEmpty();
            assertThat(advertisementPort.findOwnerIds(unknown)).isEmpty();
            assertThat(advertisementPort.findCreationChannel(UNKNOWN_ID)).isEmpty();
        });
    }
}
