package org.ost.integrationtests.level1.providerprofile;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.platform.providerprofile.dto.ProviderProfileFilterDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The provider profile starter starts, creates its own schema and answers every read of its port without the user starter or its table. */
@SpringBootTest(classes = {
        ProviderProfileAutoConfiguration.class,
        RepositoryTestSupport.class
})
class ProviderProfileStarterIndependenceTest extends AbstractPostgresIntegrationTest {

    private static final long UNKNOWN_ID = 999_999L;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ProviderProfilePort providerProfilePort;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void contextStartsAndTheProviderProfileTableExistsWithoutTheUserStarter() {
        assertThat(jdbcClient.sql("SELECT to_regclass('provider_profile') IS NOT NULL").query(Boolean.class).single()).isTrue();
    }

    @Test
    void theProviderProfileTableHasNoForeignKey() {
        assertThat(jdbcClient.sql("SELECT count(*) FROM pg_constraint WHERE contype = 'f' AND conrelid = to_regclass('provider_profile')")
                .query(Long.class).single()).isZero();
    }

    @Test
    void everyReadAnswersWithoutTheUserTable() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            status.setRollbackOnly();
            // Hidden until the rollback, so a statement that names the table fails.
            jdbcClient.sql("ALTER TABLE IF EXISTS user_information RENAME TO user_information_hidden").update();
            Instant now = Instant.now();
            ProviderProfileFilterDto filter = ProviderProfileFilterDto.builder()
                    .kinds(Set.of(ProviderKind.MASTER)).createdAtStart(now).createdAtEnd(now).updatedAtStart(now).updatedAtEnd(now)
                    .build();
            Set<Long> unknown = Set.of(UNKNOWN_ID);

            assertThat(providerProfilePort.getFiltered(filter, 0, 20, Sort.by("id", "kind", "createdAt", "updatedAt"))).isEmpty();
            assertThat(providerProfilePort.count(filter)).isZero();
            assertThat(providerProfilePort.findById(UNKNOWN_ID)).isEmpty();
            assertThat(providerProfilePort.findByActorId(UNKNOWN_ID)).isEmpty();
            assertThat(providerProfilePort.findByIds(unknown)).isEmpty();
            assertThat(providerProfilePort.findByActorIds(unknown)).isEmpty();
            assertThat(providerProfilePort.findExistingIds(unknown)).isEmpty();
            assertThat(providerProfilePort.findOwnerIds(unknown)).isEmpty();
            assertThat(providerProfilePort.findCreationChannel(UNKNOWN_ID)).isEmpty();
        });
    }
}
