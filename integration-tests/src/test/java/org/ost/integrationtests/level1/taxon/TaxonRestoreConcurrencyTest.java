package org.ost.integrationtests.level1.taxon;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.taxon.entities.Taxon;
import org.ost.taxon.repository.TaxonRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Two sessions restoring the same deleted taxon at once: the one that waits for the row changes nothing and the version grows once. */
@SpringBootTest(classes = {
        TaxonAutoConfiguration.class,
        RepositoryTestSupport.class
})
class TaxonRestoreConcurrencyTest extends AbstractPostgresIntegrationTest {

    private static final int WAIT_SECONDS = 20;

    @Autowired private TaxonRepository taxonRepository;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void restore_whileAnotherSessionRestoresTheSameTaxon_theWaitingSessionChangesNothing() throws Exception {
        Taxon taxon = taxonRepository.save(Taxon.builder().type(TaxonType.CATEGORY).code("restore-race").build());
        taxonRepository.softDelete(taxon.getId(), null, taxon.getVersion());
        long versionAfterDelete = taxonRepository.findById(taxon.getId()).orElseThrow().getVersion();
        CountDownLatch firstHoldsTheRow = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                int changed = taxonRepository.restore(taxon.getId());
                firstHoldsTheRow.countDown();
                awaitSessionWaitingForARowLock();
                return changed;
            }));
            assertThat(firstHoldsTheRow.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();

            Future<Integer> second = executor.submit(() ->
                    new TransactionTemplate(transactionManager).execute(status -> taxonRepository.restore(taxon.getId())));

            assertThat(first.get(WAIT_SECONDS, TimeUnit.SECONDS)).isEqualTo(1);
            assertThat(second.get(WAIT_SECONDS, TimeUnit.SECONDS)).isZero();
        } finally {
            executor.shutdownNow();
        }

        assertThat(taxonRepository.findById(taxon.getId()).orElseThrow().getVersion()).isEqualTo(versionAfterDelete + 1);
    }

    // Returns once another session waits on a lock held by this one; fails when none ever does, i.e. when the update does not touch the same row.
    private void awaitSessionWaitingForARowLock() {
        Instant deadline = Instant.now().plusSeconds(WAIT_SECONDS);
        while (jdbcClient.sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'")
                .query(Long.class).single() == 0) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("no session is waiting for the row lock");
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
