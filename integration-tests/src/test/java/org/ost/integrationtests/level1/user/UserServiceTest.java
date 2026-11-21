package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.dto.UserSnapshotDto;
import org.ost.platform.user.model.Role;
import org.ost.user.config.RegistrationProperties;
import org.ost.user.entity.User;
import org.ost.user.repository.UserPreferencesRepository;
import org.ost.user.repository.UserRepository;
import org.ost.user.services.UserPreferencesService;
import org.ost.user.services.UserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verifies the registration rate limits (failed duplicates and the hourly cap of successful registrations) and the administrator promotion by the configured address or, with none configured, of the first user in {@code UserService.register}, and that {@code delete} and {@code save} refuse a soft-deleted user without a second audit entry. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String CLIENT_IP = "203.0.113.1";

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserPreferencesRepository preferencesRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private UserPreferencesService preferencesService;

    @Mock
    private AuditPort auditPort;

    private ObjectProvider<AuditPort> auditPortProvider;

    private UserService userService;

    private ComponentFactory<AuditPort> auditPortFactoryUnderTest;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        auditPortProvider = mock(ObjectProvider.class);
        ComponentFactory<AuditPort> auditPortFactory = new ComponentFactory<>(auditPortProvider);
        auditPortFactoryUnderTest = auditPortFactory;
        userService = new UserService(userRepository, preferencesRepository, passwordEncoder, preferencesService, auditPortFactory, new RegistrationProperties("", 10));
        lenient().when(userRepository.countByFilter(UserFilterDto.empty())).thenReturn(5L);
        lenient().when(passwordEncoder.encode(org.mockito.ArgumentMatchers.anyString())).thenReturn("encoded");
    }

    private void stubAuditPortAvailable() {
        doAnswer(inv -> {
            Consumer<AuditPort> consumer = inv.getArgument(0);
            consumer.accept(auditPort);
            return null;
        }).when(auditPortProvider).ifAvailable(any());
    }

    private static SignUpDto signUpDto(String email) {
        SignUpDto dto = new SignUpDto();
        dto.setName("Test User");
        dto.setEmail(email);
        dto.setPassword("password123");
        return dto;
    }

    // doReturn/doThrow instead of when(...): when(...) would invoke the mock and re-trigger the previously stubbed throw.
    private void stubSaveSucceeds() {
        doReturn(User.builder().id(1L).build()).when(userRepository).save(any());
    }

    private void stubSaveThrowsDuplicateKey() {
        doThrow(new DuplicateKeyException("email already exists")).when(userRepository).save(any());
    }

    @Test
    void delete_userAlreadySoftDeleted_throwsNotFoundAndWritesNothing() {
        when(userRepository.findActiveById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.delete(5L, 9L)).isInstanceOf(NoSuchElementException.class);

        verify(userRepository, never()).softDelete(any(), any());
        verify(auditPort, never()).captureDeletion(any(), any(), any());
    }

    @Test
    void delete_rowSoftDeletedByAnotherSessionMeanwhile_throwsNotFoundAndCapturesNoDeletion() {
        when(userRepository.findActiveById(5L)).thenReturn(Optional.of(activeUser(5L)));
        when(userRepository.softDelete(5L, 9L)).thenReturn(0);

        assertThatThrownBy(() -> userService.delete(5L, 9L)).isInstanceOf(NoSuchElementException.class);

        verify(auditPort, never()).captureDeletion(any(), any(), any());
    }

    @Test
    void save_softDeletedUser_throwsNotFoundAndUpdatesNothing() {
        when(userRepository.findActiveById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.save(new UserProfileDto(5L, "New Name", Role.USER, 0L), 9L))
                .isInstanceOf(NoSuchElementException.class);

        verify(userRepository, never()).updateProfile(any());
    }

    private static User activeUser(Long id) {
        return User.builder().id(id).name("Name").email("name@example.com").role(Role.USER).build();
    }

    @Test
    void register_success_savesUser() {
        stubSaveSucceeds();
        userService.register(signUpDto("new@example.com"), CLIENT_IP);
        verify(userRepository, times(1)).save(any());
    }

    private UserService serviceWithBootstrapAdmin(String bootstrapAdminEmail) {
        return new UserService(userRepository, preferencesRepository, passwordEncoder, preferencesService,
                auditPortFactoryUnderTest, new RegistrationProperties(bootstrapAdminEmail, 10));
    }

    private UserService serviceWithHourlyLimit(int maxPerHour) {
        return new UserService(userRepository, preferencesRepository, passwordEncoder, preferencesService,
                auditPortFactoryUnderTest, new RegistrationProperties("", maxPerHour));
    }

    @Test
    void register_hourlyLimitReached_refusesAndSavesNothingMore() {
        stubSaveSucceeds();
        UserService limited = serviceWithHourlyLimit(2);
        limited.register(signUpDto("a1@example.com"), CLIENT_IP);
        limited.register(signUpDto("a2@example.com"), CLIENT_IP);

        assertThatThrownBy(() -> limited.register(signUpDto("a3@example.com"), CLIENT_IP))
                .isInstanceOf(TooManyAttemptsException.class);

        verify(userRepository, times(2)).save(any());
    }

    @Test
    void register_hourlyLimitReached_otherAddressIsNotRefused() {
        stubSaveSucceeds();
        UserService limited = serviceWithHourlyLimit(1);
        limited.register(signUpDto("b1@example.com"), CLIENT_IP);

        limited.register(signUpDto("b2@example.com"), "198.51.100.9");

        verify(userRepository, times(2)).save(any());
    }

    @Test
    void register_failedDuplicate_doesNotUseUpTheHourlyQuota() {
        UserService limited = serviceWithHourlyLimit(1);
        stubSaveThrowsDuplicateKey();
        assertThatThrownBy(() -> limited.register(signUpDto("taken@example.com"), CLIENT_IP))
                .isInstanceOf(DuplicateKeyException.class);
        stubSaveSucceeds();

        limited.register(signUpDto("fresh@example.com"), CLIENT_IP);

        verify(userRepository, times(2)).save(any());
    }

    @Test
    void register_configuredAdminEmail_becomesAdministratorEvenWhenAccountsExist() {
        stubSaveSucceeds();

        serviceWithBootstrapAdmin("Boss@Example.com").register(signUpDto(" boss@example.com "), CLIENT_IP);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void register_otherEmailThanConfiguredAdmin_becomesUserEvenOnEmptyTable() {
        stubSaveSucceeds();
        lenient().when(userRepository.countByFilter(UserFilterDto.empty())).thenReturn(0L);

        serviceWithBootstrapAdmin("boss@example.com").register(signUpDto("someone@example.com"), CLIENT_IP);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void register_noConfiguredAdminEmail_firstUserBecomesAdministrator() {
        stubSaveSucceeds();
        when(userRepository.countByFilter(UserFilterDto.empty())).thenReturn(0L);

        userService.register(signUpDto("first@example.com"), CLIENT_IP);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void register_mixedCaseEmailWithSpaces_isStoredTrimmedAndLowerCased() {
        stubSaveSucceeds();

        userService.register(signUpDto("  Mixed.Case@Example.COM "), CLIENT_IP);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("mixed.case@example.com");
    }

    @Test
    void register_passwordWithEdgeSpaces_isHashedAsTyped() {
        stubSaveSucceeds();
        SignUpDto dto = signUpDto("edge@example.com");
        dto.setPassword(" secret1 ");

        userService.register(dto, CLIENT_IP);

        verify(passwordEncoder).encode(" secret1 ");
    }

    @Test
    void register_duplicateEmail_incrementsAttemptsAndPropagatesException() {
        stubSaveThrowsDuplicateKey();
        assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void register_thresholdReached_throwsTooManyAttemptsException_beforeAttemptingSave() {
        stubSaveThrowsDuplicateKey();

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                .isInstanceOf(TooManyAttemptsException.class);
        verify(userRepository, times(5)).save(any());
    }

    @Test
    void register_successAfterDuplicateKeyFailures_doesNotResetAttempts() {
        stubSaveThrowsDuplicateKey();
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                    .isInstanceOf(DuplicateKeyException.class);
        }

        stubSaveSucceeds();
        userService.register(signUpDto("fresh@example.com"), CLIENT_IP);

        // A successful registration does not reset the IP's counter, so 2 more failures (total 5) block the next attempt.
        stubSaveThrowsDuplicateKey();
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                    .isInstanceOf(DuplicateKeyException.class);
        }
        assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), CLIENT_IP))
                .isInstanceOf(TooManyAttemptsException.class);
    }

    @Test
    void register_differentIpsTrackedSeparately() {
        stubSaveThrowsDuplicateKey();
        String blockedIp = "203.0.113.9";
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), blockedIp))
                    .isInstanceOf(DuplicateKeyException.class);
        }
        assertThatThrownBy(() -> userService.register(signUpDto("taken@example.com"), blockedIp))
                .isInstanceOf(TooManyAttemptsException.class);

        // A different IP must not be affected by blockedIp's attempts.
        stubSaveSucceeds();
        userService.register(signUpDto("new@example.com"), CLIENT_IP);
    }

    @Test
    void delete_softDeletesAndCapturesDeletionWithPreDeleteSnapshot() {
        Long userId = 42L;
        Long actorId = 10L;
        User before = User.builder().id(userId).name("Deleted User").email("gone@example.com")
                .role(Role.USER).build();
        when(userRepository.findActiveById(userId)).thenReturn(Optional.of(before));
        when(userRepository.softDelete(userId, actorId)).thenReturn(1);
        stubAuditPortAvailable();

        userService.delete(userId, actorId);

        verify(userRepository).softDelete(userId, actorId);
        verify(userRepository, never()).deleteById(any());
        ArgumentCaptor<AuditableSnapshot> snapshotCaptor = ArgumentCaptor.forClass(AuditableSnapshot.class);
        verify(auditPort, times(1)).captureDeletion(eq(userId), snapshotCaptor.capture(), eq(actorId));
        assertThat(((UserSnapshotDto) snapshotCaptor.getValue()).name()).isEqualTo("Deleted User");
    }

    @Test
    void findIdsDeletedOlderThan_returnsCandidateIds() {
        when(userRepository.findIdsDeletedOlderThan(90)).thenReturn(List.of(1L, 2L, 3L));

        assertThat(userService.findIdsDeletedOlderThan(90)).isEqualTo(Set.of(1L, 2L, 3L));
    }

    @Test
    void purge_deletesEachIdsPreferencesAndRow() {
        userService.purge(Set.of(1L, 2L));

        verify(preferencesRepository).deleteByActorId(1L);
        verify(userRepository).deleteById(1L);
        verify(preferencesRepository).deleteByActorId(2L);
        verify(userRepository).deleteById(2L);
    }
}
