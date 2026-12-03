package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.user.spi.UserIdentityPort;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.repository.UserRepository;
import org.ost.user.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies the external identity mapping: resolving, creating a subject once (also concurrently), refusing duplicates, and removal with the account. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class UserExternalIdentityRepositoryTest extends AbstractPostgresIntegrationTest {

    private static final String ISSUER = "https://issuer.example";
    private static final String OTHER_ISSUER = "https://other-issuer.example";

    @Autowired private UserIdentityPort identityPort;
    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private Long newUser() {
        return UserTestFixtures.createTestUser(userRepository, "Identity User", "identity-" + UUID.randomUUID() + "@example.com").getId();
    }

    private long identityRows(Long actorId) {
        return jdbcClient.sql("SELECT count(*) FROM user_external_identity WHERE actor_id = :actorId")
                .paramSource(new MapSqlParameterSource("actorId", actorId))
                .query(Long.class)
                .single();
    }

    @Test
    void findActorId_linkedPair_returnsTheAccount() {
        Long actorId = newUser();

        identityPort.link(ISSUER, "subject-1", actorId);

        assertThat(identityPort.findActorId(ISSUER, "subject-1")).contains(actorId);
    }

    @Test
    void findActorId_unknownPair_isEmpty() {
        identityPort.link(ISSUER, "subject-1", newUser());

        assertThat(identityPort.findActorId(ISSUER, "subject-2")).isEmpty();
        assertThat(identityPort.findActorId(OTHER_ISSUER, "subject-1")).isEmpty();
    }

    @Test
    void subjectFor_calledTwice_createsOneRandomSubject() {
        Long actorId = newUser();

        String first = identityPort.subjectFor(ISSUER, actorId);
        String second = identityPort.subjectFor(ISSUER, actorId);

        assertThat(UUID.fromString(first)).hasToString(first);
        assertThat(second).isEqualTo(first);
        assertThat(identityRows(actorId)).isEqualTo(1);
        assertThat(identityPort.findActorId(ISSUER, first)).contains(actorId);
    }

    @Test
    void subjectFor_twoConcurrentCalls_returnOneSubjectAndLeaveOneRow() {
        Long actorId = newUser();
        AtomicReference<String> first = new AtomicReference<>();
        AtomicReference<String> second = new AtomicReference<>();

        Outcome outcome = OverlappingTransactions.run(transactionManager, jdbcClient,
                () -> first.set(identityPort.subjectFor(ISSUER, actorId)),
                () -> second.set(identityPort.subjectFor(ISSUER, actorId)));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isNull();
        assertThat(outcome.secondWasBlocked()).isTrue();
        assertThat(second.get()).isEqualTo(first.get());
        assertThat(identityRows(actorId)).isEqualTo(1);
    }

    @Test
    void link_duplicatePair_fails() {
        Long actorId = newUser();
        Long otherActorId = newUser();
        identityPort.link(ISSUER, "subject-1", actorId);

        assertThatThrownBy(() -> identityPort.link(ISSUER, "subject-1", otherActorId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void link_secondSubjectOfTheSameIssuer_fails() {
        Long actorId = newUser();
        identityPort.link(ISSUER, "subject-1", actorId);

        assertThatThrownBy(() -> identityPort.link(ISSUER, "subject-2", actorId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void subjectFor_secondIssuer_createsASecondRow() {
        Long actorId = newUser();

        String first = identityPort.subjectFor(ISSUER, actorId);
        String second = identityPort.subjectFor(OTHER_ISSUER, actorId);

        assertThat(second).isNotEqualTo(first);
        assertThat(identityRows(actorId)).isEqualTo(2);
    }

    @Test
    void findActorId_rowLinkedToADeletedAccount_isEmpty() {
        Long actorId = newUser();
        userService.delete(actorId, actorId);

        identityPort.link(ISSUER, "subject-1", actorId);

        assertThat(identityPort.findActorId(ISSUER, "subject-1")).isEmpty();
    }

    @Test
    void delete_removesTheIdentitiesOfThatAccountOnly() {
        Long actorId = newUser();
        Long otherActorId = newUser();
        identityPort.subjectFor(ISSUER, actorId);
        identityPort.subjectFor(OTHER_ISSUER, actorId);
        identityPort.subjectFor(ISSUER, otherActorId);

        userService.delete(actorId, otherActorId);

        assertThat(identityRows(actorId)).isZero();
        assertThat(identityRows(otherActorId)).isEqualTo(1);
    }

    @Test
    void purge_removesTheIdentitiesOfTheAccount() {
        Long actorId = newUser();
        userService.delete(actorId, actorId);
        identityPort.link(ISSUER, "subject-1", actorId);

        userService.purge(Set.of(actorId));

        assertThat(identityRows(actorId)).isZero();
    }
}
