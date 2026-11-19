package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.model.EmailAddress;
import org.ost.platform.user.model.Role;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.ost.user.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Two sign-ups on an empty table are serialized: the one that waits sees the first user and is not promoted to administrator. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class UserRegistrationRaceTest extends AbstractPostgresIntegrationTest {

    private static final int WAIT_SECONDS = 20;

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void register_whileAnotherFirstRegistrationIsInFlight_waitsForItAndBecomesAUser() throws Exception {
        String waitingEmail = "waiting-" + UUID.randomUUID() + "@example.com";
        CountDownLatch lockHeld = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> firstRegistration = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                userRepository.lockRegistrations();
                assertThat(userRepository.countByFilter(UserFilterDto.empty())).isZero();
                lockHeld.countDown();
                awaitRegistrationWaitingForTheLock();
                userRepository.save(User.builder().name("First").email("first-" + UUID.randomUUID() + "@example.com")
                        .passwordHash("hash").role(Role.ADMIN).build());
            }));
            assertThat(lockHeld.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();

            Future<?> waitingRegistration = executor.submit(() -> userService.register(signUp(waitingEmail), "203.0.113.7"));

            firstRegistration.get(WAIT_SECONDS, TimeUnit.SECONDS);
            waitingRegistration.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(userRepository.findByEmail(new EmailAddress(waitingEmail)).orElseThrow().getRole()).isEqualTo(Role.USER);
    }

    // Returns once another session is blocked on an advisory lock; fails when none ever is, i.e. when registrations are not serialized.
    private void awaitRegistrationWaitingForTheLock() {
        Instant deadline = Instant.now().plusSeconds(WAIT_SECONDS);
        while (jdbcClient.sql("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted").query(Long.class).single() == 0) {
            if (Instant.now().isAfter(deadline)) {
                throw new AssertionError("no registration is waiting for the registration lock");
            }
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError("interrupted while waiting for the registration lock", e);
            }
        }
    }

    private static SignUpDto signUp(String email) {
        SignUpDto signUp = new SignUpDto();
        signUp.setName("Waiting User");
        signUp.setEmail(email);
        signUp.setPassword("password123");
        return signUp;
    }
}
