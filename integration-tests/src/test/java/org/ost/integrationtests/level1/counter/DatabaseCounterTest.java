package org.ost.integrationtests.level1.counter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.counter.repository.CounterRepository;
import org.ost.counter.services.CounterService;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.counter.Counter;
import org.ost.platform.counter.CounterDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The database counter shares one limit between two services, gives exactly the maximum under overlap, stores no key in clear, restarts an expired window and refuses a name used twice. */
@SpringBootTest(classes = {
        CounterAutoConfiguration.class,
        RepositoryTestSupport.class
})
class DatabaseCounterTest extends AbstractPostgresIntegrationTest {

    private static final CounterDefinition LIMIT = new CounterDefinition("test-limit", Duration.ofMinutes(15));

    @Autowired private CounterRepository repository;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void twoServicesOnOneDatabase_shareTheLimit() {
        Counter first = new CounterService(repository).counter(LIMIT);
        Counter second = new CounterService(repository).counter(LIMIT);

        assertThat(first.tryIncrement("k", 1)).isTrue();

        assertThat(second.tryIncrement("k", 1)).isFalse();
        assertThat(second.count("k")).isEqualTo(1);
    }

    @Test
    void tryIncrement_insideATransactionThatRollsBack_leavesTheCountUnchanged() {
        Counter counter = new CounterService(repository).counter(LIMIT);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(counter.tryIncrement("k", 5)).isTrue();
            status.setRollbackOnly();
        });

        assertThat(counter.count("k")).isZero();
    }

    @Test
    void tryIncrement_manyThreadsAtOnce_exactlyTheMaximumSucceed() throws Exception {
        Counter counter = new CounterService(repository).counter(LIMIT);
        int threads = 8;
        int maximum = 3;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return counter.tryIncrement("shared", maximum);
                }));
            }
            start.countDown();
            int succeeded = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    succeeded++;
                }
            }

            assertThat(succeeded).isEqualTo(maximum);
            assertThat(counter.count("shared")).isEqualTo(maximum);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void tryIncrement_secondTransactionWhileTheFirstIsOpen_waitsAndThenIsRefused() {
        Counter counter = new CounterService(repository).counter(LIMIT);
        AtomicBoolean firstAdded = new AtomicBoolean();
        AtomicBoolean secondAdded = new AtomicBoolean();

        OverlappingTransactions.Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> firstAdded.set(counter.tryIncrement("k", 1)),
                () -> secondAdded.set(counter.tryIncrement("k", 1)));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(firstAdded).isTrue();
        assertThat(secondAdded).isFalse();
        assertThat(counter.count("k")).isEqualTo(1);
    }

    @Test
    void key_isNeverStoredInClear() {
        Counter counter = new CounterService(repository).counter(LIMIT);
        String key = "203.0.113.7|someone@example.com";

        counter.tryIncrement(key, 5);

        String stored = jdbcClient.sql("SELECT key_hash FROM rate_limit_counter").query(String.class).single();
        assertThat(stored).hasSize(64).doesNotContain("203.0.113.7").doesNotContain("someone");
    }

    @Test
    void expiredWindow_startsAgainFromOne() {
        Counter counter = new CounterService(repository).counter(LIMIT);
        counter.tryIncrement("k", 1);
        assertThat(counter.tryIncrement("k", 1)).isFalse();

        jdbcClient.sql("UPDATE rate_limit_counter SET expires_at = now() - INTERVAL '1 second'").update();

        assertThat(counter.count("k")).isZero();
        assertThat(counter.tryIncrement("k", 1)).isTrue();
        assertThat(counter.count("k")).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT expires_at > now() FROM rate_limit_counter").query(Boolean.class).single()).isTrue();
    }

    @Test
    void counter_nameLongerThanTheColumn_isRefused() {
        CounterDefinition tooLong = new CounterDefinition("x".repeat(101), Duration.ofMinutes(15));

        assertThatThrownBy(() -> new CounterService(repository).counter(tooLong))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("100");
    }

    @Test
    void counter_nameAlreadyIssued_isRefused() {
        CounterService service = new CounterService(repository);
        service.counter(LIMIT);

        assertThatThrownBy(() -> service.counter(LIMIT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-limit");
    }
}
