package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.cache.PublicContentCacheInvalidator;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
import org.ost.orchestrator.util.TextNormalizationUtil;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.dto.UserSettingsDto;
import org.ost.platform.user.model.EmailAddress;
import org.ost.platform.user.model.PageSizeLimits;
import org.ost.platform.user.spi.UserAccountPort;
import org.ost.platform.user.spi.UserPort;
import org.ost.platform.user.spi.UserPreferencesPort;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/** Profile and settings read and write; {@link #save} enforces self-or-admin authorization, and a profile or language write is reported to {@link CurrentUserChangeHook}. */
@Service
@RequiredArgsConstructor
public class UserProfileService {

    private final UserPort            userPort;
    private final UserAccountPort     accountPort;
    private final UserPreferencesPort preferencesPort;
    private final AuthorizationService authorizationService;
    private final CurrentUserChangeHook currentUserChangeHook;
    private final PublicContentCacheInvalidator publicContentCacheInvalidator;

    public Optional<UserDto> findById(@NonNull Long id) {
        return userPort.findById(id);
    }

    public Optional<UserDto> findActiveById(@NonNull Long id) {
        return userPort.findActiveById(id);
    }

    public void save(@NonNull UserProfileDto dto, @NonNull Long actingUserId) {
        UserDto actor = userPort.findActiveById(actingUserId)
                .orElseThrow(() -> new AccessDeniedException("User " + actingUserId + " is not an active account"));
        authorizationService.requireCanEditAccount(actor, dto.id());

        // Self-edit reuses the actor row already fetched above instead of fetching it again.
        Optional<UserDto> target = actingUserId.equals(dto.id()) ? Optional.of(actor) : userPort.findById(dto.id());
        boolean roleChanged = target.map(existing -> existing.role() != dto.role()).orElse(false);
        if (roleChanged) {
            authorizationService.requireCanEditRole(actor, dto.id());
        }
        accountPort.save(new UserProfileDto(dto.id(), TextNormalizationUtil.stripEdges(dto.name()), dto.role(), dto.version()), actingUserId);
        publicContentCacheInvalidator.changed(new EntityRef(EntityType.USER, dto.id()));
        currentUserChangeHook.onUserChanged(dto.id());
    }

    public UserSettingsDto loadSettings(@NonNull Long userId) {
        return preferencesPort.loadSettings(userId);
    }

    /** Page-size settings are personal: only the user themselves may save them. */
    public void saveSettings(@NonNull Long actingUserId, @NonNull Long userId, @NonNull UserSettingsDto settings) {
        if (!actingUserId.equals(userId)) {
            throw new AccessDeniedException("User " + actingUserId + " may not change the settings of user " + userId);
        }
        preferencesPort.saveSettings(userId, settings);
    }

    /** Effective page size for an advertisements list — the caller's own saved setting, or the shared default for an anonymous (actorId == null) caller. */
    public int resolveAdsPageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getAdsPageSize();
    }

    /** Effective page size for a users list — same resolution as {@link #resolveAdsPageSize}. */
    public int resolveUsersPageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getUsersPageSize();
    }

    /** Effective page size for a provider profiles list — same resolution as {@link #resolveAdsPageSize}. */
    public int resolveProviderProfilesPageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getProviderProfilesPageSize();
    }

    /** Effective page size for the audit timeline — same resolution as {@link #resolveAdsPageSize}. */
    public int resolveTimelinePageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getTimelinePageSize();
    }

    /** Effective page size for a feedback list — same resolution as {@link #resolveAdsPageSize}. */
    public int resolveFeedbackPageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getFeedbackPageSize();
    }

    /** Effective page size for the moderation queue — same resolution as {@link #resolveAdsPageSize}. */
    public int resolveModerationPageSize(Long actorId) {
        return actorId == null ? PageSizeLimits.DEFAULT_PAGE_SIZE : loadSettings(actorId).getModerationPageSize();
    }

    public List<UserDto> getFiltered(@NonNull UserFilterDto filter, int page, int size, @NonNull Sort sort) {
        return userPort.getFiltered(filter, page, size, sort);
    }

    public List<UserDto> getFilteredByOffset(@NonNull UserFilterDto filter, long offset, int limit, @NonNull Sort sort) {
        return userPort.getFilteredByOffset(filter, offset, limit, sort);
    }

    public int count(@NonNull UserFilterDto filter) {
        return userPort.count(filter);
    }

    public Optional<UserDto> findByEmail(@NonNull EmailAddress email) {
        return userPort.findByEmail(email);
    }

    public void register(@NonNull SignUpDto dto, @NonNull String clientIp) {
        dto.setName(TextNormalizationUtil.stripEdges(dto.getName()));
        accountPort.register(dto, clientIp);
    }

    public void updateLocale(@NonNull Long userId, @NonNull String locale) {
        preferencesPort.updateLocale(userId, locale);
        currentUserChangeHook.onUserChanged(userId);
    }

    /** The user's saved UI language tag, empty when none was ever chosen. */
    public Optional<String> findLocale(@NonNull Long userId) {
        return preferencesPort.findLocale(userId);
    }
}
