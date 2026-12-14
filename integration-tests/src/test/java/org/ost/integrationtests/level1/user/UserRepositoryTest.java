package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.model.EmailAddress;
import org.ost.platform.user.model.Role;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.ost.platform.core.StaleWriteException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies {@code UserRepository} optimistic locking, that {@code updateProfile} cannot change email or password hash, that soft-deleted users are excluded from filters and from {@code findActiveById}, the lookup of ids by name (which keeps soft-deleted accounts), the soft delete row count, and the retention lookup {@code findIdsDeletedOlderThan}. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class UserRepositoryTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcClient jdbcClient;

    /** Cleans all tables via TestDataCleaner.cleanAll so foreign-key rows left by other domain test classes cannot break cleanup. */
    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    private User save(String name, String email, String passwordHash, Role role) {
        return userRepository.save(User.builder()
                .name(name)
                .email(email)
                .passwordHash(passwordHash)
                .role(role)
                .build());
    }

    @Test
    void save_staleVersion_throwsStaleWriteException() {
        User saved = save("Original Name", "user-" + UUID.randomUUID() + "@example.com", "hash-1", Role.USER);
        userRepository.save(User.builder()
                .id(saved.getId())
                .name("First update")
                .email(saved.getEmail())
                .passwordHash(saved.getPasswordHash())
                .role(saved.getRole())
                .createdAt(saved.getCreatedAt())
                .version(saved.getVersion())
                .build());

        User staleUpdate = User.builder()
                .id(saved.getId())
                .name("Stale update")
                .email(saved.getEmail())
                .passwordHash(saved.getPasswordHash())
                .role(saved.getRole())
                .createdAt(saved.getCreatedAt())
                .version(saved.getVersion())
                .build();

        assertThatThrownBy(() -> userRepository.save(staleUpdate))
                .isInstanceOf(StaleWriteException.class);
    }

    @Test
    void updateProfile_staleVersion_throwsStaleWriteException() {
        User saved = save("Original Name", "user-" + UUID.randomUUID() + "@example.com", "hash-1", Role.USER);

        UserProfileDto staleUpdate = new UserProfileDto(saved.getId(), "New Name", Role.MODERATOR,
                saved.getVersion() + 1);

        assertThatThrownBy(() -> userRepository.updateProfile(staleUpdate))
                .isInstanceOf(StaleWriteException.class);
    }

    @Test
    void updateProfile_currentVersion_succeedsAndUpdatesNameAndRole() {
        User saved = save("Original Name", "user-" + UUID.randomUUID() + "@example.com", "hash-1", Role.USER);

        UserProfileDto update = new UserProfileDto(saved.getId(), "New Name", Role.MODERATOR, saved.getVersion());
        userRepository.updateProfile(update);

        User reloaded = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("New Name");
        assertThat(reloaded.getRole()).isEqualTo(Role.MODERATOR);
        assertThat(reloaded.getVersion()).isEqualTo(saved.getVersion() + 1);
    }

    @Test
    void updateProfile_cannotAlterEmailOrPasswordHash() {
        String originalEmail = "user-" + UUID.randomUUID() + "@example.com";
        String originalPasswordHash = "original-hash";
        User saved = save("Original Name", originalEmail, originalPasswordHash, Role.USER);

        UserProfileDto update = new UserProfileDto(saved.getId(), "New Name", Role.MODERATOR, saved.getVersion());
        userRepository.updateProfile(update);

        User reloaded = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getEmail()).isEqualTo(originalEmail);
        assertThat(reloaded.getPasswordHash()).isEqualTo(originalPasswordHash);
    }

    @Test
    void findByEmail_matchesWhateverTheLetterCaseAndSpacesOfTheAddress() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        User saved = save("Case Test", email, "hash", Role.USER);

        assertThat(userRepository.findByEmail(new EmailAddress(" " + email.toUpperCase(Locale.ROOT) + " "))).map(User::getId).contains(saved.getId());
    }

    @Test
    void save_emailWithUpperCaseLetters_isRefusedByTheDatabase() {
        assertThatThrownBy(() -> save("Upper Case", "Upper-" + UUID.randomUUID() + "@example.com", "hash", Role.USER))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void save_emailFoldedByJavaWithNonAsciiLetters_isAcceptedByTheDatabase() {
        String email = new EmailAddress("ΟΔΟΣ-" + UUID.randomUUID() + "@example.com").value();

        User saved = save("Greek", email, "hash", Role.USER);

        assertThat(userRepository.findByEmail(new EmailAddress(email.toUpperCase(Locale.ROOT)))).map(User::getId).contains(saved.getId());
    }

    @Test
    void softDelete_setsDeletedAtAndDeletedBy_and_findByEmail_noLongerResolvesIt() {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        User saved = save("To Delete", email, "hash", Role.USER);
        User deleter = save("Deleter", "deleter-" + UUID.randomUUID() + "@example.com", "hash", Role.ADMIN);

        userRepository.softDelete(saved.getId(), deleter.getId());

        assertThat(userRepository.findByEmail(new EmailAddress(email))).isEmpty();
        assertThat(userRepository.findDeletedIds(new Long[] {saved.getId(), deleter.getId()}))
                .containsExactly(saved.getId());
    }

    @Test
    void findIdsByName_matchesAPartOfTheNameIgnoringCase_andKeepsSoftDeletedAccounts() {
        User active = save("Olena Master", "olena-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User deleted = save("Old OLENA", "old-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        save("Someone Else", "else-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        userRepository.softDelete(deleted.getId(), active.getId());

        assertThat(userRepository.findIdsByName("olena")).containsExactlyInAnyOrder(active.getId(), deleted.getId());
    }

    @Test
    void findActiveById_resolvesAnActiveUserAndNotASoftDeletedOne() {
        User active = save("Active", "active-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User deleted = save("Deleted", "deleted-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        userRepository.softDelete(deleted.getId(), active.getId());

        assertThat(userRepository.findActiveById(active.getId())).map(User::getId).contains(active.getId());
        assertThat(userRepository.findActiveById(deleted.getId())).isEmpty();
        assertThat(userRepository.findById(deleted.getId())).isPresent();
    }

    @Test
    void softDelete_returnsTheUpdatedRowCount_oneThenZeroForASecondDelete() {
        User user = save("To Delete", "user-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User deleter = save("Deleter", "deleter-" + UUID.randomUUID() + "@example.com", "hash", Role.ADMIN);

        assertThat(userRepository.softDelete(user.getId(), deleter.getId())).isEqualTo(1);
        assertThat(userRepository.softDelete(user.getId(), deleter.getId())).isZero();
    }

    @Test
    void findByFilter_excludesSoftDeletedUsers() {
        User active = save("Active", "active-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User deleted = save("Deleted", "deleted-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        userRepository.softDelete(deleted.getId(), active.getId());

        List<User> result = userRepository.findByFilter(UserFilterDto.empty(), PageRequest.of(0, 10, Sort.unsorted()));

        assertThat(result).extracting(User::getId).containsExactly(active.getId());
        assertThat(userRepository.countByFilter(UserFilterDto.empty())).isEqualTo(1L);
    }

    @Test
    void findByFilter_sortByCreatedAt_tiedRows_usesIdAsStableTiebreaker() {
        User first = save("First", "first-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User second = save("Second", "second-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        jdbcClient.sql("UPDATE user_information SET created_at = :ts WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource()
                        .addValue("ts", OffsetDateTime.now(ZoneOffset.UTC))
                        .addValue("ids", new Long[]{first.getId(), second.getId()}))
                .update();

        List<User> results = userRepository.findByFilter(UserFilterDto.empty(),
                PageRequest.of(0, 10, Sort.by(Sort.Order.asc(UserDto.Fields.createdAt))));

        assertThat(results).extracting(User::getId).containsExactly(second.getId(), first.getId());
    }

    @Test
    void findByFilter_sortByUpdatedAt_tiedRows_usesIdAsStableTiebreaker() {
        User first = save("First", "first-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User second = save("Second", "second-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        jdbcClient.sql("UPDATE user_information SET updated_at = :ts WHERE id = ANY(:ids)")
                .paramSource(new MapSqlParameterSource()
                        .addValue("ts", OffsetDateTime.now(ZoneOffset.UTC))
                        .addValue("ids", new Long[]{first.getId(), second.getId()}))
                .update();

        List<User> results = userRepository.findByFilter(UserFilterDto.empty(),
                PageRequest.of(0, 10, Sort.by(Sort.Order.asc(UserDto.Fields.updatedAt))));

        assertThat(results).extracting(User::getId).containsExactly(second.getId(), first.getId());
    }

    @Test
    void findIdsDeletedOlderThan_excludesRecentlyDeletedUsers() {
        User oldDeleted = save("Old", "old-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        User recentDeleted = save("Recent", "recent-" + UUID.randomUUID() + "@example.com", "hash", Role.USER);
        userRepository.softDelete(oldDeleted.getId(), oldDeleted.getId());
        userRepository.softDelete(recentDeleted.getId(), recentDeleted.getId());
        jdbcClient.sql("UPDATE user_information SET deleted_at = :deletedAt WHERE id = :id")
                .paramSource(new MapSqlParameterSource()
                        .addValue("deletedAt", OffsetDateTime.ofInstant(
                                Instant.now().minus(100, ChronoUnit.DAYS), ZoneOffset.UTC))
                        .addValue("id", oldDeleted.getId()))
                .update();

        List<Long> candidates = userRepository.findIdsDeletedOlderThan(90);

        assertThat(candidates).containsExactly(oldDeleted.getId());
    }
}
