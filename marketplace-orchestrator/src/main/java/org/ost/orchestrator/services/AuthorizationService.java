package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.spi.CredentialScopeHook;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.spi.UserAuthorizationPort;
import org.springframework.stereotype.Service;

/** Role and ownership checks shared by marketplace-app's AccessEvaluator and this module's save and delete services; a delegated pass holds no role. */
@Service
@RequiredArgsConstructor
public class AuthorizationService {

    private final UserAuthorizationPort authorizationPort;
    private final ActorLookupService    actorLookupService;
    private final CredentialScopeHook   credentialScopeHook;

    public boolean isAdmin(@NonNull UserDto user) {
        return !credentialScopeHook.isDelegatedPass() && authorizationPort.isAdmin(user);
    }

    public boolean isModerator(@NonNull UserDto user) {
        return !credentialScopeHook.isDelegatedPass() && authorizationPort.isModerator(user);
    }

    public boolean isOwner(@NonNull UserDto user, @NonNull Long ownerId) {
        return authorizationPort.isOwner(user, ownerId);
    }

    /** Service-boundary overload -- resolves the actor, then delegates to {@link #isOwner(UserDto, Long)}. */
    public boolean isOwner(@NonNull Long actingUserId, @NonNull Long ownerId) {
        return actorLookupService.findActiveById(actingUserId).map(u -> isOwner(u, ownerId)).orElse(false);
    }

    // ── Rule composition (UserDto in hand -- the single source of truth for each rule) ────────

    /** True if the actor is admin, moderator, or owns ownerId; a null ownerId reduces this to admin or moderator. */
    public boolean canOperate(@NonNull UserDto actor, Long ownerId) {
        return isAdmin(actor) || isModerator(actor) || (ownerId != null && isOwner(actor, ownerId));
    }

    /** Admin or self only, never a moderator; mirrors marketplace-app's AccessEvaluator.canEditUserAccount. */
    public boolean canEditAccount(@NonNull UserDto actor, @NonNull Long targetUserId) {
        return isAdmin(actor) || actor.id().equals(targetUserId);
    }

    /** Admin editing another account only, never self; mirrors marketplace-app's AccessEvaluator.canEditRole. */
    public boolean canEditRole(@NonNull UserDto actor, @NonNull Long targetUserId) {
        return isAdmin(actor) && !actor.id().equals(targetUserId);
    }

    /** An administrator may remove any account except their own; a non-admin may remove only their own; a delegated pass removes none. */
    public boolean canDeleteAccount(@NonNull UserDto actor, @NonNull Long targetUserId) {
        return !credentialScopeHook.isDelegatedPass()
                && canEditAccount(actor, targetUserId) && !(isAdmin(actor) && actor.id().equals(targetUserId));
    }

    // ── Service-boundary checks (id-only callers, no UserDto in hand -- resolve, then delegate above) ─

    public boolean canOperate(@NonNull Long actingUserId, Long ownerId) {
        return actorLookupService.findActiveById(actingUserId).map(u -> canOperate(u, ownerId)).orElse(false);
    }

    public boolean canEditAccount(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        return actorLookupService.findActiveById(actingUserId).map(u -> canEditAccount(u, targetUserId)).orElse(false);
    }

    public boolean canEditRole(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        return actorLookupService.findActiveById(actingUserId).map(u -> canEditRole(u, targetUserId)).orElse(false);
    }

    public boolean canDeleteAccount(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        return actorLookupService.findActiveById(actingUserId).map(u -> canDeleteAccount(u, targetUserId)).orElse(false);
    }

    /** Alias for {@code canOperate(actingUserId, null)}, for domains without an ownership concept. */
    public boolean isPrivileged(@NonNull Long actingUserId) {
        return canOperate(actingUserId, null);
    }

    public void requireCanOperate(@NonNull Long actingUserId, Long ownerId) {
        if (!canOperate(actingUserId, ownerId)) {
            throw new AccessDeniedException("User " + actingUserId + " may not operate on resource owned by " + ownerId);
        }
    }

    /** Throwing alias for {@code requireCanOperate(actingUserId, null)}. */
    public void requireIsPrivileged(@NonNull Long actingUserId) {
        requireCanOperate(actingUserId, null);
    }

    public void requireCanEditAccount(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        if (!canEditAccount(actingUserId, targetUserId)) {
            throw new AccessDeniedException("User " + actingUserId + " may not edit account " + targetUserId);
        }
    }

    public void requireCanEditRole(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        if (!canEditRole(actingUserId, targetUserId)) {
            throw new AccessDeniedException("User " + actingUserId + " may not change the role of account " + targetUserId);
        }
    }

    public void requireCanDeleteAccount(@NonNull Long actingUserId, @NonNull Long targetUserId) {
        if (!canDeleteAccount(actingUserId, targetUserId)) {
            throw new AccessDeniedException("User " + actingUserId + " may not delete account " + targetUserId);
        }
    }

    /** UserDto-taking variant for callers that already resolved the actor, avoiding a second id lookup. */
    public void requireCanEditAccount(@NonNull UserDto actor, @NonNull Long targetUserId) {
        if (!canEditAccount(actor, targetUserId)) {
            throw new AccessDeniedException("User " + actor.id() + " may not edit account " + targetUserId);
        }
    }

    public void requireCanEditRole(@NonNull UserDto actor, @NonNull Long targetUserId) {
        if (!canEditRole(actor, targetUserId)) {
            throw new AccessDeniedException("User " + actor.id() + " may not change the role of account " + targetUserId);
        }
    }
}
