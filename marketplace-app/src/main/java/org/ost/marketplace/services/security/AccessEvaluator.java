package org.ost.marketplace.services.security;

import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.services.AuthorizationService;
import org.ost.orchestrator.services.CurrentUserService;
import org.ost.platform.user.dto.UserDto;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Evaluates access permissions for the current user by delegating to AuthorizationService. */
@Component
@RequiredArgsConstructor
public class AccessEvaluator {

    private final AuthorizationService authorizationService;
    private final CurrentUserService   currentUserService;

    public boolean isLoggedIn() {
        return currentUserService.getCurrentUser().isPresent();
    }

    public boolean isPrivileged() {
        return currentUser().map(u -> authorizationService.canOperate(u, null)).orElse(false);
    }

    public Long getCurrentUserId() {
        return currentUser().map(UserDto::id).orElse(null);
    }

    public boolean canView() {
        return isPrivileged();
    }

    public boolean canNotEdit(Long ownerUserId) {
        return !canOperate(ownerUserId);
    }

    public boolean canOperate(Long ownerUserId) {
        return currentUser().map(u -> authorizationService.canOperate(u, ownerUserId)).orElse(false);
    }

    /** Strict ownership with no admin or moderator override, unlike {@link #canOperate}. */
    public boolean isStrictOwner(Long ownerUserId) {
        return currentUser().map(u -> authorizationService.isOwner(u, ownerUserId)).orElse(false);
    }

    /** Self, admin, or moderator may open the account (view its Name/Settings/Provider Profile tabs). */
    public boolean canViewUserAccount(Long targetUserId) {
        return canOperate(targetUserId);
    }

    /** Only self or admin may edit any account tab; a moderator gets read-only access to other accounts. */
    public boolean canEditUserAccount(Long targetUserId) {
        return currentUser().map(u -> authorizationService.canEditAccount(u, targetUserId)).orElse(false);
    }

    /** Only an admin editing another user's account may change its role, never their own or a moderator's. */
    public boolean canEditRole(Long targetUserId) {
        return currentUser().map(u -> authorizationService.canEditRole(u, targetUserId)).orElse(false);
    }

    /** Delete follows the edit rule (self or admin), except that an administrator may not delete their own account. */
    public boolean canDeleteUserAccount(Long targetUserId) {
        return currentUser().map(u -> authorizationService.canDeleteAccount(u, targetUserId)).orElse(false);
    }

    private Optional<UserDto> currentUser() {
        return currentUserService.getCurrentUser();
    }
}
