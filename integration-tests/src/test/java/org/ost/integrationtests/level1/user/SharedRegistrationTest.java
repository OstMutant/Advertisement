package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.spi.UserAccountPort;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** With the database counters on, a failed registration is counted, also when two of them overlap, concurrent registrations finish on a pool of two connections, and the port refuses a registration inside a caller's transaction. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        CounterAutoConfiguration.class,
        RepositoryTestSupport.class
}, properties = {
        "marketplace.rate-limit.shared=true",
        "marketplace.registration.max-per-hour=100000",
        "spring.datasource.hikari.maximum-pool-size=2"
})
class SharedRegistrationTest extends AbstractPostgresIntegrationTest {

    private static final String CLIENT_IP = "203.0.113.9";
    private static final int FAILED_REGISTRATIONS_ALLOWED = 5;
    private static final int CONCURRENT_SIGN_UPS = 8;
    private static final int WAIT_SECONDS = 20;
    private static final int BURST_SIZE = 10;

    @Autowired private UserService userService;
    @Autowired private UserAccountPort accountPort;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void duplicateEmail_failedAttemptsAreCounted_theLastOneIsRefused() {
        String email = "taken-" + UUID.randomUUID() + "@example.com";
        userService.register(signUp(email), CLIENT_IP);

        for (int attempt = 0; attempt < FAILED_REGISTRATIONS_ALLOWED; attempt++) {
            assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(DuplicateKeyException.class);
        }

        assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void twoOverlappingFailedRegistrations_forTheLastFreePlace_theSecondWaitsAndIsRefused() {
        String email = "overlap-" + UUID.randomUUID() + "@example.com";
        userService.register(signUp(email), CLIENT_IP);
        for (int attempt = 0; attempt < FAILED_REGISTRATIONS_ALLOWED - 1; attempt++) {
            assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(DuplicateKeyException.class);
        }

        Runnable first = () -> assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(DuplicateKeyException.class);
        Runnable second = () -> userService.register(signUp(email), CLIENT_IP);
        OverlappingTransactions.Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient, first, second);

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(TooManyAttemptsException.class);
        assertThat(outcome.secondWasBlocked()).isTrue();
    }

    @Test
    void register_emailOfASoftDeletedAccount_isTakenAndCounted() {
        String email = "deleted-" + UUID.randomUUID() + "@example.com";
        userService.register(signUp(email), CLIENT_IP);
        jdbcClient.sql("UPDATE user_information SET deleted_at = NOW() WHERE email = :email")
                .param("email", email)
                .update();

        for (int attempt = 0; attempt < FAILED_REGISTRATIONS_ALLOWED; attempt++) {
            assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(DuplicateKeyException.class);
        }

        assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void concurrentRegistrations_onTwoConnections_allFinish() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_SIGN_UPS);
        try {
            List<Future<?>> registrations = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_SIGN_UPS; i++) {
                String email = "concurrent-" + i + "-" + UUID.randomUUID() + "@example.com";
                String clientIp = "198.51.100." + i;
                registrations.add(executor.submit(() -> userService.register(signUp(email), clientIp)));
            }
            for (Future<?> registration : registrations) {
                registration.get(WAIT_SECONDS, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(jdbcClient.sql("SELECT COUNT(*) FROM user_information WHERE email LIKE 'concurrent-%'")
                .query(Long.class).single()).isEqualTo(CONCURRENT_SIGN_UPS);
    }

    @Test
    void register_insideACallersTransaction_isRefused() {
        String email = "wrapped-" + UUID.randomUUID() + "@example.com";

        assertThatThrownBy(() -> new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> accountPort.register(signUp(email), CLIENT_IP)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void failedRegistrationsSentAtOnce_forTheLastFreePlace_onlyOneIsAnsweredAsTaken() throws Exception {
        String email = "burst-" + UUID.randomUUID() + "@example.com";
        userService.register(signUp(email), CLIENT_IP);
        for (int attempt = 0; attempt < FAILED_REGISTRATIONS_ALLOWED - 1; attempt++) {
            assertThatThrownBy(() -> userService.register(signUp(email), CLIENT_IP)).isInstanceOf(DuplicateKeyException.class);
        }

        ExecutorService executor = Executors.newFixedThreadPool(BURST_SIZE);
        try {
            CountDownLatch startGate = new CountDownLatch(1);
            Callable<Throwable> attempt = () -> {
                startGate.await();
                try {
                    userService.register(signUp(email), CLIENT_IP);
                    return null;
                } catch (Throwable failure) {
                    return failure;
                }
            };
            List<Future<Throwable>> burst = new ArrayList<>();
            for (int i = 0; i < BURST_SIZE; i++) {
                burst.add(executor.submit(attempt));
            }
            startGate.countDown();
            List<Throwable> outcomes = new ArrayList<>();
            for (Future<Throwable> registration : burst) {
                outcomes.add(registration.get(WAIT_SECONDS, TimeUnit.SECONDS));
            }

            assertThat(outcomes).filteredOn(DuplicateKeyException.class::isInstance).hasSize(1);
            assertThat(outcomes).filteredOn(TooManyAttemptsException.class::isInstance).hasSize(BURST_SIZE - 1);
        } finally {
            executor.shutdownNow();
        }
    }

    private static SignUpDto signUp(String email) {
        SignUpDto signUp = new SignUpDto();
        signUp.setName("Shared Counter User");
        signUp.setEmail(email);
        signUp.setPassword("password123");
        return signUp;
    }
}
