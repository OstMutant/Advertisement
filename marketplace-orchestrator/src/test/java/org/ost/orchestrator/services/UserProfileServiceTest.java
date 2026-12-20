package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.cache.PublicContentCacheInvalidator;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.platform.user.model.PageSizeLimits;
import org.ost.platform.user.model.Role;
import org.ost.platform.user.spi.UserAccountPort;
import org.ost.platform.user.spi.UserPort;
import org.ost.platform.user.spi.UserPreferencesPort;

import java.util.Optional;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Pins {@link UserProfileService#save}'s server-side role guard, so the role field cannot bypass the UI's read-only check, and that profile and language writes are reported to {@link CurrentUserChangeHook}. */
@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    private static final Long ACTOR_ID  = 10L;
    private static final Long TARGET_ID = 42L;

    @Mock private UserPort            userPort;
    @Mock private UserAccountPort     accountPort;
    @Mock private UserPreferencesPort preferencesPort;
    @Mock private AuthorizationService authorizationService;
    @Mock private CurrentUserChangeHook currentUserChangeHook;
    @Mock private PublicContentCacheInvalidator publicContentCacheInvalidator;

    private UserProfileService service;

    @BeforeEach
    void setUp() {
        service = new UserProfileService(userPort, accountPort, preferencesPort, authorizationService, currentUserChangeHook,
                publicContentCacheInvalidator);
    }

    private static UserDto user(Long id, Role role) {
        return new UserDto(id, "Name", "email@example.com", role, null, null, 1L);
    }

    // --- self-edit (actingUserId == dto.id()) -- single actor fetch reused as the target ---

    @Test
    void save_selfEdit_noRoleChange_reusesActorFetchAndSkipsRoleCheck() {
        UserDto self = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(ACTOR_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(self));

        service.save(dto, ACTOR_ID);

        verify(authorizationService).requireCanEditAccount(self, ACTOR_ID);
        verify(authorizationService, never()).requireCanEditRole(any(UserDto.class), any());
        verify(userPort).findActiveById(ACTOR_ID);
        verify(accountPort).save(dto, ACTOR_ID);
    }

    @Test
    void save_selfEdit_roleChanged_invokesRequireCanEditRoleWithoutSecondFetch() {
        UserDto self = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(ACTOR_ID, "New Name", Role.ADMIN, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(self));

        service.save(dto, ACTOR_ID);

        verify(authorizationService).requireCanEditRole(self, ACTOR_ID);
        verify(userPort).findActiveById(ACTOR_ID);
        verify(accountPort).save(dto, ACTOR_ID);
        verify(publicContentCacheInvalidator).changed(new EntityRef(EntityType.USER, ACTOR_ID));
    }

    @Test
    void save_selfEdit_roleChanged_deniedByRequireCanEditRole_throwsAndNeverSaves() {
        UserDto self = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(ACTOR_ID, "New Name", Role.ADMIN, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(self));
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireCanEditRole(self, ACTOR_ID);

        assertThatThrownBy(() -> service.save(dto, ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(accountPort, never()).save(any(), any());
    }

    // --- admin/moderator editing someone else -- two genuinely different rows ---

    @Test
    void save_editingOther_noRoleChange_fetchesBothActorAndTarget() {
        UserDto actor = user(ACTOR_ID, Role.ADMIN);
        UserDto target = user(TARGET_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(actor));
        when(userPort.findById(TARGET_ID)).thenReturn(Optional.of(target));

        service.save(dto, ACTOR_ID);

        verify(authorizationService).requireCanEditAccount(actor, TARGET_ID);
        verify(authorizationService, never()).requireCanEditRole(any(UserDto.class), any());
        verify(accountPort).save(dto, ACTOR_ID);
    }

    @Test
    void save_editingOther_roleChanged_invokesRequireCanEditRoleWithActorDto() {
        UserDto actor = user(ACTOR_ID, Role.ADMIN);
        UserDto target = user(TARGET_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "New Name", Role.MODERATOR, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(actor));
        when(userPort.findById(TARGET_ID)).thenReturn(Optional.of(target));

        service.save(dto, ACTOR_ID);

        verify(authorizationService).requireCanEditRole(actor, TARGET_ID);
        verify(accountPort).save(dto, ACTOR_ID);
    }

    @Test
    void save_editingOther_targetNotFound_skipsRoleCheckButStillSaves() {
        UserDto actor = user(ACTOR_ID, Role.ADMIN);
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "Name", Role.ADMIN, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(actor));
        when(userPort.findById(TARGET_ID)).thenReturn(Optional.empty());

        service.save(dto, ACTOR_ID);

        verify(authorizationService, never()).requireCanEditRole(any(UserDto.class), any());
        verify(accountPort).save(dto, ACTOR_ID);
    }

    @Test
    void save_deniedByRequireCanEditAccount_throwsAndNeverSaves() {
        UserDto actor = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(actor));
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireCanEditAccount(actor, TARGET_ID);

        assertThatThrownBy(() -> service.save(dto, ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(accountPort, never()).save(any(), any());
        verify(userPort, never()).findById(TARGET_ID);
        verifyNoInteractions(publicContentCacheInvalidator);
    }

    @Test
    void save_nameWithSpacesAtTheEnds_passesAStrippedNameToThePort() {
        UserDto self = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(ACTOR_ID, "  Padded Name  ", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(self));
        ArgumentCaptor<UserProfileDto> captor = ArgumentCaptor.forClass(UserProfileDto.class);

        service.save(dto, ACTOR_ID);

        verify(accountPort).save(captor.capture(), eq(ACTOR_ID));
        UserProfileDto saved = captor.getValue();
        assertThat(saved.name()).isEqualTo("Padded Name");
        assertThat(saved.id()).isEqualTo(ACTOR_ID);
        assertThat(saved.role()).isEqualTo(Role.USER);
        assertThat(saved.version()).isEqualTo(1L);
    }

    // --- actor row itself unresolvable -- fails closed before any authorization check ---

    @Test
    void save_actorNotFound_failsClosedAndNeverSaves() {
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.save(dto, ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(accountPort, never()).save(any(), any());
        verifyNoInteractions(authorizationService);
    }

    // --- a write of the name, role or language is reported ---

    @Test
    void save_reportsTheChangedAccountAfterWritingIt() {
        UserDto actor = user(ACTOR_ID, Role.ADMIN);
        UserProfileDto dto = new UserProfileDto(TARGET_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(actor));

        service.save(dto, ACTOR_ID);

        InOrder order = inOrder(accountPort, currentUserChangeHook);
        order.verify(accountPort).save(dto, ACTOR_ID);
        order.verify(currentUserChangeHook).onUserChanged(TARGET_ID);
    }

    @Test
    void save_whenTheWriteFails_reportsNothing() {
        UserDto self = user(ACTOR_ID, Role.USER);
        UserProfileDto dto = new UserProfileDto(ACTOR_ID, "New Name", Role.USER, 1L);
        when(userPort.findActiveById(ACTOR_ID)).thenReturn(Optional.of(self));
        doThrow(new IllegalStateException("write failed")).when(accountPort).save(dto, ACTOR_ID);

        assertThatThrownBy(() -> service.save(dto, ACTOR_ID)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(currentUserChangeHook);
    }

    @Test
    void updateLocale_reportsTheChangedAccountAfterWritingIt() {
        service.updateLocale(ACTOR_ID, "uk");

        InOrder order = inOrder(preferencesPort, currentUserChangeHook);
        order.verify(preferencesPort).updateLocale(ACTOR_ID, "uk");
        order.verify(currentUserChangeHook).onUserChanged(ACTOR_ID);
    }

    // --- sign-up: the name is stored stripped of its surrounding spaces ---

    @Test
    void register_nameWithSpacesAtTheEnds_passesAStrippedNameToThePort() {
        SignUpDto dto = new SignUpDto();
        dto.setName("  Padded Name  ");
        dto.setEmail("new.user@example.com");
        dto.setPassword("secret1");
        ArgumentCaptor<SignUpDto> captor = ArgumentCaptor.forClass(SignUpDto.class);

        service.register(dto, "127.0.0.1");

        verify(accountPort).register(captor.capture(), eq("127.0.0.1"));
        assertThat(captor.getValue().getName()).isEqualTo("Padded Name");
    }

    // --- settings are personal: only the owner may save them ---

    @Test
    void saveSettings_ofAnotherUser_isDenied() {
        UserSettingsDto settings = UserSettingsDto.defaultSettings();

        assertThatThrownBy(() -> service.saveSettings(ACTOR_ID, TARGET_ID, settings))
                .isInstanceOf(AccessDeniedException.class);
        verify(preferencesPort, never()).saveSettings(any(), any());
    }

    @Test
    void saveSettings_ofOwnSettings_isSaved() {
        UserSettingsDto settings = UserSettingsDto.defaultSettings();

        service.saveSettings(ACTOR_ID, ACTOR_ID, settings);

        verify(preferencesPort).saveSettings(ACTOR_ID, settings);
    }

    // --- page-size resolution for the audit timeline ---

    @Test
    void resolveTimelinePageSize_anonymous_returnsDefault() {
        assertThat(service.resolveTimelinePageSize(null)).isEqualTo(PageSizeLimits.DEFAULT_PAGE_SIZE);
    }

    @Test
    void resolveTimelinePageSize_usesSavedSetting() {
        when(preferencesPort.loadSettings(ACTOR_ID)).thenReturn(UserSettingsDto.builder().timelinePageSize(35).build());

        assertThat(service.resolveTimelinePageSize(ACTOR_ID)).isEqualTo(35);
    }

    // --- saved UI language ---

    @Test
    void findLocale_delegatesToThePort() {
        when(preferencesPort.findLocale(5L)).thenReturn(Optional.of("uk"));

        assertThat(service.findLocale(5L)).contains("uk");
    }

    @Test
    void findLocale_noneSaved_isEmpty() {
        when(preferencesPort.findLocale(5L)).thenReturn(Optional.empty());

        assertThat(service.findLocale(5L)).isEmpty();
    }
}
