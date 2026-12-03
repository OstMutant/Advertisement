package org.ost.platform.user.spi;

import lombok.NonNull;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserProfileDto;

import java.util.Set;

/**
 * Mutate side: save/delete a profile, register a new account, purge deleted accounts.
 * Implementation lives in user-spring-boot-starter.
 */
public interface UserAccountPort {

    void save(@NonNull UserProfileDto dto, @NonNull Long actingUserId);

    void delete(@NonNull Long userId, @NonNull Long actingUserId);

    void register(@NonNull SignUpDto dto, @NonNull String clientIp);

    /** Permanently deletes these accounts, their preferences and external identities -- caller has already confirmed none are still referenced elsewhere. */
    void purge(@NonNull Set<Long> ids);
}
