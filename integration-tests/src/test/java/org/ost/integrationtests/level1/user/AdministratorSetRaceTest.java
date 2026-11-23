package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.integrationtests.support.OverlappingTransactions;
import org.ost.integrationtests.support.OverlappingTransactions.Outcome;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.core.LastAdministratorException;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.model.Role;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.ost.user.services.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Deleting or demoting an administrator is refused when it would leave none, also when two administrators remove each other at the same time. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class AdministratorSetRaceTest extends AbstractPostgresIntegrationTest {

    @Autowired private UserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcClient jdbcClient;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private User newUser(String name, Role role) {
        return UserTestFixtures.createTestUser(userRepository, name, name.toLowerCase().replace(' ', '-') + "-" + UUID.randomUUID() + "@example.com", role);
    }

    private long activeAdministrators() {
        return jdbcClient.sql("SELECT count(*) FROM user_information WHERE role = 'ADMIN' AND deleted_at IS NULL").query(Long.class).single();
    }

    private Outcome overlap(Runnable first, Runnable second) {
        return OverlappingTransactions.run(transactionManager, jdbcClient, first, second);
    }

    private static UserProfileDto asRole(User user, Role role) {
        return new UserProfileDto(user.getId(), user.getName(), role, user.getVersion());
    }

    @Test
    void twoAdministratorsDeletingEachOther_leaveExactlyOne() {
        User first = newUser("First Admin", Role.ADMIN);
        User second = newUser("Second Admin", Role.ADMIN);

        Outcome outcome = overlap(
                () -> userService.delete(second.getId(), first.getId()),
                () -> userService.delete(first.getId(), second.getId()));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(LastAdministratorException.class);
        assertThat(activeAdministrators()).isEqualTo(1);
    }

    @Test
    void twoAdministratorsDemotingEachOther_leaveExactlyOne() {
        User first = newUser("First Admin", Role.ADMIN);
        User second = newUser("Second Admin", Role.ADMIN);

        Outcome outcome = overlap(
                () -> userService.save(asRole(second, Role.USER), first.getId()),
                () -> userService.save(asRole(first, Role.USER), second.getId()));

        assertThat(outcome.first()).isNull();
        assertThat(outcome.second()).isInstanceOf(LastAdministratorException.class);
        assertThat(activeAdministrators()).isEqualTo(1);
    }

    @Test
    void theOnlyAdministrator_cannotBeDeleted() {
        User admin = newUser("Only Admin", Role.ADMIN);
        User other = newUser("Other User", Role.USER);

        assertThatThrownBy(() -> userService.delete(admin.getId(), other.getId())).isInstanceOf(LastAdministratorException.class);

        assertThat(activeAdministrators()).isEqualTo(1);
    }

    @Test
    void theOnlyAdministrator_cannotBeDemoted() {
        User admin = newUser("Only Admin", Role.ADMIN);
        User other = newUser("Other User", Role.USER);

        assertThatThrownBy(() -> userService.save(asRole(admin, Role.MODERATOR), other.getId())).isInstanceOf(LastAdministratorException.class);

        assertThat(userRepository.findActiveById(admin.getId()).orElseThrow().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void anAdministrator_canBeDeletedOrDemotedWhileAnotherRemains() {
        User kept = newUser("Kept Admin", Role.ADMIN);
        User deleted = newUser("Deleted Admin", Role.ADMIN);
        User demoted = newUser("Demoted Admin", Role.ADMIN);

        userService.delete(deleted.getId(), kept.getId());
        userService.save(asRole(demoted, Role.MODERATOR), kept.getId());

        assertThat(activeAdministrators()).isEqualTo(1);
        assertThat(userRepository.findActiveById(demoted.getId()).orElseThrow().getRole()).isEqualTo(Role.MODERATOR);
    }

    @Test
    void aNonAdministrator_canBeDeletedEvenWhenNoAdministratorExists() {
        User user = newUser("Plain User", Role.USER);

        userService.delete(user.getId(), user.getId());

        assertThat(userRepository.findActiveById(user.getId())).isEmpty();
    }

    @Test
    void aRoleChangeThatKeepsAnAdministrator_isAllowed() {
        User admin = newUser("Only Admin", Role.ADMIN);

        userService.save(new UserProfileDto(admin.getId(), "Renamed Admin", Role.ADMIN, admin.getVersion()), admin.getId());

        assertThat(userRepository.findActiveById(admin.getId()).orElseThrow().getName()).isEqualTo("Renamed Admin");
    }
}
