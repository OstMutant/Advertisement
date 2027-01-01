package org.ost.platform.apikey.spi;

import lombok.NonNull;
import org.ost.platform.apikey.dto.ApiKeySummaryDto;

import java.util.List;
import java.util.Optional;

/**
 * Issues, resolves, lists, revokes, and bulk-deletes per-actor API keys for bearer-token
 * authentication on the external REST API. Implementation lives in auth-spring-boot-starter.
 */
public interface ApiKeyPort {

    String create(@NonNull Long actorId, String label);

    Optional<Long> resolveActorId(@NonNull String rawKey);

    /** Returns the actor's keys; revoked keys are included only when {@code includeRevoked} is true. */
    List<ApiKeySummaryDto> listForActor(@NonNull Long actorId, boolean includeRevoked);

    /** Revokes the actor's key; an unknown key or one of another actor throws {@code NoSuchElementException}, an already
     *  revoked one {@code ApiKeyAlreadyRevokedException}. */
    void revoke(@NonNull Long actorId, @NonNull Long keyId);

    void deleteAllForActor(@NonNull Long actorId);
}
